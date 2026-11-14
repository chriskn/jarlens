package com.jarlens.model

/**
 * Categories for grouping related metrics.
 */
enum class MetricCategory {
    SIZE,
    COMPLEXITY,
    COUPLING,
    COHESION,
    INHERITANCE,
    DESIGN_QUALITY,
    STRUCTURAL,
    VISIBILITY
}

/**
 * Levels at which metrics can be measured.
 */
enum class MetricLevel {
    METHOD,
    CLASS,
    PACKAGE
}

/**
 * Thresholds for color coding metrics in reports.
 * @param high Values above this are colored red (high concern)
 * @param medium Values above this are colored orange (medium concern)
 * @param invertedScale If true, higher values are better (e.g., TCC)
 */
data class MetricThresholds(
    val high: Double,
    val medium: Double,
    val invertedScale: Boolean = false
)

// Shared by the Generated Methods and ratio descriptions
private const val GENERATED_METHODS = "data class componentN/copy/equals/hashCode/toString, record " +
    "equals/hashCode/toString, enum values/valueOf, synthetic and bridge methods"
private const val BEHAVIOURAL_METHODS = "Behavioural methods have a body and are no constructors, static " +
    "initializers, lambdas or generated methods ($GENERATED_METHODS)"
private const val ATFD_RESOLVED = "ATFD plus fields reached through interface or abstract getters and setters " +
    "whose JAR implementations are all plain accessors. With one implementation its field counts; with several, " +
    "the accessor counts once (its getter and setter together), for its declaring type"

/**
 * Centralized metadata for all metrics in JarLens.
 * Single source of truth for metric names, descriptions, categories, and thresholds.
 */
