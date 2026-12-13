package com.github.chriskn.jarlens.model.metrics

/** What a [ValueDescriptor] describes; none of them is a metric (`18-DOMAIN.md`). */
enum class DescriptorKind {
    PROPERTY, // read from the bytecode
    CLASSIFICATION, // derived by a JarLens rule
    RELATION // points to another element
}

/**
 * Columns of the reports that are not metrics: properties, classifications and relations of methods and classes.
 * They have a legend text like the metrics, but no category and no thresholds.
 */
enum class ValueDescriptor(
    val id: String,
    val description: String,
    val kind: DescriptorKind,
    val level: MetricLevel,
    val columnName: String
) {
    IS_LAMBDA(
        id = "isLambda",
        description = "True if the method is the compiled body of a lambda, not a declared method",
        kind = DescriptorKind.CLASSIFICATION,
        level = MetricLevel.METHOD,
        columnName = "Is Lambda"
    ),
    IS_STATIC(
        id = "isStatic",
        description = "True for static methods (ACC_STATIC). The descriptor does not show it",
        kind = DescriptorKind.PROPERTY,
        level = MetricLevel.METHOD,
        columnName = "Is Static"
    ),
    HAS_BODY(
        id = "hasBody",
        description = "False for abstract and native methods, which have no code (Instructions is 0). Methods " +
            "without a body are not behavioural (Accessor Ratio, Delegation Ratio)",
        kind = DescriptorKind.PROPERTY,
        level = MetricLevel.METHOD,
        columnName = "Has Body"
    ),
    IS_GENERATED(
        id = "isGenerated",
        description = "True for compiler-generated methods: data class componentN/copy/equals/hashCode/toString, " +
            "record equals/hashCode/toString, enum values/valueOf. Other synthetic methods are not listed. " +
            "Generated methods are not behavioural (Accessor Ratio, Delegation Ratio)",
        kind = DescriptorKind.CLASSIFICATION,
        level = MetricLevel.METHOD,
        columnName = "Is Generated"
    ),
    ENCLOSING_METHOD(
        id = "enclosingMethod",
        description = "For a lambda body: name and descriptor of the method of the same class that creates it " +
            "(another lambda for nested lambdas). For the methods of a Kotlin lambda compiled to a class " +
            "(e.g. a suspend lambda): the method that creates the class. Sum a method's CC with its lambdas' " +
            "through this column. Empty otherwise",
        kind = DescriptorKind.RELATION,
        level = MetricLevel.METHOD,
        columnName = "Enclosing Method"
    ),
    FIRST_LINE(
        id = "firstLine",
        description = "Smallest source line number of the method (LineNumberTable). Empty without debug info, " +
            "for methods without a body and for code the Kotlin compiler generates without line numbers " +
            "(data class members, static initializers of objects, lambda class constructors)",
        kind = DescriptorKind.PROPERTY,
        level = MetricLevel.METHOD,
        columnName = "First Line"
    ),
    DECLARING_CLASS(
        id = "declaringClass",
        description = "Class the method was compiled into: the class itself, or the anonymous class (always merged) " +
            "or the nested class (when nested classes are merged) it comes from. Tells apart methods of one class " +
            "with the same name and descriptor",
        kind = DescriptorKind.RELATION,
        level = MetricLevel.METHOD,
        columnName = "Declaring Class"
    ),
    METHOD_KIND(
        id = "methodKind",
        description = "What the method does, from its bytecode shape: CONSTRUCTOR, GETTER, SETTER, " +
            "FACTORY (creates an instance of another type), DELEGATE (only forwards to another class " +
            "of the JAR) or OTHER",
        kind = DescriptorKind.CLASSIFICATION,
        level = MetricLevel.METHOD,
        columnName = "Kind"
    ),
    METHOD_VISIBILITY(
        id = "methodVisibility",
        description = "Method visibility (public, protected, package-private, private)",
        kind = DescriptorKind.PROPERTY,
        level = MetricLevel.METHOD,
        columnName = "Visibility"
    ),
    FRAMEWORK_INSTANTIATED(
        id = "frameworkInstantiated",
        description = "How the class is created by a framework rather than by code in the JAR: " +
            "services (listed in META-INF/services), spi-factory (returned by a method of a services class), " +
            "bean (returned by a @Bean or @Produces method), annotation:<Name> (carries a DI, JAX-RS, JPA or " +
            "serialisation annotation). Empty = created by code or not detectable. Classes with Ca = 0 and " +
            "this flag are used by the framework, not unused",
        kind = DescriptorKind.CLASSIFICATION,
        level = MetricLevel.CLASS,
        columnName = "Framework Instantiated"
    ),
    CLASS_KIND(
        id = "kind",
        description = "Interface, Annotation, Enum, Record, FileFacade (Kotlin top-level functions and properties, " +
            "*Kt), Companion, Object (Kotlin singleton), DataClass (Kotlin data class), Synthetic " +
            "(compiler-generated class), Abstract or Class. Kotlin kinds are read from kotlin.Metadata",
        kind = DescriptorKind.CLASSIFICATION,
        level = MetricLevel.CLASS,
        columnName = "Kind"
    ),
    SOURCE_FILE(
        id = "sourceFile",
        description = "File the class was compiled from (SourceFile attribute, for example Foo.kt). With Package it " +
            "names the source file, the fallback key to join with a source tree when Class does not match (Kotlin " +
            "FooKt facades, several classes per file). Empty if the compiler left the attribute out",
        kind = DescriptorKind.PROPERTY,
        level = MetricLevel.CLASS,
        columnName = "Source File"
    ),
    CLASS_VISIBILITY(
        id = "classVisibility",
        description = "Class visibility level (PUBLIC, PROTECTED, PACKAGE_PRIVATE, PRIVATE)",
        kind = DescriptorKind.PROPERTY,
        level = MetricLevel.CLASS,
        columnName = "Visibility"
    ),
    CLASS_TYPE(
        id = "classType",
        description = "Class type (Class, Interface, Abstract, Enum)",
        kind = DescriptorKind.CLASSIFICATION,
        level = MetricLevel.CLASS,
        columnName = "Type"
    )
}
