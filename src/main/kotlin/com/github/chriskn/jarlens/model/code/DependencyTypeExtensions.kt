package com.github.chriskn.jarlens.model.code

private const val INHERITANCE_PRIORITY = 4
private const val COMPOSITION_PRIORITY = 3
private const val ANNOTATION_PRIORITY = 2
private const val DEPENDENCY_PRIORITY = 1

/**
 * Priority for dependency type merging.
 * Higher priority types take precedence when merging dependencies.
 */
val DependencyType.priority: Int
    get() = when (this) {
        DependencyType.INHERITANCE -> INHERITANCE_PRIORITY
        DependencyType.COMPOSITION -> COMPOSITION_PRIORITY
        DependencyType.ANNOTATION -> ANNOTATION_PRIORITY
        DependencyType.DEPENDENCY -> DEPENDENCY_PRIORITY
    }
