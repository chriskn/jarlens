package com.jarlens.parser

/** One recorded instruction of a method body. Unused operands stay at their defaults. */
// TODO Refactor: was ist Insn? Hole class is hard to understand/need explenation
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
