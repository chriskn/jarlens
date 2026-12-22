package com.github.chriskn.jarlens.analysis.graph

import com.github.chriskn.jarlens.model.code.Field
import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.SyntheticKind
import com.github.chriskn.jarlens.model.code.SyntheticMethod
import com.github.chriskn.jarlens.model.code.TypeHierarchy
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedMethod
import com.github.chriskn.jarlens.parser.asm.TypeConverter
import com.github.chriskn.jarlens.parser.mergedNames
import com.github.chriskn.jarlens.model.code.Class as DomainClass

/**
 * The domain model of the analysed classes, the steps of the Model stage: BuildDomainModel (conversion), Inheritance
 * (DIT, NOC) and CallGraph.
 */
@Suppress("TooManyFunctions") // one small extractor per part of a domain class
internal object DomainModel {

    /** The packages of the domain model (BuildDomainModel). The dependencies between classes are code graph edges. */
    fun build(analysedClasses: List<ParsedClass>): List<Package> = convertToDomainModels(analysedClasses)

    /**
     * The packages with the DIT and NOC of each class (the Inheritance step), in the hierarchy of the parsed classes
     * before any merge: a superclass that was merged into another class still counts.
     */
    fun withInheritance(packages: List<Package>, classes: List<ParsedClass>): List<Package> =
        enrichWithInheritanceMetrics(packages, classes)

    /**
     * The packages with their method call graph (the CallGraph step): every call record
     * of the parsed classes, with calls to inherited methods resolved through the supertypes of the JAR's classes.
     */
    fun withCallGraph(packages: List<Package>, classes: List<ParsedClass>): List<Package> {
        val allMethodCalls = classes.flatMap { cls -> cls.methods.flatMap { it.invokes } }
        val types = classes.flatMap { it.originalTypes }
        val hierarchy = TypeHierarchy(
            superclassOf = types.mapNotNull { t -> t.superName?.let { t.name to it } }.toMap(),
            interfacesOf = types.associate { it.name to it.interfaces }
        )
        return ClassAnalyzer().enrichWithMethodCalls(packages, allMethodCalls, hierarchy)
    }

    private fun convertToDomainModels(classes: List<ParsedClass>): List<Package> {
        // Group classes by package
        val packageGroups = classes.groupBy { parsed ->
            val className = TypeConverter.internalToClassName(parsed.name)
            className.substringBeforeLast('.', "")
        }

        return packageGroups.map { (packageName, packageClasses) ->
            val domainClasses = packageClasses.map { parsed ->
                convertParsedClassToDomain(parsed)
            }
            Package(name = packageName, classes = domainClasses)
        }
    }

    private fun convertParsedClassToDomain(parsed: ParsedClass): DomainClass {
        val className = TypeConverter.internalToClassName(parsed.name)

        return DomainClass(
            name = className,
            methods = extractMethods(parsed),
            isAbstract = parsed.isAbstract,
            isInterface = parsed.isInterface,
            isEnum = parsed.isEnum,
            superClassName = parsed.superName?.let { TypeConverter.internalToClassName(it) },
            visibility = parsed.visibility,
            fields = extractFields(parsed),
            frameworkInstantiated = parsed.frameworkReasons,
            kind = parsed.kind,
            generatedMethodCount = parsed.methods.count { it.isGenerated }, // Before synthetic methods are dropped
            sourceFile = parsed.sourceFile,
            syntheticMethods = extractSyntheticMethods(parsed)
        )
    }

    private fun extractSyntheticMethods(parsed: ParsedClass): List<SyntheticMethod> =
        parsed.methods
            .filterNot { m -> isCountedMethod(m) }
            .map { m ->
                SyntheticMethod(
                    name = m.name,
                    descriptor = m.descriptor,
                    kind = if (m.isBridge) SyntheticKind.BRIDGE else SyntheticKind.SYNTHETIC,
                    declaringClass = m.declaringClass?.let(TypeConverter::internalToClassName)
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
                isFinal = f.isFinal,
                declaringClass = f.declaringClass?.let(TypeConverter::internalToClassName)
            )
        }

    /**
     * DIT: the superclasses above the class itself, for a merged class those of the top-level class. NOC: the classes
     * whose superclass is the class or one of the classes merged into it.
     */
    private fun enrichWithInheritanceMetrics(packages: List<Package>, classes: List<ParsedClass>): List<Package> {
        val superclassOf = classes.flatMap { it.originalTypes }.associate { it.name to it.superName }
        fun depth(superName: String?): Int = if (superName == null) 0 else 1 + depth(superclassOf[superName])
        val depths = classes.associate { TypeConverter.internalToClassName(it.name) to depth(it.superName) }

        val mergedNames = classes.mergedNames()
        val children = classes
            .mapNotNull { cls -> mergedNames[cls.superName]?.takeIf { it != cls.name } }
            .groupingBy { TypeConverter.internalToClassName(it) }
            .eachCount()

        return packages.map { pkg ->
            Package(
                name = pkg.name,
                classes = pkg.classes.map { cls ->
                    cls.copy(
                        depthOfInheritance = depths[cls.name] ?: 0,
                        numberOfChildren = children[cls.name] ?: 0
                    )
                }
            )
        }
    }
}
