package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.parser.BodyShape
import com.github.chriskn.jarlens.parser.ShapeInsn
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type

/** What the classifier needs to know about the surrounding JAR. All names are internal names. */
interface KindContext {
    /** The declaring class, plus the outer class if the declaring class is a Kotlin companion. */
    val ownTypes: Set<String>

    fun isInJar(owner: String): Boolean

    /** The field read or written by the synthetic static accessor `owner.method`, if it is one. */
    fun syntheticFieldAccessor(owner: String, method: String): FieldRef?
}

data class KindResult(val kind: MethodKind, val accessedField: FieldRef? = null)

/**
 * Classifies a method by its bytecode shape, never by its name. Pure: no ASM reader involved.
 *
 * The rules look at the recorded instructions of a small body ([BodyShape]) and accept only the exact patterns that
 * the Java and Kotlin compilers emit:
 * - **getter**: reads one own field and returns it (`aload_0; getfield F; xreturn`, or `getstatic F; xreturn`);
 *   a Kotlin `lateinit` getter has an extra null check that throws, which is recognised as a fixed tail.
 *   A call of a synthetic static accessor counts when [KindContext.syntheticFieldAccessor] knows its field.
 * - **setter**: one parameter is stored into one own field, then `return`.
 * - **factory**: `new X; dup; <loads>; invokespecial X.<init>; areturn` where X is not an own type, so a method that
 *   only creates another class is not counted as work on the own state.
 * - **delegate**: loads a receiver (an own field or a parameter, never a bare `this`) and the arguments, calls one
 *   method of another class of the JAR and returns its result; nothing else happens in the body.
 *
 * Constructors are recognised by name; synthetic methods, lambdas, `<clinit>` and bodies that are not simple are
 * OTHER. The rules run in the order above and the first match wins.
 */
@Suppress("TooManyFunctions") // One small function per kind rule
object MethodKindClassifier {

    private val OTHER = KindResult(MethodKind.OTHER)
    private val FACTORY = KindResult(MethodKind.FACTORY)
    private val DELEGATE = KindResult(MethodKind.DELEGATE)

    private const val INTRINSICS = "kotlin/jvm/internal/Intrinsics"
    private const val LATEINIT_THROW = "throwUninitializedPropertyAccessException"
    private const val LATEINIT_THROW_INDEX = 5
    private const val INSTANCE_READ_LENGTH = 2
    private const val FACTORY_MIN_LENGTH = 4

    // dup, ifnull, areturn, pop, ldc, invokestatic throw, aconst_null, areturn
    private val LATEINIT_TAIL = listOf(
        Opcodes.DUP,
        Opcodes.IFNULL,
        Opcodes.ARETURN,
        Opcodes.POP,
        Opcodes.LDC,
        Opcodes.INVOKESTATIC,
        Opcodes.ACONST_NULL,
        Opcodes.ARETURN
    )

    private val LOADS = Opcodes.ILOAD..Opcodes.ALOAD
    private val CALLS = setOf(Opcodes.INVOKEVIRTUAL, Opcodes.INVOKEINTERFACE)
    private val POPS = setOf(Opcodes.POP, Opcodes.POP2)
    private val CONSTANTS = setOf(Opcodes.LDC, Opcodes.ACONST_NULL, Opcodes.BIPUSH, Opcodes.SIPUSH) +
        (Opcodes.ICONST_M1..Opcodes.DCONST_1)

    @Suppress("LongParameterList")
    fun classify(
        name: String,
        descriptor: String,
        isStatic: Boolean,
        isSynthetic: Boolean,
        shape: BodyShape,
        context: KindContext
    ): KindResult = when {
        isSynthetic || Method.isLambdaName(name) || name == "<clinit>" -> OTHER
        name == "<init>" -> KindResult(MethodKind.CONSTRUCTOR)
        !shape.isSimple || shape.insns.isEmpty() -> OTHER
        else -> {
            val type = Type.getMethodType(descriptor)
            getter(type, isStatic, shape.insns, context)
                ?: setter(type, isStatic, shape.insns, context)
                ?: factory(type, shape.insns, context)
                ?: delegate(shape.insns, context)
                ?: OTHER
        }
    }

