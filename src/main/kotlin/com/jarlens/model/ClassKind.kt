package com.jarlens.model

/**
 * What a class is, from its access flags, its supertype and `kotlin.Metadata`. Finer than the `Type` column
 * (Class, Interface, Abstract, Enum): Kotlin file facades, companions, objects and data classes, Java records,
 * annotations and compiler-generated classes need different handling in cohesion, data class and review rules.
 *
 * @property label the name in every output (CSV, Excel, JSON)
 */
enum class ClassKind(val label: String) {
    ANNOTATION("Annotation"),
    INTERFACE("Interface"),
    ENUM("Enum"),
    RECORD("Record"),
    FILE_FACADE("FileFacade"), // Kotlin top-level functions and properties (*Kt), multi-file facades and parts
    SYNTHETIC("Synthetic"), // Compiler-generated: Kotlin lambda classes, $WhenMappings, SAM wrappers, ACC_SYNTHETIC
    COMPANION("Companion"),
    OBJECT("Object"), // Kotlin object or data object
    DATA_CLASS("DataClass"), // Kotlin data class
    ABSTRACT("Abstract"),
    CLASS("Class")
}
