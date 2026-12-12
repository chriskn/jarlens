package com.github.chriskn.jarlens.testdata

import com.github.chriskn.jarlens.model.code.DependencyType

// A class dependency as tests state it (`aDependency`); the model keeps dependencies as edges of the code graph.
data class Dependency(
    val from: String, // Fully qualified class name (e.g., "com.example.Service")
    val to: String, // Fully qualified class name (e.g., "com.example.Repository")
    val type: DependencyType
)
