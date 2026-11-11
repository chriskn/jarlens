package com.jarlens.model

/**
 * Represents a constructor within a class.
 *
 * In JVM bytecode, constructors are special methods named <init>. They are responsible
 * for initializing new instances of a class. The visibility of a constructor affects
 * whether the class can be instantiated from outside its package or by subclasses.
 *
 * @property descriptor JVM method descriptor (e.g., "(Ljava/lang/String;I)V" for a constructor
 *                      taking String and int parameters). All constructors have void return type (V).
 * @property visibility Access level (PUBLIC, PROTECTED, PACKAGE_PRIVATE, PRIVATE)
 */
data class Constructor(
    val descriptor: String, // JVM descriptor (e.g., "(Ljava/lang/String;I)V")
    val visibility: Visibility // Constructor visibility
)
