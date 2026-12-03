package com.github.chriskn.jarlens.parser

/**
 * One recorded instruction of a method body ("insn" is the short form of instruction that ASM uses). [opcode] is the
 * JVM opcode (`org.objectweb.asm.Opcodes`), for example `GETFIELD` or `ARETURN`. Only the operands the classifier
 * reads are kept, and the ones an opcode does not use stay at their defaults: [owner], [name] and [descriptor] of the
 * field or method it refers to, and [varIndex] of the local variable of a load or store (`aload_0` is the opcode
 * `ALOAD` with 0).
 */
data class ShapeInsn(
    val opcode: Int,
    val owner: String = "",
    val name: String = "",
    val descriptor: String = "",
    val varIndex: Int = -1
)

/**
 * The instruction sequence of a small method body, used to classify the method.
 * Labels are not recorded. [isSimple] is false for bodies with switches, exception handlers or
 * more than [MAX_INSNS] instructions; such bodies carry no instructions and are never classified.
 */
data class BodyShape(val insns: List<ShapeInsn>, val isSimple: Boolean = true) {
    companion object {
        const val MAX_INSNS = 12
        val EMPTY = BodyShape(emptyList())
        val NOT_SIMPLE = BodyShape(emptyList(), isSimple = false)
    }
}
