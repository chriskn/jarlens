package com.github.chriskn.jarlens.model.code

/**
 * A package of the JAR with its classes. The metrics of a package are values of the Metrics stage
 * (`analysis.metrics`), not properties of this class.
 */
data class Package(
    val name: String, // Package name (e.g., "com.example.service")
    val classes: List<Class>
)
