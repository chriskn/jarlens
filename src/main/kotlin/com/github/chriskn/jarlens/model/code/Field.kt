package com.github.chriskn.jarlens.model.code

/**
 * Represents a field within a class.
 *
 * Fields are class-level variables that hold state. This model captures
 * their metadata including visibility, type descriptor, and modifiers.
 */
data class Field(
    val name: String, // Field name (e.g., "userId")
    val descriptor: String, // JVM type descriptor (e.g., "Ljava/lang/String;" for String)
    val visibility: Visibility, // Access level (PUBLIC, PROTECTED, PACKAGE_PRIVATE, PRIVATE)
    val isStatic: Boolean = false, // True if field is static (class-level)
    val isFinal: Boolean = false, // True if field is final (immutable)
    // Class the field was compiled into: the class itself (null), or a merged anonymous or nested class
    val declaringClass: String? = null
)