    /**
     * The field behind a synthetic static accessor: `getstatic F; xreturn` or
     * `xload_0; putstatic F; return`. Null for any other body.
     */
    fun syntheticAccessorField(descriptor: String, isStatic: Boolean, shape: BodyShape): FieldRef? {
        val insns = shape.insns
        val argCount = Type.getMethodType(descriptor).argumentTypes.size
        val eligible = isStatic && shape.isSimple
        val read = eligible && matches(insns, { it.opcode == Opcodes.GETSTATIC }, ::isReturn) && argCount == 0
        val write = eligible && matches(insns, { isLoad(it, 0) }, { it.opcode == Opcodes.PUTSTATIC }, ::isVoidReturn) &&
            argCount == 1
        return when {
            read -> FieldRef(insns[0].owner, insns[0].name)
            write -> FieldRef(insns[1].owner, insns[1].name)
            else -> null
        }
    }

    private fun getter(type: Type, isStatic: Boolean, insns: List<ShapeInsn>, ctx: KindContext): KindResult? {
        val prefix = if (type.argumentTypes.isEmpty() && type.returnType.sort != Type.VOID) {
            readPrefix(insns, isStatic, ctx)
        } else {
            null
        }
        val tail = insns.drop(prefix?.second ?: 0)
        val endsInReturn = (tail.size == 1 && isReturn(tail[0])) || isLateinitTail(tail)
        return prefix?.first?.takeIf { endsInReturn && it.owner in ctx.ownTypes }?.let {
            KindResult(
                MethodKind.GETTER,
                it
            )
        }
    }

    /** The field read by the leading instructions and how many instructions that took. */
    private fun readPrefix(insns: List<ShapeInsn>, isStatic: Boolean, ctx: KindContext): Pair<FieldRef, Int>? {
        val first = insns[0]
        return when {
            first.opcode == Opcodes.GETSTATIC -> FieldRef(first.owner, first.name) to 1
            first.opcode == Opcodes.INVOKESTATIC && first.descriptor.startsWith("()") ->
                ctx.syntheticFieldAccessor(first.owner, first.name + first.descriptor)?.let { it to 1 }
            !isStatic && isThis(first) && insns.size > 1 && insns[1].opcode == Opcodes.GETFIELD ->
                FieldRef(insns[1].owner, insns[1].name) to INSTANCE_READ_LENGTH
            else -> null
        }
    }

    private fun isLateinitTail(tail: List<ShapeInsn>): Boolean =
        tail.map { it.opcode } == LATEINIT_TAIL &&
            tail[LATEINIT_THROW_INDEX].owner == INTRINSICS && tail[LATEINIT_THROW_INDEX].name == LATEINIT_THROW

    private fun setter(type: Type, isStatic: Boolean, insns: List<ShapeInsn>, ctx: KindContext): KindResult? {
        if (type.argumentTypes.size != 1 || type.returnType.sort != Type.VOID) return null
        val slot = if (isStatic) 0 else 1
        val field = when {
            matches(insns, ::isThis, { isLoad(it, slot) }, { it.opcode == Opcodes.PUTFIELD }, ::isVoidReturn) ->
                insns[2].let { FieldRef(it.owner, it.name) }
            matches(insns, { isLoad(it, slot) }, { it.opcode == Opcodes.PUTSTATIC }, ::isVoidReturn) ->
                insns[1].let { FieldRef(it.owner, it.name) }
            matches(insns, { isLoad(it, slot) }, { it.opcode == Opcodes.INVOKESTATIC }, ::isVoidReturn) ->
                insns[1].let { ctx.syntheticFieldAccessor(it.owner, it.name + it.descriptor) }
            else -> null
        }
        return field?.takeIf { it.owner in ctx.ownTypes }?.let { KindResult(MethodKind.SETTER, it) }
    }

