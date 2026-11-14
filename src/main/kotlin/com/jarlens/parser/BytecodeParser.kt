package com.jarlens.parser

import com.jarlens.analyzer.ClassAnalyzer
import com.jarlens.analyzer.TypeHierarchy
import com.jarlens.filter.ExclusionFilter
import com.jarlens.model.Constructor
import com.jarlens.model.Dependency
import com.jarlens.model.DependencyType
import com.jarlens.model.Field
import com.jarlens.model.FieldRef
import com.jarlens.model.Method
import com.jarlens.model.Package
import com.jarlens.reader.JarReadResult
import com.jarlens.reader.JarReader
import org.objectweb.asm.ClassReader
import com.jarlens.model.Class as DomainClass

@Suppress("TooManyFunctions") // Refactored for method length compliance - extractors needed
class BytecodeParser(
    private val classAnalyzer: ClassAnalyzer = ClassAnalyzer(),
    private val mergeNested: Boolean = false,
    private val exclusionFilter: ExclusionFilter = ExclusionFilter.NONE,
    private val frameworkAnnotations: FrameworkAnnotations = FrameworkAnnotations.DEFAULT
) {

    private val jarReader = JarReader()

    fun parseJar(jarPath: String): ParseResult {
        // Step 1: Read all .class bytes and the service provider files from JAR
        val readResult = jarReader.readClasses(jarPath)

        return when (readResult) {
            is JarReadResult.Failure -> ParseResult.Failure(readResult.error)
            is JarReadResult.Success -> {
                val (packages, warnings) = parseClassBytes(readResult.classes, readResult.serviceEntries)
                ParseResult.Success(packages, warnings)
            }
        }
    }

    // ASM throws AIOOBE for class files that are truncated (too few bytes to read the structure).
    // This is a known, specific ASM behaviour — not a generic bounds check mistake.
    @Suppress("TooGenericExceptionCaught")
    private fun parseClassBytes(
        classes: Map<String, ByteArray>,
        serviceEntries: Set<String>
    ): Pair<List<Package>, List<String>> {
        val warnings = mutableListOf<String>()

        // Step 2: Parse each class file with ASM
        val rawClasses = classes.mapNotNull { (entryName, bytes) ->
            try {
                val reader = ClassReader(bytes)
                val visitor = ClassInfoVisitor()
                // Debug info is read for the first line of each method (LineNumberTable)
                reader.accept(visitor, ClassReader.SKIP_FRAMES)
                visitor.toParseResult()
            } catch (e: ClassFormatError) {
                warnings += "skipping '$entryName': ${e.message}"
                null
            } catch (e: IllegalArgumentException) {
                warnings += "skipping '$entryName': ${e.message}"
                null
            } catch (e: ArrayIndexOutOfBoundsException) {
                warnings += "skipping '$entryName': truncated class file (${e.message})"
                null
            }
        }

        // Step 2.4: Classify methods while every declaring class is still separate, so companions,
        // synthetic accessors of other classes and the JAR boundary are known. Foreign data needs the
        // kinds, and the true declaring classes and supertypes of fields. Framework reasons need the
        // return types of all classes and must not pass from a nested class to its outer class. A
        // companion's class kind needs its outer class.
        val withKinds = MethodKindResolver.resolve(ClassKindResolver.resolve(rawClasses))
        val withForeignData = ForeignDataResolver.resolve(withKinds, ::isExcluded)
        val parsedClasses = FrameworkResolver.resolve(
            withForeignData,
            serviceEntries,
            frameworkAnnotations,
            ::isExcluded
        )

        // Step 2.5a: ALWAYS merge anonymous/lambda classes (implementation details)
        val withAnonymousMerged = ClassMerger.mergeAnonymousClasses(parsedClasses)

        // Step 2.5b: Drop Kotlin compiler-generated artifacts BEFORE any class merging.
        // These classes must be removed here so their content is never absorbed into parent
        // metrics when --merge-nested runs. Filtering after the merge would be too late:
        // the class name is gone but the methods and CC are already in the parent.
        //
        // Filtered patterns:
        //   $WhenMappings  — ordinal lookup tables for `when` on enums; <clinit> uses
        //                    try/catch per enum constant that inflates CC artificially
        //   $$serializer   — kotlinx.serialization auto-generated serializer classes;
        //                    8 boilerplate methods (~15-23 WMC) per @Serializable type
        //   $DefaultImpls  — Java 7 compatibility holders for interface default methods
        val withoutKotlinArtifacts = withAnonymousMerged.filter { parsed ->
            !parsed.name.endsWith("\$WhenMappings") &&
                !parsed.name.endsWith("\$\$serializer") &&
                !parsed.name.endsWith("\$DefaultImpls")
        }

        // Step 2.5c: Apply user exclusion filter BEFORE merging named nested classes, so that
        // patterns on nested classes (e.g. *$Builder) still match with --merge-nested
        val includedClasses = applyExclusions(withoutKotlinArtifacts)

        // Step 2.5d: Optionally merge named nested classes (Companion, etc.)
        val processedClasses = if (mergeNested) {
            ClassMerger.mergeNestedClasses(includedClasses)
        } else {
            includedClasses
        }

        // Step 3: Filter out anonymous/local classes whose enclosing class is not in the JAR
        val filteredClasses = processedClasses.filter { parsed ->
            parsed.innerClassInfo?.isAnonymous != true &&
                parsed.innerClassInfo?.isLocal != true
        }

        // Step 4: Build bidirectional dependency graph
        val classNameSet = filteredClasses.map { it.name }.toSet()
        val dependencyGraph = buildDependencyGraph(filteredClasses, classNameSet)

        // Step 5: Convert to domain models
        val packages = convertToDomainModels(filteredClasses, dependencyGraph)

        // Step 6: Calculate inheritance metrics (DIT and NOC)
        val packagesWithInheritance = enrichWithInheritanceMetrics(packages)

        // Step 7: Collect all method call records from filtered classes
        val allMethodCalls = filteredClasses.flatMap { parsed ->
            parsed.methods.flatMap { it.methodCalls }
        }

        // Step 8: Enrich packages with method call graph
        val hierarchy = TypeHierarchy(
            superclassOf = filteredClasses.mapNotNull { c -> c.superName?.let { c.name to it } }.toMap(),
            interfacesOf = filteredClasses.associate { it.name to it.interfaces }
        )
        val enrichedPackages = classAnalyzer.enrichWithMethodCalls(packagesWithInheritance, allMethodCalls, hierarchy)

        return enrichedPackages to warnings
    }

    /** Removes classes matching the user exclusion filter. */
    private fun applyExclusions(classes: List<ParsedClass>): List<ParsedClass> {
        if (exclusionFilter.isEmpty) return classes
        return classes.filter { parsed -> !isExcluded(parsed.name) }
    }

    /**
     * True if the user exclusion filter removes the class. With --merge-nested, nested classes of an
     * excluded class are removed too; otherwise the merge would recreate the excluded class.
     */
    private fun isExcluded(className: String): Boolean {
        if (exclusionFilter.isEmpty) return false
        val excludedByParent = mergeNested && exclusionFilter.shouldExclude(className.substringBefore('$'))
        return exclusionFilter.shouldExclude(className) || excludedByParent
    }

    private fun buildDependencyGraph(
        classes: List<ParsedClass>,
        validClasses: Set<String>
    ): Map<String, DependencyInfo> {
        // For each class, compute outgoing and incoming dependencies
        val graph = mutableMapOf<String, DependencyInfo>()

        classes.forEach { parsed ->
            graph[parsed.name] = DependencyInfo(
                outgoing = mutableSetOf(),
                incoming = mutableSetOf()
            )
        }

        classes.forEach { parsed ->
            // Use typed dependencies instead of inferring types
            parsed.typedDependencies.forEach { (depName, depType) ->
                // Only include dependencies to classes within the JAR
                if (depName in validClasses && depName != parsed.name) {
                    graph[parsed.name]?.outgoing?.add(depName to depType)
                    graph[depName]?.incoming?.add(parsed.name to depType)
                }
            }
        }

        return graph
    }

    private fun convertToDomainModels(
        classes: List<ParsedClass>,
        graph: Map<String, DependencyInfo>
    ): List<Package> {
        // Group classes by package
        val packageGroups = classes.groupBy { parsed ->
            val className = TypeConverter.internalToClassName(parsed.name)
            className.substringBeforeLast('.', "")
        }

        return packageGroups.map { (packageName, packageClasses) ->
            val domainClasses = packageClasses.map { parsed ->
                convertParsedClassToDomain(parsed, graph)
            }
            Package(name = packageName, classes = domainClasses)
        }
    }

    private fun convertParsedClassToDomain(
        parsed: ParsedClass,
        graph: Map<String, DependencyInfo>
    ): DomainClass {
        val className = TypeConverter.internalToClassName(parsed.name)
        val info = graph[parsed.name] ?: DependencyInfo()

        return DomainClass(
            name = className,
            methods = extractMethods(parsed),
            incomingDependencies = extractIncomingDependencies(info, className),
            outgoingDependencies = extractOutgoingDependencies(info, className),
            isAbstract = parsed.isAbstract,
            isInterface = parsed.isInterface,
            isEnum = parsed.isEnum,
            superClassName = parsed.superName?.let { TypeConverter.internalToClassName(it) },
            visibility = parsed.visibility,
            fields = extractFields(parsed),
            constructors = extractConstructors(parsed),
            frameworkInstantiated = parsed.frameworkReasons,
            kind = parsed.kind,
            generatedMethodCount = parsed.methods.count { it.isGenerated } // Before synthetic methods are dropped
        )
    }

    private fun extractConstructors(parsed: ParsedClass): List<Constructor> =
        parsed.methods
            .filter { it.name == "<init>" }
            .map { m ->
                Constructor(
                    descriptor = m.descriptor,
                    visibility = m.visibility
                )
            }

    private fun extractMethods(parsed: ParsedClass): List<Method> =
        parsed.methods
            .filter { m -> isCountedMethod(m) }
            .map { m ->
                Method(
                    name = m.name,
                    descriptor = m.descriptor,
                    visibility = m.visibility,
                    selfFieldAccesses = m.selfFieldAccesses,
                    cyclomaticComplexity = m.complexity.cyclomaticComplexity,
                    instructionCount = m.complexity.instructionCount,
                    loopCount = m.complexity.loopCount,
                    maxLoopNestingDepth = m.complexity.maxLoopNestingDepth,
                    maxStack = m.complexity.maxStack,
                    maxLocals = m.complexity.maxLocals,
                    switchCaseCount = m.complexity.switchCaseCount,
                    kind = m.kind,
                    accessedField = m.accessedField?.let(::toDomain),
                    foreignDataAccesses = m.foreignDataAccesses.map(::toDomain).toSet(),
                    resolvedAccessorData = m.resolvedAccessorData.map(::toDomain).toSet(),
                    isGenerated = m.isGenerated,
                    isStatic = m.isStatic,
                    hasBody = m.hasBody,
                    enclosingMethod = m.enclosingMethod,
                    firstLine = m.firstLine,
                    declaringClass = m.declaringClass?.let(TypeConverter::internalToClassName)
                )
            }

    private fun toDomain(field: FieldRef) = FieldRef(TypeConverter.internalToClassName(field.owner), field.name)

    /**
     * Compiler-generated methods are not counted: bridge methods, enum `$values()`, accessors and
     * Kotlin default-argument stubs (`foo$default`), as well as Kotlin default-parameter
     * constructors. Lambda bodies are synthetic too, but they are real code of the class.
     */
    private fun isCountedMethod(method: ParsedMethod): Boolean = when {
        method.name == "<init>" -> !method.isSynthetic && !method.descriptor.contains("DefaultConstructorMarker")
        method.isSynthetic -> Method.isLambdaName(method.name)
        else -> true
    }

    private fun extractFields(parsed: ParsedClass): List<Field> =
        parsed.fields.map { f ->
            Field(
                name = f.name,
                descriptor = f.descriptor,
                visibility = f.visibility,
                isStatic = f.isStatic,
                isFinal = f.isFinal
            )
        }

    private fun extractIncomingDependencies(info: DependencyInfo, className: String): Set<Dependency> =
        info.incoming.map { (from, type) ->
            Dependency(
                from = TypeConverter.internalToClassName(from),
                to = className,
                type = type
            )
        }.toSet()

    private fun extractOutgoingDependencies(info: DependencyInfo, className: String): Set<Dependency> =
        info.outgoing.map { (to, type) ->
            Dependency(
                from = className,
                to = TypeConverter.internalToClassName(to),
                type = type
            )
        }.toSet()

    private fun enrichWithInheritanceMetrics(packages: List<Package>): List<Package> {
        // Build map of className -> Class for lookup
        val classMap = mutableMapOf<String, DomainClass>()
        packages.forEach { pkg ->
            pkg.classes.forEach { cls ->
                classMap[cls.name] = cls
            }
        }

        // Calculate DIT for each class
        val ditMap = mutableMapOf<String, Int>()
        fun calculateDIT(className: String): Int {
            ditMap[className]?.let { return it }

            val superName = classMap[className]?.superClassName
            val depth = if (superName == null) 0 else 1 + calculateDIT(superName)
            ditMap[className] = depth
            return depth
        }

        classMap.keys.forEach { className ->
            calculateDIT(className)
        }

        // Calculate NOC (count children for each class)
        val nocMap = mutableMapOf<String, Int>()
        classMap.values.forEach { cls ->
            cls.superClassName?.let { superName ->
                nocMap[superName] = (nocMap[superName] ?: 0) + 1
            }
        }

        // Rebuild packages with updated classes
        return packages.map { pkg ->
            Package(
                name = pkg.name,
                classes = pkg.classes.map { cls ->
                    cls.copy(
                        depthOfInheritance = ditMap[cls.name] ?: 0,
                        numberOfChildren = nocMap[cls.name] ?: 0
                    )
                }
            )
        }
    }

    private data class DependencyInfo(
        val outgoing: MutableSet<Pair<String, DependencyType>> = mutableSetOf(),
        val incoming: MutableSet<Pair<String, DependencyType>> = mutableSetOf()
    )
}

sealed class ParseResult {
    data class Success(val packages: List<Package>, val warnings: List<String> = emptyList()) : ParseResult()
    data class Failure(val error: String) : ParseResult()
}
