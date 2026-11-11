package com.jarlens.model

data class Dependency(
    val from: String, // Fully qualified class name (e.g., "com.example.Service")
    val to: String, // Fully qualified class name (e.g., "com.example.Repository")
    val type: DependencyType
)
