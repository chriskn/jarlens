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
    val maxLocals: Int = 0, // Local variable slots: this + parameters + local variables
    val switchCaseCount: Int = 0, // Cases of tableswitch/lookupswitch instructions (default branch excluded)
    val kind: MethodKind = MethodKind.OTHER, // What the method does, from its bytecode shape
    val accessedField: FieldRef? = null, // Field behind a getter or setter; internal, not exported
    val foreignDataAccesses: Set<FieldRef> = emptySet(), // Fields of unrelated JAR classes accessed (ATFD)
    // Further foreign fields reached through abstract accessors whose JAR implementations are all plain accessors
    val resolvedAccessorData: Set<FieldRef> = emptySet(),
    val isGenerated: Boolean = false, // Compiler-generated (data class, record and enum members); not behavioural
    val isStatic: Boolean = false, // ACC_STATIC
    val hasBody: Boolean = true, // False for abstract and native methods
    val enclosingMethod: String? = null, // For a lambda body: name + descriptor of the method that creates it
    val firstLine: Int? = null, // Smallest line number of the method; null without debug info
    // Class the method was compiled into: the class itself, or a merged anonymous or nested class
    val declaringClass: String? = null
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
        private val DATA_CLASS_COMPONENT = Regex("component\\d+")

        /** javac (`lambda$run$0`) and Kotlin (`run$lambda$1`, `run$lambda-2`) lambda body names. */
        fun isLambdaName(name: String): Boolean =
            name.startsWith("lambda\$") || name.contains("\$lambda$") || name.contains("\$lambda-")
    }

    /** True for the `componentN` and `copy` methods the Kotlin compiler generates for data classes. */
    val isKotlinDataClassGenerated: Boolean
        get() = DATA_CLASS_COMPONENT.matches(name) || name == "copy" || name == "copy\$default"

    /** Access To Foreign Data: fields of unrelated classes of the JAR this method reads or writes. */
    val atfd: Int
        get() = foreignDataAccesses.size

    /** ATFD plus the fields reached through interface or abstract accessors with plain implementations. */
    val atfdResolved: Int
        get() = (foreignDataAccesses + resolvedAccessorData).size

    /** True if this method is the compiled body of a lambda rather than a declared method. */
    val isLambda: Boolean
        get() = isLambdaName(name)

    /**
     * Distinct classes of the JAR this method calls, excluding its own class.
     * Calls into classes outside the JAR are not part of the call graph and not counted.
     */
    val distinctCalledClasses: Int
        get() = outgoingCalls.filter { it.toClass != it.fromClass }.mapTo(mutableSetOf()) { it.toClass }.size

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
