package com.github.chriskn.jarlens.model.code

/** Why the compiler added a method: ACC_BRIDGE (generic or covariant override) or ACC_SYNTHETIC (everything else). */
enum class SyntheticKind { BRIDGE, SYNTHETIC }

/**
 * A method the compiler generated and the analysis does not count: bridges, `$values()`, `access$000` accessors and
 * Kotlin `foo$default` stubs. Lambda bodies are real code and stay in [Class.methods]. Listed in synthetic-methods.
 */
data class SyntheticMethod(
    val name: String,
    val descriptor: String,
    val kind: SyntheticKind,
    // Class the method was compiled into: the class itself, or a merged anonymous or nested class
    val declaringClass: String? = null
)
