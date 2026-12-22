package com.github.chriskn.jarlens.parser.asm

import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.parser.BodyShape
import com.github.chriskn.jarlens.parser.ComplexityMetrics
import com.github.chriskn.jarlens.parser.Invocation
import com.github.chriskn.jarlens.parser.ShapeInsn
import org.objectweb.asm.AnnotationVisitor
import org.objectweb.asm.Handle
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type

@Suppress("TooManyFunctions") // Visitor pattern requires many override methods
class DependencyVisitor(
    private val currentClass: String, // To exclude self-references
    private val currentMethod: String // "name(descriptor)" signature
) : MethodVisitor(Opcodes.ASM9) {

    // Track dependencies with their types for accurate class-level coupling
    private val _typedDependencies = mutableMapOf<String, DependencyType>()
    val typedDependencies: Map<String, DependencyType> get() = _typedDependencies

    // Legacy property for backward compatibility
    val dependencies: Set<String> get() = _typedDependencies.keys

    private val _invokes = mutableListOf<Invocation>()
    val invokes: List<Invocation> get() = _invokes

    // Every field the method reads or writes, in order of access (the accesses relation)
    private val _accesses = mutableSetOf<FieldRef>()
    val accesses: Set<FieldRef> get() = _accesses

    /** Names of own-class fields accessed (LCOM4, TCC). */
    val selfFieldAccesses: Set<String> get() = _accesses.filter {
        it.owner == currentClass
    }.mapTo(LinkedHashSet()) { it.name }

    /** Fields of other classes accessed (ATFD). Own-class accesses are never foreign data. */
    val fieldAccesses: Set<FieldRef> get() = _accesses.filterTo(LinkedHashSet()) { it.owner != currentClass }

    // Method annotations, visible then invisible as ASM visits them (Framework Instantiated)
    private val _annotations = mutableListOf<String>()
    val annotations: List<String> get() = _annotations

    // Lambda bodies of the own class this method creates with invokedynamic (name + descriptor)
    private val _lambdaBodies = mutableSetOf<String>()
    val lambdaBodies: Set<String> get() = _lambdaBodies

    /** Smallest line number of the method; null without debug info. */
    var firstLine: Int? = null
        private set

    // Complexity tracking (Phase 10)
    private var cyclomaticComplexity = 1 // Start at 1 for linear path
    private var instructionCount = 0
    private var maxStack = 0
    private var maxLocals = 0
    private var switchCaseCount = 0
    private val catchHandlers = mutableSetOf<Label>()

    // Loop detection: a jump to an already visited label is a back edge. All back edges to the
    // same header belong to one loop spanning [header position, last back edge position].
    private val labelPositions = mutableMapOf<Label, Int>()
    private val loopEnds = mutableMapOf<Label, Int>()

    // Body shape for method kind classification: the last instructions are kept until the
    // method ends, but only up to the cap, so large methods use no memory for it.
    private val shapeInsns = ArrayList<ShapeInsn>()
    private var shapeSimple = true

    /** The recorded instruction sequence of a small, straight-line body. */
    val shape: BodyShape
        get() = when {
            !shapeSimple || shapeInsns.size > BodyShape.MAX_INSNS -> BodyShape.NOT_SIMPLE
            else -> BodyShape(shapeInsns.toList())
        }

    private fun record(insn: ShapeInsn) {
        if (!shapeSimple) return
        shapeInsns.add(insn)
        // A pending Kotlin parameter check (aload, ldc) can still be dropped, so allow two extra
        if (shapeInsns.size > BodyShape.MAX_INSNS + PENDING_CHECK_INSNS) markShapeNotSimple()
    }

    private fun markShapeNotSimple() {
        shapeSimple = false
        shapeInsns.clear()
        shapeInsns.trimToSize()
    }

    /** Drops `aload n; ldc; invokestatic Intrinsics.check...Parameter...` from the recorded shape. */
    private fun isParameterCheck(opcode: Int, owner: String, name: String): Boolean =
        opcode == Opcodes.INVOKESTATIC && owner == INTRINSICS && name in PARAMETER_CHECKS &&
            shapeInsns.size >= PENDING_CHECK_INSNS && shapeInsns.last().opcode == Opcodes.LDC &&
            shapeInsns[shapeInsns.size - PENDING_CHECK_INSNS].opcode == Opcodes.ALOAD

    private fun dropParameterCheckLoads() {
        repeat(PENDING_CHECK_INSNS) { shapeInsns.removeAt(shapeInsns.lastIndex) }
    }

    /**
     * Returns complexity metrics captured during bytecode parsing.
     */
    val complexity: ComplexityMetrics
        get() = ComplexityMetrics(
            cyclomaticComplexity = cyclomaticComplexity,
            instructionCount = instructionCount,
            loopCount = loopEnds.size,
            maxLoopNestingDepth = maxLoopNestingDepth(),
            maxStack = maxStack,
            maxLocals = maxLocals,
            switchCaseCount = switchCaseCount
        )

    // Track method invocations
    override fun visitMethodInsn(
        opcode: Int,
        owner: String,
        name: String,
        descriptor: String,
        isInterface: Boolean
    ) {
        instructionCount++
        if (shapeSimple && isParameterCheck(opcode, owner, name)) {
            dropParameterCheckLoads()
        } else {
            record(ShapeInsn(opcode, owner, name, descriptor))
        }
        addOperandDependency(owner) // Owner is an array type for calls like array.clone()
        // Also track parameter and return types
        val methodType = Type.getMethodType(descriptor)
        methodType.argumentTypes.forEach { addTypeAsDependency(it) }
        addTypeAsDependency(methodType.returnType)

        // Record method-to-method call
        val targetMethodSig = "$name$descriptor"
        val isSelfCall = (owner == currentClass && targetMethodSig == currentMethod)

        if (!isSelfCall) {
            _invokes.add(
                Invocation(
                    fromClass = currentClass,
                    fromMethod = currentMethod,
                    toClass = owner,
                    toMethod = targetMethodSig,
                    type = DependencyType.DEPENDENCY
                )
            )
        }
    }

    // Track field access (runtime reads/writes are uses-a)
    override fun visitFieldInsn(
        opcode: Int,
        owner: String,
        name: String,
        descriptor: String
    ) {
        instructionCount++
        record(ShapeInsn(opcode, owner, name, descriptor))
        addDependency(owner, DependencyType.DEPENDENCY)
        addTypeAsDependency(Type.getType(descriptor))

        // Own-class accesses serve LCOM4 and TCC (not coupling), the others ATFD
        _accesses.add(FieldRef(owner, name))
    }

    // Track type references (new, anewarray, checkcast, instanceof)
    override fun visitTypeInsn(opcode: Int, type: String) {
        instructionCount++
        record(ShapeInsn(opcode, type))
        // Type references are dependencies (object creation, casting); operand may be an array type
        addOperandDependency(type)
    }

    // Lambdas, method references and string concatenation
    override fun visitInvokeDynamicInsn(
        name: String,
        descriptor: String,
        bootstrapMethodHandle: Handle,
        vararg bootstrapMethodArguments: Any
    ) {
        instructionCount++
        record(ShapeInsn(Opcodes.INVOKEDYNAMIC, name = name, descriptor = descriptor))
        val callSiteType = Type.getMethodType(descriptor)
        (callSiteType.argumentTypes + callSiteType.returnType).forEach { addTypeAsDependency(it) }

        // Method reference and lambda targets are bootstrap arguments (Handle); signatures are Types
        bootstrapMethodArguments.forEach { argument ->
            when (argument) {
                is Handle -> addHandleTarget(argument)
                is Type -> addMethodOrClassType(argument)
            }
        }
    }

    /**
     * A method handle target (method reference or lambda body) is a dependency and a method call; a field handle (the
     * components of a record in its generated `equals`, `hashCode` and `toString`) is a field access.
     */
    private fun addHandleTarget(handle: Handle) {
        addOperandDependency(handle.owner)
        val targetSig = handle.name + handle.desc
        if (handle.tag in FIELD_HANDLE_TAGS) {
            _accesses.add(FieldRef(handle.owner, handle.name))
            return
        }
        if (handle.owner == currentClass && Method.isLambdaName(handle.name)) _lambdaBodies.add(targetSig)
        val isSelfCall = handle.owner == currentClass && targetSig == currentMethod
        if (!isSelfCall) {
            _invokes.add(
                Invocation(
                    fromClass = currentClass,
                    fromMethod = currentMethod,
                    toClass = handle.owner,
                    toMethod = targetSig,
                    type = DependencyType.DEPENDENCY
                )
            )
        }
    }

    private fun addMethodOrClassType(type: Type) {
        if (type.sort == Type.METHOD) {
            (type.argumentTypes + type.returnType).forEach { addTypeAsDependency(it) }
        } else {
            addTypeAsDependency(type)
        }
    }

    /** Adds a dependency on an instruction operand that is an internal name or an array descriptor. */
    private fun addOperandDependency(internalNameOrArray: String) {
        if (internalNameOrArray.startsWith("[")) {
            addTypeAsDependency(Type.getType(internalNameOrArray))
        } else {
            addDependency(internalNameOrArray)
        }
    }

    // Track try-catch exception types
    override fun visitTryCatchBlock(
        start: Label,
        end: Label,
        handler: Label,
        type: String?
    ) {
        markShapeNotSimple()
        type?.let { addDependency(it, DependencyType.DEPENDENCY) }
        // A catch clause is one decision. javac emits one entry per covered range and per
        // multi-catch type, all sharing the handler. Catch-any entries (type == null) implement
        // finally and synchronized and are not decisions.
        if (type != null && catchHandlers.add(handler)) {
            cyclomaticComplexity++
        }
    }

    override fun visitLabel(label: Label) {
        labelPositions[label] = instructionCount
    }

    // The smallest line, because Kotlin maps inlined code to lines behind the end of the file
    override fun visitLineNumber(line: Int, start: Label) {
        firstLine = firstLine?.let { minOf(it, line) } ?: line
    }

    /** Deepest nesting of loop intervals (structured code: intervals are nested or disjoint). */
    private fun maxLoopNestingDepth(): Int {
        val loops = loopEnds.map { (header, end) -> labelPositions.getValue(header) to end }
        return loops.maxOfOrNull { inner ->
            loops.count { outer -> outer.first <= inner.first && inner.second <= outer.second }
        } ?: 0
    }

    // Count all instructions for instruction count metric
    override fun visitInsn(opcode: Int) {
        instructionCount++
        record(ShapeInsn(opcode))
    }

    // Track branch instructions for cyclomatic and cognitive complexity
    override fun visitJumpInsn(opcode: Int, label: Label) {
        labelPositions[label]?.let { loopEnds[label] = instructionCount }
        instructionCount++
        record(ShapeInsn(opcode))
        when (opcode) {
            // Conditional branches - each adds a decision point
            Opcodes.IFEQ, Opcodes.IFNE, Opcodes.IFLT,
            Opcodes.IFGE, Opcodes.IFGT, Opcodes.IFLE,
            Opcodes.IF_ICMPEQ, Opcodes.IF_ICMPNE,
            Opcodes.IF_ICMPLT, Opcodes.IF_ICMPGE,
            Opcodes.IF_ICMPGT, Opcodes.IF_ICMPLE,
            Opcodes.IF_ACMPEQ, Opcodes.IF_ACMPNE,
            Opcodes.IFNULL, Opcodes.IFNONNULL -> {
                cyclomaticComplexity++
            }
        }
    }

    // Track switch statements for cyclomatic and cognitive complexity
    override fun visitLookupSwitchInsn(dflt: Label, keys: IntArray, labels: Array<Label>) {
        instructionCount++
        markShapeNotSimple()
        countSwitchCases(dflt, labels)
    }

    override fun visitTableSwitchInsn(min: Int, max: Int, dflt: Label, vararg labels: Label) {
        instructionCount++
        markShapeNotSimple()
        countSwitchCases(dflt, labels)
    }

    /** Each case adds a decision point; labels of the default branch (gaps, cases that share it) are not cases. */
    private fun countSwitchCases(dflt: Label, labels: Array<out Label>) {
        val cases = labels.count { it != dflt }
        switchCaseCount += cases
        cyclomaticComplexity += cases
    }

    // Count other instruction types
    override fun visitIntInsn(opcode: Int, operand: Int) {
        instructionCount++
        record(ShapeInsn(opcode))
    }

    override fun visitVarInsn(opcode: Int, varIndex: Int) {
        instructionCount++
        record(ShapeInsn(opcode, varIndex = varIndex))
    }

    override fun visitLdcInsn(value: Any) {
        instructionCount++
        record(ShapeInsn(Opcodes.LDC))
        // Class literals (Foo.class) and method type constants
        if (value is Type) {
            addMethodOrClassType(value)
        }
    }

    override fun visitIincInsn(varIndex: Int, increment: Int) {
        instructionCount++
        record(ShapeInsn(Opcodes.IINC, varIndex = varIndex))
    }

    override fun visitMultiANewArrayInsn(descriptor: String, numDimensions: Int) {
        instructionCount++
        record(ShapeInsn(Opcodes.MULTIANEWARRAY, descriptor = descriptor))
        addTypeAsDependency(Type.getType(descriptor))
    }

    // Visible and invisible (CLASS retention) annotations are both compile-time dependencies
    override fun visitAnnotation(descriptor: String, visible: Boolean): AnnotationVisitor? {
        _annotations.add(descriptor)
        addTypeAsDependency(Type.getType(descriptor), DependencyType.ANNOTATION)
        return null // Only need presence, not annotation values
    }

    override fun visitParameterAnnotation(parameter: Int, descriptor: String, visible: Boolean): AnnotationVisitor? {
        addTypeAsDependency(Type.getType(descriptor), DependencyType.ANNOTATION)
        return null
    }

    override fun visitMaxs(maxStack: Int, maxLocals: Int) {
        this.maxStack = maxStack
        this.maxLocals = maxLocals
    }

    private fun addDependency(internalName: String, type: DependencyType = DependencyType.DEPENDENCY) {
        if (internalName != currentClass) {
            // Only update if not already present, or if new type is more specific
            // Priority: INHERITANCE > COMPOSITION > ANNOTATION > DEPENDENCY
            val currentType = _typedDependencies[internalName]
            if (currentType == null || type.priority > currentType.priority) {
                _typedDependencies[internalName] = type
            }
        }
    }

    private val DependencyType.priority: Int
        get() = when (this) {
            DependencyType.INHERITANCE -> INHERITANCE_PRIORITY
            DependencyType.COMPOSITION -> COMPOSITION_PRIORITY
            DependencyType.ANNOTATION -> ANNOTATION_PRIORITY
            DependencyType.DEPENDENCY -> DEPENDENCY_PRIORITY
        }

    private companion object {
        const val INTRINSICS = "kotlin/jvm/internal/Intrinsics"
        const val PENDING_CHECK_INSNS = 2
        val PARAMETER_CHECKS = setOf("checkNotNullParameter", "checkParameterIsNotNull")
        val FIELD_HANDLE_TAGS = setOf(Opcodes.H_GETFIELD, Opcodes.H_GETSTATIC, Opcodes.H_PUTFIELD, Opcodes.H_PUTSTATIC)
        const val INHERITANCE_PRIORITY = 4
        const val COMPOSITION_PRIORITY = 3
        const val ANNOTATION_PRIORITY = 2
        const val DEPENDENCY_PRIORITY = 1
    }

    private fun addTypeAsDependency(type: Type, depType: DependencyType = DependencyType.DEPENDENCY) {
        when (type.sort) {
            Type.OBJECT -> addDependency(type.internalName, depType)
            Type.ARRAY -> {
                var elementType = type
                while (elementType.sort == Type.ARRAY) {
                    elementType = Type.getType(elementType.descriptor.substring(1))
                }
                if (elementType.sort == Type.OBJECT) {
                    addDependency(elementType.internalName, depType)
                }
            }
            // Primitives: ignore (no dependency)
        }
    }
}
