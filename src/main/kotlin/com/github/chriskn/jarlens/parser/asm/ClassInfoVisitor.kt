package com.github.chriskn.jarlens.parser.asm

import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.model.code.priority
import com.github.chriskn.jarlens.parser.InnerClassInfo
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedField
import com.github.chriskn.jarlens.parser.ParsedMethod
import org.objectweb.asm.AnnotationVisitor
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type

@Suppress("TooManyFunctions") // Visitor callbacks plus the assembly of the result
class ClassInfoVisitor : ClassVisitor(Opcodes.ASM9) {

    private var className: String = ""
    private var superName: String? = null
    private val interfaces = mutableListOf<String>()
    private val classDependencies = mutableSetOf<String>()
    private val classTypedDependencies = mutableMapOf<String, DependencyType>()

    // The classes each member names: the header (supertypes, signature, class annotations) and every field
    private val headerTargets = mutableSetOf<String>()
    private val fieldTargets = mutableListOf<MutableSet<String>>()
    private var innerClassInfo: InnerClassInfo? = null
    private var enclosingClass: String? = null
    private val methodVisitors = mutableListOf<MethodInfo>()
    private val parsedFields = mutableListOf<ParsedField>()
    private val classAnnotations = mutableListOf<String>()
    private var isAbstract: Boolean = false
    private var isInterface: Boolean = false
    private var isEnum: Boolean = false
    private var isAnnotation: Boolean = false
    private var isSyntheticClass: Boolean = false
    private var kotlinKind: Int? = null
    private var outerMethod: String? = null // EnclosingMethod attribute: name + descriptor
    private var classVisibility: Visibility = Visibility.PUBLIC
    private var sourceFile: String = ""

    private data class MethodInfo(
        val signature: String,
        val visitor: DependencyVisitor,
        val signatureTargets: Set<String>,
        val visibility: Visibility,
        val isSynthetic: Boolean,
        val isBridge: Boolean,
        val isStatic: Boolean,
        val hasBody: Boolean
    )

    override fun visit(
        version: Int,
        access: Int,
        name: String,
        signature: String?,
        superName: String?,
        interfaces: Array<String>?
    ) {
        this.className = name
        this.superName = superName
        this.isAbstract = (access and Opcodes.ACC_ABSTRACT) != 0
        this.isInterface = (access and Opcodes.ACC_INTERFACE) != 0
        this.isEnum = (access and Opcodes.ACC_ENUM) != 0
        this.isAnnotation = (access and Opcodes.ACC_ANNOTATION) != 0
        this.isSyntheticClass = (access and Opcodes.ACC_SYNTHETIC) != 0
        this.classVisibility = extractVisibility(access)

        // Supertypes are inheritance; type arguments in the generic signature are plain dependencies
        superName?.let { addClassDependency(it, DependencyType.INHERITANCE, headerTargets) }
        interfaces?.forEach { addClassDependency(it, DependencyType.INHERITANCE, headerTargets) }
        SignatureTypes.referencedClasses(signature)
            .forEach { addClassDependency(it, DependencyType.DEPENDENCY, headerTargets) }
        this.interfaces.addAll(interfaces ?: emptyArray())
    }

    // Visible and invisible (CLASS retention) annotations are both compile-time dependencies.
    // ASM visits the visible ones first, so the recorded order is visible, then invisible.
    override fun visitAnnotation(descriptor: String, visible: Boolean): AnnotationVisitor? {
        addClassTypeDependency(Type.getType(descriptor), DependencyType.ANNOTATION, headerTargets)
        classAnnotations.add(descriptor)
        if (descriptor != KOTLIN_METADATA) return null // Only need presence, not annotation values

        // The class kind `k` of kotlin.Metadata (file facade, synthetic class, ...)
        return object : AnnotationVisitor(Opcodes.ASM9) {
            override fun visit(name: String?, value: Any?) {
                if (name == "k" && value is Int) kotlinKind = value
            }
        }
    }

