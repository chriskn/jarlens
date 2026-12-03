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
    val displayName: String,
    val description: String,
    val kind: DescriptorKind,
    val level: MetricLevel,
    val csvHeader: String
) {
    IS_LAMBDA(
        id = "isLambda",
        displayName = "Lambda",
        description = "True if the method is the compiled body of a lambda, not a declared method",
        kind = DescriptorKind.CLASSIFICATION,
        level = MetricLevel.METHOD,
        csvHeader = "Is Lambda"
    ),
    IS_STATIC(
        id = "isStatic",
        displayName = "Static",
        description = "True for static methods (ACC_STATIC); the descriptor does not show it",
        kind = DescriptorKind.PROPERTY,
        level = MetricLevel.METHOD,
        csvHeader = "Is Static"
    ),
    HAS_BODY(
        id = "hasBody",
        displayName = "Has Body",
        description = "False for abstract and native methods, which have no code (Instructions = 0). " +
            "Methods without a body are not behavioural (Accessor Ratio, Delegation Ratio)",
        kind = DescriptorKind.PROPERTY,
        level = MetricLevel.METHOD,
        csvHeader = "Has Body"
    ),
    IS_GENERATED(
        id = "isGenerated",
        displayName = "Generated",
        description = "True for compiler-generated methods: data class componentN/copy/equals/hashCode/toString, " +
            "record equals/hashCode/toString, enum values/valueOf. Other synthetic methods are not listed. " +
            "Generated methods are not behavioural (Accessor Ratio, Delegation Ratio)",
        kind = DescriptorKind.CLASSIFICATION,
        level = MetricLevel.METHOD,
        csvHeader = "Is Generated"
    ),
    ENCLOSING_METHOD(
        id = "enclosingMethod",
        displayName = "Enclosing Method",
        description = "For a lambda body: name and descriptor of the method of the same class that creates it " +
            "(another lambda for nested lambdas). For the methods of a Kotlin lambda compiled to a class " +
            "(e.g. a suspend lambda): the method that creates the class. Sum a method's CC with its lambdas' " +
            "through this column. Empty otherwise",
        kind = DescriptorKind.RELATION,
        level = MetricLevel.METHOD,
        csvHeader = "Enclosing Method"
    ),
    FIRST_LINE(
        id = "firstLine",
        displayName = "First Line",
        description = "Smallest source line number of the method (LineNumberTable). Empty without debug info, " +
            "for methods without a body and for code the Kotlin compiler generates without line numbers " +
            "(data class members, static initializers of objects, lambda class constructors)",
        kind = DescriptorKind.PROPERTY,
        level = MetricLevel.METHOD,
        csvHeader = "First Line"
    ),
    DECLARING_CLASS(
        id = "declaringClass",
        displayName = "Declaring Class",
        description = "Class the method was compiled into: the class itself, or the anonymous class (always merged) " +
            "or nested class (with --merge-nested) it comes from. Tells apart methods of one class with the same " +
            "name and descriptor",
        kind = DescriptorKind.RELATION,
        level = MetricLevel.METHOD,
        csvHeader = "Declaring Class"
    ),
    METHOD_KIND(
        id = "methodKind",
        displayName = "Kind",
        description = "What the method does, from its bytecode shape: CONSTRUCTOR, GETTER, SETTER, " +
            "FACTORY (creates an instance of another type), DELEGATE (only forwards to another class " +
            "of the JAR) or OTHER",
        kind = DescriptorKind.CLASSIFICATION,
        level = MetricLevel.METHOD,
        csvHeader = "Kind"
    ),
    METHOD_VISIBILITY(
        id = "methodVisibility",
        displayName = "Visibility",
        description = "Method visibility (public, protected, package-private, private)",
        kind = DescriptorKind.PROPERTY,
        level = MetricLevel.METHOD,
        csvHeader = "Visibility"
    ),
    FRAMEWORK_INSTANTIATED(
        id = "frameworkInstantiated",
        displayName = "Framework Instantiated",
        description = "How the class is created by a framework rather than by code in the JAR: " +
            "services (listed in META-INF/services), spi-factory (returned by a method of a services class), " +
            "bean (returned by a @Bean or @Produces method), annotation:<Name> (carries a DI, JAX-RS, JPA or " +
            "serialisation annotation). Empty = created by code or not detectable. Classes with Ca = 0 and " +
            "this flag are used by the framework, not unused",
        kind = DescriptorKind.CLASSIFICATION,
        level = MetricLevel.CLASS,
        csvHeader = "Framework Instantiated"
    ),
    CLASS_KIND(
        id = "kind",
        displayName = "Kind",
        description = "Kind: Interface, Annotation, Enum, Record, FileFacade (Kotlin top-level functions and " +
            "properties, *Kt), Companion, Object (Kotlin singleton), DataClass (Kotlin data class), Synthetic " +
            "(compiler-generated class), Abstract, Class. Kotlin kinds are read from kotlin.Metadata",
        kind = DescriptorKind.CLASSIFICATION,
        level = MetricLevel.CLASS,
        csvHeader = "Kind"
    ),
    SOURCE_FILE(
        id = "sourceFile",
        displayName = "Source File",
        description = "File the class was compiled from (SourceFile attribute, e.g. Foo.kt). With Package it " +
            "names the source file, the fallback key to join with a source tree when Class does not match " +
            "(Kotlin FooKt facades, several classes per file). Empty if the compiler left the attribute out",
        kind = DescriptorKind.PROPERTY,
        level = MetricLevel.CLASS,
        csvHeader = "Source File"
    ),
    CLASS_VISIBILITY(
        id = "classVisibility",
        displayName = "Visibility",
        description = "Class visibility level (PUBLIC, PROTECTED, PACKAGE_PRIVATE, PRIVATE)",
        kind = DescriptorKind.PROPERTY,
        level = MetricLevel.CLASS,
        csvHeader = "Visibility"
    ),
    CLASS_TYPE(
        id = "classType",
        displayName = "Type",
        description = "Class type (Class, Interface, Abstract, Enum)",
        kind = DescriptorKind.CLASSIFICATION,
        level = MetricLevel.CLASS,
        csvHeader = "Type"
    )
}
