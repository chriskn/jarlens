package com.github.chriskn.jarlens.model.code

/**
 * Represents a method-to-method call relationship.
 * Used for building the method call graph and calculating fan-in/fan-out metrics.
 */
data class MethodCall(
    val fromClass: String, // Fully qualified class name of caller
    val fromMethod: String, // Method signature: "name(descriptor)"
    val toClass: String, // Fully qualified class name of the callee
    val toMethod: String, // Method signature: "name(descriptor)"
    val type: DependencyType, // DEPENDENCY, COMPOSITION, INHERITANCE, ANNOTATION
    // The classes the two methods were compiled into: they tell merged methods of the same signature apart
    val fromDeclaringClass: String = fromClass,
    val toDeclaringClass: String = toClass
)
