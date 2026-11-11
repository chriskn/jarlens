package com.jarlens.model

import kotlinx.serialization.Serializable

@Serializable
data class PackageDependency(
    val from: String, // Source package name
    val to: String, // Target package name
    val classCount: Int // Number of class-level dependencies aggregated
)