    override fun visitMethod(
        access: Int,
        name: String,
        descriptor: String,
        signature: String?,
        exceptions: Array<String>?
    ): MethodVisitor {
        val methodSignature = "$name$descriptor"

        // Check for synthetic/bridge methods (compiler-generated)
        val isSynthetic = (access and Opcodes.ACC_SYNTHETIC) != 0
        val isBridge = (access and Opcodes.ACC_BRIDGE) != 0
        val isConstructor = name == "<init>"

        // Extract visibility with enum constructor special handling
        // Enum constructors must be private per JLS 8.9
        val visibility = extractVisibility(
            access = access,
            isEnum = this.isEnum,
            isConstructor = isConstructor
        )

        // The method's own signature: parameter, return, throws and generic types
        val methodType = Type.getMethodType(descriptor)
        val signatureTargets = mutableSetOf<String>()
        (methodType.argumentTypes + methodType.returnType).forEach {
            addClassTypeDependency(it, DependencyType.DEPENDENCY, signatureTargets)
        }
        exceptions?.forEach { addClassDependency(it, DependencyType.DEPENDENCY, signatureTargets) }
        SignatureTypes.referencedClasses(signature)
            .forEach { addClassDependency(it, DependencyType.DEPENDENCY, signatureTargets) }

        val isStatic = (access and Opcodes.ACC_STATIC) != 0
        val methodVisitor = DependencyVisitor(className, methodSignature)
        methodVisitors.add(
            MethodInfo(
                signature = methodSignature,
                visitor = methodVisitor,
                signatureTargets = signatureTargets,
                visibility = visibility,
                isSynthetic = isSynthetic || isBridge,
                isBridge = isBridge,
                isStatic = isStatic,
                hasBody = (access and (Opcodes.ACC_ABSTRACT or Opcodes.ACC_NATIVE)) == 0
            )
        )

        return methodVisitor
    }

    override fun visitField(
        access: Int,
        name: String,
        descriptor: String,
        signature: String?,
        value: Any?
    ): FieldVisitor? {
        // Filter out synthetic fields (e.g., $assertionsDisabled, enum's $VALUES)
        val isSynthetic = (access and Opcodes.ACC_SYNTHETIC) != 0

        if (!isSynthetic) {
            parsedFields.add(
                ParsedField(
                    name = name,
                    descriptor = descriptor,
                    visibility = extractVisibility(access),
                    isStatic = (access and Opcodes.ACC_STATIC) != 0,
                    isFinal = (access and Opcodes.ACC_FINAL) != 0,
                    declaringClass = className
                )
            )

            // Field type and generic type arguments are COMPOSITION dependencies (has-a relationship)
            val targets = mutableSetOf<String>().also { fieldTargets.add(it) }
            addClassTypeDependency(Type.getType(descriptor), DependencyType.COMPOSITION, targets)
            SignatureTypes.referencedClasses(signature).forEach {
                addClassDependency(it, DependencyType.COMPOSITION, targets)
            }
            // Records the field's annotations, and each as an ANNOTATION dependency
            val index = parsedFields.lastIndex
            return object : FieldVisitor(Opcodes.ASM9) {
                override fun visitAnnotation(descriptor: String, visible: Boolean): AnnotationVisitor? {
                    addClassTypeDependency(Type.getType(descriptor), DependencyType.ANNOTATION, targets)
                    val field = parsedFields[index]
                    parsedFields[index] = field.copy(annotations = field.annotations + descriptor)
                    return null
                }
            }
        }

        return null
    }

    /**
     * Records a class-level dependency, keeping the highest-priority type per target.
     * Priority: INHERITANCE > COMPOSITION > ANNOTATION > DEPENDENCY. Self-references are ignored.
     */
    private fun addClassDependency(internalName: String, type: DependencyType, member: MutableSet<String>) {
        if (internalName == className) return
        member.add(internalName)
        classDependencies.add(internalName)
        val currentType = classTypedDependencies[internalName]
        if (currentType == null || type.priority > currentType.priority) {
            classTypedDependencies[internalName] = type
        }
    }

    /** Records the class referenced by a type (element type for arrays; primitives are ignored). */
    private fun addClassTypeDependency(type: Type, depType: DependencyType, member: MutableSet<String>) {
        TypeConverter.extractInternalNames(type).forEach { addClassDependency(it, depType, member) }
    }

    override fun visitSource(source: String?, debug: String?) {
        sourceFile = source.orEmpty()
    }

    // EnclosingMethod attribute: present for local and anonymous classes only
    override fun visitOuterClass(owner: String, name: String?, descriptor: String?) {
        enclosingClass = owner
        if (name != null && descriptor != null) outerMethod = name + descriptor
    }

    override fun visitInnerClass(
        name: String,
        outerName: String?,
        innerName: String?,
        access: Int
    ) {
        // Only store info if this callback describes the current class
        if (name == className) {
            // Use THIS access parameter for inner class visibility
            val innerVisibility = extractVisibility(access)

            innerClassInfo = InnerClassInfo(
                outerName = outerName,
                innerName = innerName,
                isAnonymous = innerName == null,
                isLocal = outerName == null && innerName != null,
                visibility = innerVisibility
            )

            // Override class visibility for inner classes
            this.classVisibility = innerVisibility
        }
    }