    /** `new X; dup; <loads>; invokespecial X.<init>; [checkcast]; areturn` with X not an own type. */
    private fun factory(type: Type, insns: List<ShapeInsn>, ctx: KindContext): KindResult? {
        val referenceReturn = type.returnType.sort == Type.OBJECT || type.returnType.sort == Type.ARRAY
        val created = insns[0].owner
        val shapeOk = insns.size >= FACTORY_MIN_LENGTH && insns[0].opcode == Opcodes.NEW &&
            insns[1].opcode == Opcodes.DUP && insns.last().opcode == Opcodes.ARETURN
        val body = if (shapeOk) insns.subList(2, insns.size - 1) else emptyList()
        val withoutCast = if (body.lastOrNull()?.opcode == Opcodes.CHECKCAST) body.dropLast(1) else body
        val construct = withoutCast.lastOrNull()
        val constructs = construct != null && construct.opcode == Opcodes.INVOKESPECIAL &&
            construct.name == "<init>" && construct.owner == created
        val isFactory = referenceReturn && created !in ctx.ownTypes && constructs &&
            allLoads(withoutCast.dropLast(1), ctx)
        return if (isFactory) FACTORY else null
    }

    /** `<receiver>; <loads>; invoke{virtual,interface} Y.m; [checkcast | pop]; return` with Y in the JAR. */
    private fun delegate(insns: List<ShapeInsn>, ctx: KindContext): KindResult? {
        val callIndex = insns.indexOfFirst { it.opcode in CALLS }
        if (callIndex < 1) return null
        val call = insns[callIndex]
        val loads = insns.subList(0, callIndex)
        val tail = insns.subList(callIndex + 1, insns.size)
        val callable = call.owner !in ctx.ownTypes && ctx.isInJar(call.owner)
        val wellFormed = isDelegateTail(tail) && hasReceiver(loads) && allLoads(loads, ctx)
        return if (callable && wellFormed) DELEGATE else null
    }

    private fun isDelegateTail(tail: List<ShapeInsn>): Boolean = when (tail.size) {
        1 -> isReturn(tail[0]) || isVoidReturn(tail[0])
        2 -> (tail[0].opcode == Opcodes.CHECKCAST && isReturn(tail[1])) ||
            (tail[0].opcode in POPS && isVoidReturn(tail[1]))
        else -> false
    }

    /** A receiver is an own-field load or a parameter, but never a bare `this`. */
    private fun hasReceiver(loads: List<ShapeInsn>): Boolean {
        val first = loads[0]
        return when {
            first.opcode == Opcodes.GETSTATIC -> true
            isThis(first) -> loads.size > 1 && loads[1].opcode == Opcodes.GETFIELD
            else -> first.opcode in LOADS
        }
    }

    /** Argument loads: variables, own fields and constants. */
    private fun allLoads(insns: List<ShapeInsn>, ctx: KindContext): Boolean = insns.all {
        it.opcode in LOADS || it.opcode in CONSTANTS ||
            ((it.opcode == Opcodes.GETFIELD || it.opcode == Opcodes.GETSTATIC) && it.owner in ctx.ownTypes)
    }

    private fun matches(insns: List<ShapeInsn>, vararg checks: (ShapeInsn) -> Boolean): Boolean =
        insns.size == checks.size && insns.indices.all { checks[it](insns[it]) }

    private fun isThis(insn: ShapeInsn) = insn.opcode == Opcodes.ALOAD && insn.varIndex == 0

    private fun isLoad(insn: ShapeInsn, slot: Int) = insn.opcode in LOADS && insn.varIndex == slot

    private fun isReturn(insn: ShapeInsn) = insn.opcode in Opcodes.IRETURN..Opcodes.ARETURN

    private fun isVoidReturn(insn: ShapeInsn) = insn.opcode == Opcodes.RETURN
}