@Suppress("LongParameterList")
enum class MetricMetadata(
    val id: String,
    val displayName: String,
    val description: String,
    val categories: Set<MetricCategory>,
    val levels: Set<MetricLevel>,
    val csvHeader: String,
    val thresholds: MetricThresholds? = null
) {
    // ===== METHOD-LEVEL METRICS =====

    INSTRUCTION_COUNT(
        id = "instructionCount",
        displayName = "Instructions",
        description = "Bytecode instruction count (direct measure of implementation size)",
        categories = setOf(MetricCategory.SIZE),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Instructions"
    ),

    PARAMETER_COUNT(
        id = "parameterCount",
        displayName = "Params",
        description = "Parameter count (>5 = potential code smell)",
        categories = setOf(MetricCategory.SIZE),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Parameters",
        thresholds = MetricThresholds(high = 5.0, medium = 3.0)
    ),

    CYCLOMATIC_COMPLEXITY(
        id = "cyclomaticComplexity",
        displayName = "CC",
        description = "Cyclomatic complexity: decision points in control flow (McCabe). >10 = high complexity",
        categories = setOf(MetricCategory.COMPLEXITY),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Cyclomatic Complexity",
        thresholds = MetricThresholds(high = 10.0, medium = 5.0)
    ),

    LOOP_COUNT(
        id = "loopCount",
        displayName = "Loops",
        description = "Number of loops in the method (backward jumps grouped by loop header)",
        categories = setOf(MetricCategory.COMPLEXITY),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Loops"
    ),

    MAX_LOOP_NESTING_DEPTH(
        id = "maxLoopNestingDepth",
        displayName = "Max Loop Nesting",
        description = "Deepest loop nesting in the method (0 = no loops, 2 = loop inside a loop)",
        categories = setOf(MetricCategory.COMPLEXITY),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Max Loop Nesting"
    ),

    MAX_STACK(
        id = "maxStack",
        displayName = "Max Stack",
        description = "JVM operand stack depth: peak expression complexity. " +
            "Deeply chained calls or complex arithmetic push this up.",
        categories = setOf(MetricCategory.COMPLEXITY),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Max Stack"
    ),

    MAX_LOCALS(
        id = "maxLocals",
        displayName = "Max Locals",
        description = "Local variable slots: this + parameters + local variables. " +
            "Measures state complexity of a method.",
        categories = setOf(MetricCategory.COMPLEXITY),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Max Locals"
    ),

    SWITCH_CASE_COUNT(
        id = "switchCaseCount",
        displayName = "Switch Cases",
        description = "Cases of tableswitch/lookupswitch instructions (default branch excluded). " +
            "A high CC with many switch cases is a flat dispatch, not tangled logic",
        categories = setOf(MetricCategory.COMPLEXITY),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Switch Cases"
    ),

    DISTINCT_CALLED_CLASSES(
        id = "distinctCalledClasses",
        displayName = "Called Classes",
        description = "Distinct classes of the JAR called by this method, excluding its own class",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Distinct Called Classes"
    ),

    ATFD_METHOD(
        id = "methodAtfd",
        displayName = "ATFD",
        description = "Access To Foreign Data: fields of unrelated classes of the JAR this method reads or " +
            "writes, directly or through getters and setters. Constants (static final) are not counted",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "ATFD"
    ),

    ATFD_RESOLVED_METHOD(
        id = "methodAtfdResolved",
        displayName = "ATFD Resolved",
        description = "$ATFD_RESOLVED. Equals ATFD when the method uses no such accessors",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "ATFD Resolved"
    ),

    IS_LAMBDA(
        id = "isLambda",
        displayName = "Lambda",
        description = "True if the method is the compiled body of a lambda, not a declared method",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Is Lambda"
    ),

    IS_STATIC(
        id = "isStatic",
        displayName = "Static",
        description = "True for static methods (ACC_STATIC); the descriptor does not show it",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Is Static"
    ),

    HAS_BODY(
        id = "hasBody",
        displayName = "Has Body",
        description = "False for abstract and native methods, which have no code (Instructions = 0). " +
            "Methods without a body are not behavioural (Accessor Ratio, Delegation Ratio)",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Has Body"
    ),

    IS_GENERATED(
        id = "isGenerated",
        displayName = "Generated",
        description = "True for compiler-generated methods: data class componentN/copy/equals/hashCode/toString, " +
            "record equals/hashCode/toString, enum values/valueOf. Other synthetic methods are not listed. " +
            "Generated methods are not behavioural (Accessor Ratio, Delegation Ratio)",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Is Generated"
    ),

    ENCLOSING_METHOD(
        id = "enclosingMethod",
        displayName = "Enclosing Method",
        description = "For a lambda body: name and descriptor of the method of the same class that creates it " +
            "(another lambda for nested lambdas). For the methods of a Kotlin lambda compiled to a class " +
            "(e.g. a suspend lambda): the method that creates the class. Sum a method's CC with its lambdas' " +
            "through this column. Empty otherwise",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Enclosing Method"
    ),

    FIRST_LINE(
        id = "firstLine",
        displayName = "First Line",
        description = "Smallest source line number of the method (LineNumberTable). Empty without debug info, " +
            "for methods without a body and for code the Kotlin compiler generates without line numbers " +
            "(data class members, static initializers of objects, lambda class constructors)",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "First Line"
    ),

    DECLARING_CLASS(
        id = "declaringClass",
        displayName = "Declaring Class",
        description = "Class the method was compiled into: the class itself, or the anonymous class (always merged) " +
            "or nested class (with --merge-nested) it comes from. Tells apart methods of one class with the same " +
            "name and descriptor",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Declaring Class"
    ),

    METHOD_KIND(
        id = "methodKind",
        displayName = "Kind",
        description = "What the method does, from its bytecode shape: CONSTRUCTOR, GETTER, SETTER, " +
            "FACTORY (creates an instance of another type), DELEGATE (only forwards to another class " +
            "of the JAR) or OTHER",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Kind"
    ),

    FAN_IN(
        id = "fanIn",
        displayName = "Fan-In",
        description = "Number of methods calling this method",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Fan-In"
    ),

    FAN_OUT(
        id = "fanOut",
        displayName = "Fan-Out",
        description = "Number of methods called by this method",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Fan-Out"
    ),

    COUPLING_FACTOR(
        id = "couplingFactor",
        displayName = "Coupling",
        description = "Method coupling factor: Fan-Out / (Fan-In + Fan-Out), 0.0 to 1.0. " +
            "N/A for methods without calls",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Coupling"
    ),

    METHOD_VISIBILITY(
        id = "methodVisibility",
        displayName = "Visibility",
        description = "Method visibility (public, protected, package-private, private)",
        categories = setOf(MetricCategory.VISIBILITY),
        levels = setOf(MetricLevel.METHOD),
        csvHeader = "Visibility"
    ),

    // ===== CLASS-LEVEL METRICS =====

    METHOD_COUNT(
        id = "methodCount",
        displayName = "Methods",
        description = "Total number of methods in class",
        categories = setOf(MetricCategory.SIZE),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Method Count"
    ),

    PUBLIC_METHOD_COUNT(
        id = "publicMethodCount",
        displayName = "Public",
        description = "Number of public methods",
        categories = setOf(MetricCategory.SIZE, MetricCategory.VISIBILITY),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Public Methods"
    ),

    NON_PRIVATE_METHOD_COUNT(
        id = "nonPrivateMethodCount",
        displayName = "Non-Private",
        description = "Non-Private Methods: Methods accessible outside this class " +
            "(public + protected + package-private, excludes private methods)",
        categories = setOf(MetricCategory.SIZE, MetricCategory.VISIBILITY),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Non-Private Methods"
    ),

    TOTAL_INSTRUCTION_COUNT_CLASS(
        id = "totalInstructionCountClass",
        displayName = "Instructions",
        description = "Total bytecode instructions (direct measure of implementation size)",
        categories = setOf(MetricCategory.SIZE),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Instructions"
    ),

    MAX_STACK_CLASS(
        id = "maxMethodStack",
        displayName = "Max Stack",
        description = "Peak JVM operand stack depth across all methods (expression complexity hotspot)",
        categories = setOf(MetricCategory.COMPLEXITY),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Max Stack"
    ),

    MAX_LOCALS_CLASS(
        id = "maxMethodLocals",
        displayName = "Max Locals",
        description = "Maximum local variable slots in any method (this + parameters + locals)",
        categories = setOf(MetricCategory.COMPLEXITY),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Max Locals"
    ),

    AVG_METHOD_PARAMETER_COUNT(
        id = "avgMethodParameterCount",
        displayName = "Avg Params",
        description = "Average parameter count per method",
        categories = setOf(MetricCategory.SIZE),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Avg Params"
    ),

    MAX_METHOD_PARAMETER_COUNT(
        id = "maxMethodParameterCount",
        displayName = "Max Params",
        description = "Maximum parameter count (>5 = potential code smell)",
        categories = setOf(MetricCategory.SIZE),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Max Params",
        thresholds = MetricThresholds(high = 5.0, medium = 3.0)
    ),

    WEIGHTED_METHODS_PER_CLASS(
        id = "weightedMethodsPerClass",
        displayName = "WMC",
        description = "WMC: Weighted Methods per Class (sum of cyclomatic complexity). " +
            ">50 = high complexity",
        categories = setOf(MetricCategory.COMPLEXITY),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "WMC",
        thresholds = MetricThresholds(high = 50.0, medium = 20.0)
    ),

    AVG_METHOD_COMPLEXITY(
        id = "avgMethodComplexity",
        displayName = "Avg CC",
        description = "Avg CC: Average cyclomatic complexity per method. " +
            ">10 = high complexity",
        categories = setOf(MetricCategory.COMPLEXITY),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Avg Method CC",
        thresholds = MetricThresholds(high = 10.0, medium = 5.0)
    ),

    MAX_METHOD_COMPLEXITY(
        id = "maxMethodComplexity",
        displayName = "Max CC",
        description = "Max CC: Maximum cyclomatic complexity in class. " +
            ">10 = high complexity",
        categories = setOf(MetricCategory.COMPLEXITY),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Max Method CC",
        thresholds = MetricThresholds(high = 10.0, medium = 5.0)
    ),

    INTERNAL_COUPLING(
        id = "internalCoupling",
        displayName = "Int. Coupling",
        description = "Int. Coupling: Number of method-to-method calls within this class " +
            "(internal method dependencies)",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Internal Coupling"
    ),

    AFFERENT_COUPLING_CLASS(
        id = "afferentCouplingClass",
        displayName = "Ca",
        description = "Afferent Coupling: Number of classes that depend on this class " +
            "(incoming dependencies)",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Afferent Coupling"
    ),

    EFFERENT_COUPLING_CLASS(
        id = "efferentCouplingClass",
        displayName = "Ce",
        description = "Efferent Coupling: Number of classes this class depends on " +
            "(outgoing dependencies)",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Efferent Coupling"
    ),

    TOTAL_COUPLING_CLASS(
        id = "totalCouplingClass",
        displayName = "Coupling",
        description = "Total Coupling: Ca + Ce (total number of dependencies)",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Coupling"
    ),

    INSTABILITY_CLASS(
        id = "instabilityClass",
        displayName = "Instability",
        description = "Instability: Ce / (Ca + Ce). Range 0-1. " +
            "0 = stable (max incoming), 1 = unstable (max outgoing)",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Instability"
    ),

    COUPLING_BETWEEN_OBJECTS(
        id = "couplingBetweenObjects",
        displayName = "CBO",
        description = "Coupling Between Objects: distinct classes that use this class or are used by it " +
            "(union of Ca and Ce). The outgoing-only count is Ce (1-4 good, 5-9 acceptable, >9 high)",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "CBO",
        thresholds = MetricThresholds(high = 9.0, medium = 4.0)
    ),

    RESPONSE_FOR_CLASS(
        id = "responseForClass",
        displayName = "RFC",
        description = "Response For Class (<20 simple, 20-100 moderate, >100 complex)",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "RFC",
        thresholds = MetricThresholds(high = 100.0, medium = 20.0)
    ),

    LCOM4(
        id = "lcom4",
        displayName = "LCOM4",
        description = "LCOM4: Lack of Cohesion (connected components). " +
            "1 = cohesive, >1 = should split class",
        categories = setOf(MetricCategory.COHESION),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "LCOM4",
        thresholds = MetricThresholds(high = 3.0, medium = 1.0)
    ),

    TIGHT_CLASS_COHESION(
        id = "tightClassCohesion",
        displayName = "TCC",
        description = "Tight Class Cohesion (0.0-1.0, higher = more cohesive). " +
            "Share of method pairs using a common instance field. " +
            "N/A without instance fields or with fewer than 2 methods",
        categories = setOf(MetricCategory.COHESION),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "TCC",
        thresholds = MetricThresholds(high = 0.2, medium = 0.5, invertedScale = true)
    ),

    DEPTH_OF_INHERITANCE(
        id = "depthOfInheritance",
        displayName = "DIT",
        description = "Depth of Inheritance Tree: Maximum length from this class to root of hierarchy. " +
            "Sweet spot: 2-5. Too deep (>5) = fragile, too shallow (0-1) = potential duplication",
        categories = setOf(MetricCategory.INHERITANCE),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "DIT"
    ),

    NUMBER_OF_CHILDREN(
        id = "numberOfChildren",
        displayName = "NOC",
        description = "Number of Children: Count of direct subclasses. " +
            "High value indicates widely reused class - changes affect many subclasses",
        categories = setOf(MetricCategory.INHERITANCE),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "NOC"
    ),

    CONSTRUCTOR_COUNT(
        id = "constructorCount",
        displayName = "Constructors",
        description = "Number of constructors (no synthetic or default-argument constructors)",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Constructors"
    ),

    GETTER_COUNT(
        id = "getterCount",
        displayName = "Getters",
        description = "Number of getters: methods that only return one field of the class. " +
            "Kotlin data class componentN and copy are not counted",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Getters"
    ),

    SETTER_COUNT(
        id = "setterCount",
        displayName = "Setters",
        description = "Number of setters: methods that only store their parameter in one field of the class",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Setters"
    ),

    FACTORY_COUNT(
        id = "factoryCount",
        displayName = "Factories",
        description = "Number of factory methods: methods that only create and return an instance of another type",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Factories"
    ),

    DELEGATE_COUNT(
        id = "delegateCount",
        displayName = "Delegates",
        description = "Number of delegating methods: methods that only forward to one instance method " +
            "of another class of the JAR",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Delegates"
    ),

    ACCESSOR_RATIO(
        id = "accessorRatio",
        displayName = "Accessor Ratio",
        description = "Share of behavioural methods that are plain getters or setters (0.0-1.0). " +
            "Close to 1 = data holder. $BEHAVIOURAL_METHODS. N/A without behavioural methods",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Accessor Ratio"
    ),

    DELEGATION_RATIO(
        id = "delegationRatio",
        displayName = "Delegation Ratio",
        description = "Share of behavioural methods that only forward to another class of the JAR (0.0-1.0). " +
            "Close to 1 = facade or wrapper. $BEHAVIOURAL_METHODS. N/A without behavioural methods",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Delegation Ratio"
    ),

    ATFD_CLASS(
        id = "atfd",
        displayName = "ATFD",
        description = "Access To Foreign Data (Lanza & Marinescu): distinct fields of unrelated classes of the JAR " +
            "that the class reads or writes, directly or through getters and setters. Unrelated: not the class, " +
            "its nested classes or their supertypes. Constants (static final) are not counted",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "ATFD"
    ),

    ATFD_CLASSES(
        id = "atfdClasses",
        displayName = "ATFD Classes",
        description = "Distinct classes whose fields make up ATFD",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "ATFD Classes"
    ),

    CLASS_CYCLE_COUNT(
        id = "classCycleCount",
        displayName = "Cycles",
        description = "Cycles: Number of dependency cycles this class participates in. " +
            "Hover over the number to see which cycles. Zero is ideal.",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Cycles"
    ),

    FRAMEWORK_INSTANTIATED(
        id = "frameworkInstantiated",
        displayName = "Framework Instantiated",
        description = "How the class is created by a framework rather than by code in the JAR: " +
            "services (listed in META-INF/services), spi-factory (returned by a method of a services class), " +
            "bean (returned by a @Bean or @Produces method), annotation:<Name> (carries a DI, JAX-RS, JPA or " +
            "serialisation annotation). Empty = created by code or not detectable. Classes with Ca = 0 and " +
            "this flag are used by the framework, not unused",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Framework Instantiated"
    ),

    CLASS_KIND(
        id = "kind",
        displayName = "Kind",
        description = "Kind: Interface, Annotation, Enum, Record, FileFacade (Kotlin top-level functions and " +
            "properties, *Kt), Companion, Object (Kotlin singleton), DataClass (Kotlin data class), Synthetic " +
            "(compiler-generated class), Abstract, Class. Kotlin kinds are read from kotlin.Metadata",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Kind"
    ),

    GENERATED_METHOD_COUNT(
        id = "generatedMethodCount",
        displayName = "Generated Methods",
        description = "Compiler-generated methods: $GENERATED_METHODS. Lambda bodies are code of the class and " +
            "not counted. Synthetic methods are not in Method Count or methods.csv. Generated methods are not " +
            "behavioural (Accessor Ratio, Delegation Ratio)",
        categories = setOf(MetricCategory.SIZE),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "Generated Methods"
    ),

    ATFD_RESOLVED_CLASS(
        id = "atfdResolved",
        displayName = "ATFD Resolved",
        description = "$ATFD_RESOLVED. Equals ATFD when the class uses no such accessors",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "ATFD Resolved"
    ),

    ATFD_CLASSES_RESOLVED(
        id = "atfdClassesResolved",
        displayName = "ATFD Classes Resolved",
        description = "Distinct classes whose fields make up ATFD Resolved",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.CLASS),
        csvHeader = "ATFD Classes Resolved"
    ),

    // ===== PACKAGE-LEVEL METRICS =====

    DATA_CLASS_SHARE(
        id = "dataClassShare",
        displayName = "Data Class Share",
        description = "Share of the package's classes that hold data (0.0-1.0): Kotlin data classes, records and " +
            "classes with Accessor Ratio >= 0.5, each class once. Interfaces count in the denominator. A stable, " +
            "concrete package with a high share is a data package (DTOs, domain model), for which a large " +
            "Distance towards the Zone of Pain is expected. N/A for an empty package",
        categories = setOf(MetricCategory.DESIGN_QUALITY),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Data Class Share"
    ),

    CLASS_COUNT(
        id = "classCount",
        displayName = "Classes",
        description = "Total number of classes in package",
        categories = setOf(MetricCategory.SIZE),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Classes"
    ),

    PUBLIC_CLASS_COUNT(
        id = "publicClassCount",
        displayName = "Public",
        description = "Number of public classes",
        categories = setOf(MetricCategory.SIZE, MetricCategory.VISIBILITY),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Public Classes"
    ),

    NON_PRIVATE_CLASS_COUNT(
        id = "nonPrivateClassCount",
        displayName = "Non-Private",
        description = "Non-Private Classes: Classes accessible outside their declaring class " +
            "(public + protected + package-private, excludes private nested classes)",
        categories = setOf(MetricCategory.SIZE, MetricCategory.VISIBILITY),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Non-Private Classes"
    ),

    TOTAL_INSTRUCTION_COUNT_PKG(
        id = "totalInstructionCountPkg",
        displayName = "Total Inst",
        description = "Total Instructions: Sum of bytecode instructions across all classes " +
            "in package",
        categories = setOf(MetricCategory.SIZE),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Total Instructions"
    ),

    AVG_INSTRUCTION_COUNT_PKG(
        id = "avgInstructionCountPkg",
        displayName = "Avg Inst",
        description = "Avg Instructions: Average bytecode instruction count per class " +
            "in package",
        categories = setOf(MetricCategory.SIZE),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Avg Instructions"
    ),

    MAX_INSTRUCTION_COUNT_PKG(
        id = "maxInstructionCountPkg",
        displayName = "Max Inst",
        description = "Max Instructions: Maximum bytecode instruction count in any class " +
            "in package",
        categories = setOf(MetricCategory.SIZE),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Max Instructions"
    ),

    AVG_CLASS_WMC(
        id = "avgClassWmc",
        displayName = "Avg WMC",
        description = "Avg WMC: Average Weighted Methods per Class (sum of cyclomatic complexity) " +
            "across package. >50 indicates high complexity",
        categories = setOf(MetricCategory.COMPLEXITY),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Avg WMC",
        thresholds = MetricThresholds(high = 50.0, medium = 20.0)
    ),

    MAX_CLASS_WMC(
        id = "maxClassWmc",
        displayName = "Max WMC",
        description = "Max WMC: Maximum Weighted Methods per Class in package. " +
            ">50 indicates high complexity",
        categories = setOf(MetricCategory.COMPLEXITY),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Max WMC",
        thresholds = MetricThresholds(high = 50.0, medium = 20.0)
    ),

    AVG_LCOM4(
        id = "avgLcom4",
        displayName = "Avg LCOM4",
        description = "Avg LCOM4: Average Lack of Cohesion (connected components). " +
            "1=cohesive, >1=should split class",
        categories = setOf(MetricCategory.COHESION),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Avg LCOM4",
        thresholds = MetricThresholds(high = 3.0, medium = 1.0)
    ),

    MAX_METHOD_CC_PKG(
        id = "maxMethodCcPkg",
        displayName = "Max Method CC",
        description = "Max Method CC: Highest cyclomatic complexity of any method in package. " +
            ">10 indicates high complexity",
        categories = setOf(MetricCategory.COMPLEXITY),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Max Method CC",
        thresholds = MetricThresholds(high = 10.0, medium = 5.0)
    ),

    INTERNAL_DEPENDENCIES(
        id = "internalDependencies",
        displayName = "Int. Coupling",
        description = "Int. Coupling: Number of dependency relationships between classes " +
            "within this package (intra-package dependencies)",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Internal"
    ),

    RELATIONAL_COHESION(
        id = "relationalCohesion",
        displayName = "Cohesion",
        description = "Cohesion: H = (R + 1) / N where R = Int. Coupling, N = Classes. " +
            "Recommended: 1.5-4.0. Low (<1.5) = weak cohesion, High (>4.0) = over-coupling",
        categories = setOf(MetricCategory.COHESION),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Cohesion"
    ),

    AFFERENT_COUPLING_PKG(
        id = "afferentCouplingPkg",
        displayName = "Ca",
        description = "Ca: Afferent coupling - number of inter-package class dependencies " +
            "coming into this package (sum of incoming edge labels in graph)",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Ca"
    ),

    EFFERENT_COUPLING_PKG(
        id = "efferentCouplingPkg",
        displayName = "Ce",
        description = "Ce: Efferent coupling - number of inter-package class dependencies " +
            "going out of this package (sum of outgoing edge labels in graph)",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Ce"
    ),

    TOTAL_COUPLING_PKG(
        id = "totalCouplingPkg",
        displayName = "Coupling",
        description = "Coupling: Total inter-package coupling (Ca + Ce)",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Coupling"
    ),

    INSTABILITY_PKG(
        id = "instabilityPkg",
        displayName = "Instability",
        description = "Instability: I = Ce / (Ca + Ce). " +
            "Range: 0.0 (stable, max incoming) to 1.0 (unstable, max outgoing)",
        categories = setOf(MetricCategory.COUPLING),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Instability"
    ),

    ABSTRACTNESS(
        id = "abstractness",
        displayName = "Abstractness",
        description = "Abstractness: A = (Abstract Classes + Interfaces) / Total Classes. " +
            "Range: 0.0 (fully concrete) to 1.0 (fully abstract)",
        categories = setOf(MetricCategory.DESIGN_QUALITY),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Abstractness"
    ),

    DISTANCE(
        id = "distance",
        displayName = "Distance",
        description = "Distance from Main Sequence: D = |Abstractness + Instability - 1|. " +
            "Measures balance between abstraction and stability. " +
            "Range: 0.0 (ideal balance) to 1.0 (problematic). " +
            "Low values are good for application/service layers. " +
            "High values indicate either 'Zone of Pain' (concrete + stable = rigid, hard to change) " +
            "or 'Zone of Uselessness' (abstract + unstable = no implementations). " +
            "Note: High D is acceptable for foundation packages like DTOs, models, and utilities " +
            "which are intentionally concrete and stable.",
        categories = setOf(MetricCategory.DESIGN_QUALITY),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Distance"
    ),

    PKG_CYCLE_COUNT(
        id = "pkgCycleCount",
        displayName = "Cycles",
        description = "Cycles: Number of dependency cycles this package participates in. " +
            "Hover over the number to see which cycles. Zero is ideal.",
        categories = setOf(MetricCategory.STRUCTURAL),
        levels = setOf(MetricLevel.PACKAGE),
        csvHeader = "Cycles"
    );

    companion object {
        /**
         * Find metric by ID.
         */
        fun findById(id: String): MetricMetadata? = values().find { it.id == id }

        /**
         * Get all metrics for a specific level.
         */
        fun forLevel(level: MetricLevel): List<MetricMetadata> =
            values().filter { level in it.levels }

        /**
         * Get all metrics in a category.
         */
        fun forCategory(category: MetricCategory): List<MetricMetadata> =
            values().filter { category in it.categories }
    }
}