    fun toParseResult(): ParsedClass {
        val parsedMethods = parsedMethods()

        // Aggregate all dependencies (class-level + all methods)
        val allDependencies = classDependencies.toMutableSet()
        parsedMethods.forEach { allDependencies.addAll(it.dependencies) }

        // Aggregate typed dependencies (class-level + all methods)
        val allTypedDependencies = classTypedDependencies.toMutableMap()
        methodVisitors.forEach { info ->
            info.visitor.typedDependencies.forEach { (dep, type) ->
                // Merge with priority: INHERITANCE > COMPOSITION > ANNOTATION > DEPENDENCY
                val currentType = allTypedDependencies[dep]
                if (currentType == null || type.priority > currentType.priority) {
                    allTypedDependencies[dep] = type
                }
            }
        }

        return ParsedClass(
            name = className,
            superName = superName,
            interfaces = interfaces,
            methods = parsedMethods,
            dependencies = allDependencies,
            typedDependencies = allTypedDependencies,
            dependencyWeights = dependencyWeights(),
            innerClassInfo = innerClassInfo,
            isAbstract = isAbstract,
            isInterface = isInterface,
            isEnum = isEnum,
            visibility = classVisibility,
            fields = parsedFields,
            enclosingClass = enclosingClass,
            annotations = classAnnotations.toList(),
            isAnnotation = isAnnotation,
            isSynthetic = isSyntheticClass,
            kotlinKind = kotlinKind,
            sourceFile = sourceFile
        )
    }

    /**
     * The weight of each dependency: the members of this class that name the target, the header as one member,
     * each field and each method (lambda bodies are methods) once however often it names the target.
     */
    private fun dependencyWeights(): Map<String, Int> {
        val weights = mutableMapOf<String, Int>()
        val members = listOf(headerTargets) + fieldTargets + methodVisitors.map {
            it.signatureTargets + it.visitor.dependencies
        }
        members.forEach { targets -> targets.forEach { weights.merge(it, 1, Int::plus) } }
        return weights
    }

    /** The methods with their dependencies, metrics and the method that creates each lambda body. */
    private fun parsedMethods(): List<ParsedMethod> {
        // A lambda body is enclosed by the method whose invokedynamic creates it. All methods of a Kotlin
        // lambda class (kotlin.Metadata k = 3) are enclosed by the method of its EnclosingMethod attribute.
        val lambdaHosts = HashMap<String, String>()
        methodVisitors.forEach { info ->
            info.visitor.lambdaBodies.forEach { lambda -> lambdaHosts.putIfAbsent(lambda, info.signature) }
        }
        val classHost = outerMethod.takeIf { kotlinKind == KOTLIN_LAMBDA_CLASS }

        return methodVisitors.map { info ->
            val methodName = info.signature.substringBefore('(')
            ParsedMethod(
                name = methodName,
                descriptor = info.signature.substring(methodName.length),
                dependencies = info.visitor.dependencies,
                invokes = info.visitor.invokes,
                visibility = info.visibility,
                isSynthetic = info.isSynthetic,
                isBridge = info.isBridge,
                complexity = info.visitor.complexity,
                isStatic = info.isStatic,
                shape = info.visitor.shape,
                accesses = info.visitor.accesses,
                annotations = info.visitor.annotations.toList(),
                hasBody = info.hasBody,
                enclosingMethod = lambdaHosts[info.signature] ?: classHost,
                firstLine = info.visitor.firstLine,
                declaringClass = className
            )
        }
    }

    /**
     * Extracts visibility from ASM access flags.
     *
     * @param access ASM access flags (bitwise OR of ACC_* constants)
     * @param isEnum True if this is an enum class
     * @param isConstructor True if this is a constructor method
     * @return Visibility level extracted from flags
     */
    private fun extractVisibility(
        access: Int,
        isEnum: Boolean = false,
        isConstructor: Boolean = false
    ): Visibility {
        // Special case: enum constructors are always private (JLS 8.9)
        if (isEnum && isConstructor) {
            return Visibility.PRIVATE
        }

        // Check visibility flags using bitwise AND
        return when {
            (access and Opcodes.ACC_PUBLIC) != 0 -> Visibility.PUBLIC
            (access and Opcodes.ACC_PROTECTED) != 0 -> Visibility.PROTECTED
            (access and Opcodes.ACC_PRIVATE) != 0 -> Visibility.PRIVATE
            else -> Visibility.PACKAGE_PRIVATE // No visibility flag = package-private
        }
    }

    private companion object {
        const val KOTLIN_METADATA = "Lkotlin/Metadata;"
        const val KOTLIN_LAMBDA_CLASS = 3 // kotlin.Metadata k of synthetic classes such as lambdas
        const val INHERITANCE_PRIORITY = 4
        const val COMPOSITION_PRIORITY = 3
        const val ANNOTATION_PRIORITY = 2
        const val DEPENDENCY_PRIORITY = 1
    }
}
