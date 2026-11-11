package com.jarlens.model

/**
 * Represents a method-to-method call relationship or field access.
 * Used for building the method call graph and calculating fan-in/fan-out metrics.
 */
data class MethodCall(
    val fromClass: String, // Fully qualified class name of caller
    val fromMethod: String, // Method signature: "name(descriptor)"
    val toClass: String, // Fully qualified class name of callee or field owner
    val toMethod: String, // Method signature or field name for field access
    val type: DependencyType // DEPENDENCY, COMPOSITION, INHERITANCE, ANNOTATION
)
