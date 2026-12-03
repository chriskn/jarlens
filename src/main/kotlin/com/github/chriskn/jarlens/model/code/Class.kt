package com.github.chriskn.jarlens.model.code

/**
 * A class of the JAR with its parsed data. The metrics of a class are values of the Metrics stage
 * (`analysis.metrics`), its dependencies edges of the code graph (`model.graph`); neither is a property of this class.
 */
data class Class(
    val name: String, // Fully qualified name
    val methods: List<Method>,
    val isAbstract: Boolean = false, // True if class is abstract
    val isInterface: Boolean = false, // True if this is an interface
    val isEnum: Boolean = false, // True if this is an enum
    val superClassName: String? = null, // Fully qualified superclass name for inheritance metrics
    val depthOfInheritance: Int = 0, // DIT: Max length from class to root of hierarchy
    val numberOfChildren: Int = 0, // NOC: Count of direct subclasses
    val visibility: Visibility = Visibility.PUBLIC, // Class visibility level (defaults to PUBLIC)
    val fields: List<Field> = emptyList(), // Fields declared in this class
    // How a framework creates the class: services, spi-factory, bean, annotation:<Name>; empty if not detected
    val frameworkInstantiated: List<String> = emptyList(),
    val kind: ClassKind = ClassKind.CLASS, // From flags, supertype and kotlin.Metadata; finer than the Type column
    // Compiler-generated methods, including synthetic ones that are not in [methods] (Generated Methods)
    val generatedMethodCount: Int = 0,
    val sourceFile: String = "", // File name from the SourceFile attribute (Foo.kt); the fallback key to a source tree
    val syntheticMethods: List<SyntheticMethod> = emptyList() // Generated methods that are not in [methods]
) {
    /** The Type column (Interface, Abstract, Enum, Class), the one rule every output uses. */
    val coarseType: CoarseType
        get() = when {
            isInterface -> CoarseType.INTERFACE
            isAbstract -> CoarseType.ABSTRACT
            isEnum -> CoarseType.ENUM
            else -> CoarseType.CLASS
        }

    /**
     * The class [method] was compiled into: this class, or the anonymous or nested class merged into
     * it. A method without that information (built by hand, not parsed) belongs to this class.
     */
    fun declaringClassOf(method: Method): String = method.declaringClass ?: name
}
