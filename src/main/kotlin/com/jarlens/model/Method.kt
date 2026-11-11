package com.jarlens.model

import org.objectweb.asm.Type

/**
 * Represents a method within a class, with coupling and complexity metrics.
 */
data class Method(
    val name: String, // Method name (e.g., "calculateTotal")
    val descriptor: String, // JVM descriptor (e.g., "(II)I" for int method(int, int))
    val incomingCalls: Set<MethodCall> = emptySet(), // Methods that call this method
    val outgoingCalls: Set<MethodCall> = emptySet(), // Methods this method calls
    val selfFieldAccesses: Set<String> = emptySet(), // Field names accessed on own class (for LCOM4)
    val visibility: Visibility = Visibility.PUBLIC, // Method visibility level (defaults to PUBLIC)
    val cyclomaticComplexity: Int = 1, // Cyclomatic complexity (decision points)
    val instructionCount: Int = 0, // Total bytecode instructions (approximation of method size)
    val loopCount: Int = 0, // Number of loops (backward jumps grouped by loop header)
    val maxLoopNestingDepth: Int = 0, // Deepest loop nesting (0 = no loops, 1 = loop, 2 = loop in loop)
    val maxStack: Int = 0, // JVM operand stack depth required (expression complexity)
    val maxLocals: Int = 0 // Local variable slots: this + parameters + local variables
) {
    /**
     * Parameter count: number of parameters this method accepts.
     * Extracted from method descriptor via ASM Type parsing.
     * High parameter count (>5) may indicate code smell.
     */
    val parameterCount: Int
        get() = Type.getMethodType(descriptor).argumentTypes.size

    companion object {
        const val CYCLOMATIC_COMPLEXITY_THRESHOLD = 10
    }

    /** Signature combining name and descriptor for unique identification */
    val signature: String
        get() = "$name$descriptor"

    /** Fan-in: number of methods that call this method */
    val fanIn: Int
        get() = incomingCalls.size

    /** Fan-out: number of methods this method calls */
    val fanOut: Int
        get() = outgoingCalls.size

    /**
     * Coupling factor: normalized method coupling metric.
     * I = fanOut / (fanIn + fanOut). Range 0.0 to 1.0. NaN if no calls.
     */
    val couplingFactor: Double
        get() = if (fanIn + fanOut == 0) {
            Double.NaN
        } else {
            fanOut.toDouble() / (fanIn + fanOut)
        }

    /**
     * Returns true if this method is public (externally accessible).
     */
    val isPublic: Boolean
        get() = visibility == Visibility.PUBLIC

    /**
     * Returns true if this method is private (only accessible within declaring class).
     */
    val isPrivate: Boolean
        get() = visibility == Visibility.PRIVATE

    /**
     * Returns true if method is complex (cyclomatic complexity > 10).
     * High complexity indicates testing and maintenance difficulty.
     * Based on NIST recommendation threshold.
     */
    val isComplex: Boolean
        get() = cyclomaticComplexity > CYCLOMATIC_COMPLEXITY_THRESHOLD
}
