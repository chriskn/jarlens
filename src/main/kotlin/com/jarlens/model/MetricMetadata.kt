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
    ROLE, // method kind counts, accessor and delegation ratio, data class share
    DESIGN, // abstractness, distance
    STRUCTURE, // cycles, tangle, DSM layers and clusters
    VISIBILITY,
    HEALTH // health scores, filled in 18-05
}

/**
 * Levels at which metrics can be measured.
 */
enum class MetricLevel {
    METHOD,
    CLASS,
    PACKAGE,
    JAR
}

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
 * Single source of truth for metric names, descriptions, categories, and thresholds. Every metric has exactly one
 * level and one category. Properties, classifications and relations are not metrics; see [ValueDescriptor].
 */
@Suppress("LongParameterList")
enum class MetricMetadata(
    val id: String,
    val displayName: String,
    val description: String,
    val category: MetricCategory,
    val level: MetricLevel,
    val csvHeader: String
) {
    // ===== METRICS =====

    INSTRUCTION_COUNT(
        id = "instructionCount",
        displayName = "Instructions",
        description = "Bytecode instruction count (direct measure of implementation size)",
        category = MetricCategory.SIZE,
        level = MetricLevel.METHOD,
        csvHeader = "Instructions"
    ),
    PARAMETER_COUNT(
        id = "parameterCount",
        displayName = "Params",
        description = "Parameter count (>5 = potential code smell)",
        category = MetricCategory.SIZE,
        level = MetricLevel.METHOD,
        csvHeader = "Parameters"
    ),
    CYCLOMATIC_COMPLEXITY(
        id = "cyclomaticComplexity",
        displayName = "CC",
        description = "Cyclomatic complexity: decision points in control flow (McCabe). >10 = high complexity",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.METHOD,
        csvHeader = "Cyclomatic Complexity"
    ),
    LOOP_COUNT(
        id = "loopCount",
        displayName = "Loops",
        description = "Number of loops in the method (backward jumps grouped by loop header)",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.METHOD,
        csvHeader = "Loops"
    ),
    MAX_LOOP_NESTING_DEPTH(
        id = "maxLoopNestingDepth",
        displayName = "Max Loop Nesting",
        description = "Deepest loop nesting in the method (0 = no loops, 2 = loop inside a loop)",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.METHOD,
        csvHeader = "Max Loop Nesting"
    ),
    MAX_STACK(
        id = "maxStack",
        displayName = "Max Stack",
        description = "JVM operand stack depth: peak expression complexity. " +
            "Deeply chained calls or complex arithmetic push this up.",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.METHOD,
        csvHeader = "Max Stack"
    ),
    MAX_LOCALS(
        id = "maxLocals",
        displayName = "Max Locals",
        description = "Local variable slots: this + parameters + local variables. " +
            "Measures state complexity of a method.",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.METHOD,
        csvHeader = "Max Locals"
    ),
    SWITCH_CASE_COUNT(
        id = "switchCaseCount",
        displayName = "Switch Cases",
        description = "Cases of tableswitch/lookupswitch instructions (default branch excluded). " +
            "A high CC with many switch cases is a flat dispatch, not tangled logic",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.METHOD,
        csvHeader = "Switch Cases"
    ),
    DISTINCT_CALLED_CLASSES(
        id = "distinctCalledClasses",
        displayName = "Called Classes",
        description = "Distinct classes of the JAR called by this method, excluding its own class",
        category = MetricCategory.COUPLING,
        level = MetricLevel.METHOD,
        csvHeader = "Distinct Called Classes"
    ),
    ATFD_METHOD(
        id = "methodAtfd",
        displayName = "ATFD",
        description = "Access To Foreign Data: fields of unrelated classes of the JAR this method reads or " +
            "writes, directly or through getters and setters. Constants (static final) are not counted",
        category = MetricCategory.COUPLING,
        level = MetricLevel.METHOD,
        csvHeader = "ATFD"
    ),
    ATFD_RESOLVED_METHOD(
        id = "methodAtfdResolved",
        displayName = "ATFD Resolved",
        description = "$ATFD_RESOLVED. Equals ATFD when the method uses no such accessors",
        category = MetricCategory.COUPLING,
        level = MetricLevel.METHOD,
        csvHeader = "ATFD Resolved"
    ),
    FAN_IN(
        id = "fanIn",
        displayName = "Fan-In",
        description = "Number of methods calling this method",
        category = MetricCategory.COUPLING,
        level = MetricLevel.METHOD,
        csvHeader = "Fan-In"
    ),
    FAN_OUT(
        id = "fanOut",
        displayName = "Fan-Out",
        description = "Number of methods called by this method",
        category = MetricCategory.COUPLING,
        level = MetricLevel.METHOD,
        csvHeader = "Fan-Out"
    ),
    COUPLING_FACTOR(
        id = "couplingFactor",
        displayName = "Coupling",
        description = "Method coupling factor: Fan-Out / (Fan-In + Fan-Out), 0.0 to 1.0. " +
            "N/A for methods without calls",
        category = MetricCategory.COUPLING,
        level = MetricLevel.METHOD,
        csvHeader = "Coupling"
    ),
    METHOD_COUNT(
        id = "methodCount",
        displayName = "Methods",
        description = "Total number of methods in class",
        category = MetricCategory.SIZE,
        level = MetricLevel.CLASS,
        csvHeader = "Method Count"
    ),
    PUBLIC_METHOD_COUNT(
        id = "publicMethodCount",
        displayName = "Public",
        description = "Number of public methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.CLASS,
        csvHeader = "Public Methods"
    ),
    NON_PRIVATE_METHOD_COUNT(
        id = "nonPrivateMethodCount",
        displayName = "Non-Private",
        description = "Non-Private Methods: Methods accessible outside this class " +
            "(public + protected + package-private, excludes private methods)",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.CLASS,
        csvHeader = "Non-Private Methods"
    ),
    TOTAL_INSTRUCTION_COUNT_CLASS(
        id = "totalInstructionCountClass",
        displayName = "Instructions",
        description = "Total bytecode instructions (direct measure of implementation size)",
        category = MetricCategory.SIZE,
        level = MetricLevel.CLASS,
        csvHeader = "Instructions"
    ),
    MAX_STACK_CLASS(
        id = "maxMethodStack",
        displayName = "Max Stack",
        description = "Peak JVM operand stack depth across all methods (expression complexity hotspot)",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.CLASS,
        csvHeader = "Max Stack"
    ),
    MAX_LOCALS_CLASS(
        id = "maxMethodLocals",
        displayName = "Max Locals",
        description = "Maximum local variable slots in any method (this + parameters + locals)",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.CLASS,
        csvHeader = "Max Locals"
    ),
    AVG_METHOD_PARAMETER_COUNT(
        id = "avgMethodParameterCount",
        displayName = "Avg Params",
        description = "Average parameter count per method",
        category = MetricCategory.SIZE,
        level = MetricLevel.CLASS,
        csvHeader = "Avg Params"
    ),
    MAX_METHOD_PARAMETER_COUNT(
        id = "maxMethodParameterCount",
        displayName = "Max Params",
        description = "Maximum parameter count (>5 = potential code smell)",
        category = MetricCategory.SIZE,
        level = MetricLevel.CLASS,
        csvHeader = "Max Params"
    ),
    WEIGHTED_METHODS_PER_CLASS(
        id = "weightedMethodsPerClass",
        displayName = "WMC",
        description = "WMC: Weighted Methods per Class (sum of cyclomatic complexity). " +
            ">50 = high complexity",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.CLASS,
        csvHeader = "WMC"
    ),
    AVG_METHOD_COMPLEXITY(
        id = "avgMethodComplexity",
        displayName = "Avg CC",
        description = "Avg CC: Average cyclomatic complexity per method. " +
            ">10 = high complexity",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.CLASS,
        csvHeader = "Avg Method CC"
    ),
    MAX_METHOD_COMPLEXITY(
        id = "maxMethodComplexity",
        displayName = "Max CC",
        description = "Max CC: Maximum cyclomatic complexity in class. " +
            ">10 = high complexity",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.CLASS,
        csvHeader = "Max Method CC"
    ),
    INTERNAL_COUPLING(
        id = "internalCoupling",
        displayName = "Int. Coupling",
        description = "Int. Coupling: Number of method-to-method calls within this class " +
            "(internal method dependencies)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        csvHeader = "Internal Coupling"
    ),
    AFFERENT_COUPLING_CLASS(
        id = "afferentCouplingClass",
        displayName = "Ca",
        description = "Afferent Coupling: Number of classes that depend on this class " +
            "(incoming dependencies)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        csvHeader = "Afferent Coupling"
    ),
    EFFERENT_COUPLING_CLASS(
        id = "efferentCouplingClass",
        displayName = "Ce",
        description = "Efferent Coupling: Number of classes this class depends on " +
            "(outgoing dependencies)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        csvHeader = "Efferent Coupling"
    ),
    TOTAL_COUPLING_CLASS(
        id = "totalCouplingClass",
        displayName = "Coupling",
        description = "Total Coupling: Ca + Ce (total number of dependencies)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        csvHeader = "Coupling"
    ),
    INSTABILITY_CLASS(
        id = "instabilityClass",
        displayName = "Instability",
        description = "Instability: Ce / (Ca + Ce). Range 0-1. " +
            "0 = stable (max incoming), 1 = unstable (max outgoing)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        csvHeader = "Instability"
    ),
    COUPLING_BETWEEN_OBJECTS(
        id = "couplingBetweenObjects",
        displayName = "CBO",
        description = "Coupling Between Objects: distinct classes that use this class or are used by it " +
            "(union of Ca and Ce). The outgoing-only count is Ce (1-4 good, 5-9 acceptable, >9 high)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        csvHeader = "CBO"
    ),
    RESPONSE_FOR_CLASS(
        id = "responseForClass",
        displayName = "RFC",
        description = "Response For Class (<20 simple, 20-100 moderate, >100 complex)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        csvHeader = "RFC"
    ),

    // Quirk (kept, 18-RESEARCH.md section 5): LCOM4 is 1 when undefined, so it cannot tell "cohesive" from "no data".
    LCOM4(
        id = "lcom4",
        displayName = "LCOM4",
        description = "LCOM4: Lack of Cohesion (connected components). " +
            "1 = cohesive, >1 = should split class",
        category = MetricCategory.COHESION,
        level = MetricLevel.CLASS,
        csvHeader = "LCOM4"
    ),
    TIGHT_CLASS_COHESION(
        id = "tightClassCohesion",
        displayName = "TCC",
        description = "Tight Class Cohesion (0.0-1.0, higher = more cohesive). " +
            "Share of method pairs using a common instance field. " +
            "N/A without instance fields or with fewer than 2 methods",
        category = MetricCategory.COHESION,
        level = MetricLevel.CLASS,
        csvHeader = "TCC"
    ),
    DEPTH_OF_INHERITANCE(
        id = "depthOfInheritance",
        displayName = "DIT",
        description = "Depth of Inheritance Tree: Maximum length from this class to root of hierarchy. " +
            "Sweet spot: 2-5. Too deep (>5) = fragile, too shallow (0-1) = potential duplication",
        category = MetricCategory.INHERITANCE,
        level = MetricLevel.CLASS,
        csvHeader = "DIT"
    ),
    NUMBER_OF_CHILDREN(
        id = "numberOfChildren",
        displayName = "NOC",
        description = "Number of Children: Count of direct subclasses. " +
            "High value indicates widely reused class - changes affect many subclasses",
        category = MetricCategory.INHERITANCE,
        level = MetricLevel.CLASS,
        csvHeader = "NOC"
    ),
    CONSTRUCTOR_COUNT(
        id = "constructorCount",
        displayName = "Constructors",
        description = "Number of constructors (no synthetic or default-argument constructors)",
        category = MetricCategory.ROLE,
        level = MetricLevel.CLASS,
        csvHeader = "Constructors"
    ),
    GETTER_COUNT(
        id = "getterCount",
        displayName = "Getters",
        description = "Number of getters: methods that only return one field of the class. " +
            "Kotlin data class componentN and copy are not counted",
        category = MetricCategory.ROLE,
        level = MetricLevel.CLASS,
        csvHeader = "Getters"
    ),
    SETTER_COUNT(
        id = "setterCount",
        displayName = "Setters",
        description = "Number of setters: methods that only store their parameter in one field of the class",
        category = MetricCategory.ROLE,
        level = MetricLevel.CLASS,
        csvHeader = "Setters"
    ),
    FACTORY_COUNT(
        id = "factoryCount",
        displayName = "Factories",
        description = "Number of factory methods: methods that only create and return an instance of another type",
        category = MetricCategory.ROLE,
        level = MetricLevel.CLASS,
        csvHeader = "Factories"
    ),
    DELEGATE_COUNT(
        id = "delegateCount",
        displayName = "Delegates",
        description = "Number of delegating methods: methods that only forward to one instance method " +
            "of another class of the JAR",
        category = MetricCategory.ROLE,
        level = MetricLevel.CLASS,
        csvHeader = "Delegates"
    ),
    ACCESSOR_RATIO(
        id = "accessorRatio",
        displayName = "Accessor Ratio",
        description = "Share of behavioural methods that are plain getters or setters (0.0-1.0). " +
            "Close to 1 = data holder. $BEHAVIOURAL_METHODS. N/A without behavioural methods",
        category = MetricCategory.ROLE,
        level = MetricLevel.CLASS,
        csvHeader = "Accessor Ratio"
    ),
    DELEGATION_RATIO(
        id = "delegationRatio",
        displayName = "Delegation Ratio",
        description = "Share of behavioural methods that only forward to another class of the JAR (0.0-1.0). " +
            "Close to 1 = facade or wrapper. $BEHAVIOURAL_METHODS. N/A without behavioural methods",
        category = MetricCategory.ROLE,
        level = MetricLevel.CLASS,
        csvHeader = "Delegation Ratio"
    ),
    ATFD_CLASS(
        id = "atfd",
        displayName = "ATFD",
        description = "Access To Foreign Data (Lanza & Marinescu): distinct fields of unrelated classes of the JAR " +
            "that the class reads or writes, directly or through getters and setters. Unrelated: not the class, " +
            "its nested classes or their supertypes. Constants (static final) are not counted",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        csvHeader = "ATFD"
    ),
    ATFD_CLASSES(
        id = "atfdClasses",
        displayName = "ATFD Classes",
        description = "Distinct classes whose fields make up ATFD",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        csvHeader = "ATFD Classes"
    ),
    CLASS_CYCLE_COUNT(
        id = "classCycleCount",
        displayName = "Cycles",
        description = "Cycles: Number of dependency cycles this class participates in. " +
            "Hover over the number to see which cycles. Zero is ideal.",
        category = MetricCategory.STRUCTURE,
        level = MetricLevel.CLASS,
        csvHeader = "Cycles"
    ),
    GENERATED_METHOD_COUNT(
        id = "generatedMethodCount",
        displayName = "Generated Methods",
        description = "Compiler-generated methods: $GENERATED_METHODS. Lambda bodies are code of the class and " +
            "not counted. Synthetic methods are not in Method Count or methods.csv. Generated methods are not " +
            "behavioural (Accessor Ratio, Delegation Ratio)",
        category = MetricCategory.SIZE,
        level = MetricLevel.CLASS,
        csvHeader = "Generated Methods"
    ),
    ATFD_RESOLVED_CLASS(
        id = "atfdResolved",
        displayName = "ATFD Resolved",
        description = "$ATFD_RESOLVED. Equals ATFD when the class uses no such accessors",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        csvHeader = "ATFD Resolved"
    ),
    ATFD_CLASSES_RESOLVED(
        id = "atfdClassesResolved",
        displayName = "ATFD Classes Resolved",
        description = "Distinct classes whose fields make up ATFD Resolved",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        csvHeader = "ATFD Classes Resolved"
    ),
    DATA_CLASS_SHARE(
        id = "dataClassShare",
        displayName = "Data Class Share",
        description = "Share of the package's classes that hold data (0.0-1.0): Kotlin data classes, records and " +
            "classes with Accessor Ratio >= 0.5, each class once. Interfaces count in the denominator. A stable, " +
            "concrete package with a high share is a data package (DTOs, domain model), for which a large " +
            "Distance towards the Zone of Pain is expected. N/A for an empty package",
        category = MetricCategory.ROLE,
        level = MetricLevel.PACKAGE,
        csvHeader = "Data Class Share"
    ),
    CLASS_COUNT(
        id = "classCount",
        displayName = "Classes",
        description = "Total number of classes in package",
        category = MetricCategory.SIZE,
        level = MetricLevel.PACKAGE,
        csvHeader = "Classes"
    ),
    PUBLIC_CLASS_COUNT(
        id = "publicClassCount",
        displayName = "Public",
        description = "Number of public classes",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.PACKAGE,
        csvHeader = "Public Classes"
    ),
    NON_PRIVATE_CLASS_COUNT(
        id = "nonPrivateClassCount",
        displayName = "Non-Private",
        description = "Non-Private Classes: Classes accessible outside their declaring class " +
            "(public + protected + package-private, excludes private nested classes)",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.PACKAGE,
        csvHeader = "Non-Private Classes"
    ),
    TOTAL_INSTRUCTION_COUNT_PKG(
        id = "totalInstructionCountPkg",
        displayName = "Total Inst",
        description = "Total Instructions: Sum of bytecode instructions across all classes " +
            "in package",
        category = MetricCategory.SIZE,
        level = MetricLevel.PACKAGE,
        csvHeader = "Total Instructions"
    ),
    AVG_INSTRUCTION_COUNT_PKG(
        id = "avgInstructionCountPkg",
        displayName = "Avg Inst",
        description = "Avg Instructions: Average bytecode instruction count per class " +
            "in package",
        category = MetricCategory.SIZE,
        level = MetricLevel.PACKAGE,
        csvHeader = "Avg Instructions"
    ),
    MAX_INSTRUCTION_COUNT_PKG(
        id = "maxInstructionCountPkg",
        displayName = "Max Inst",
        description = "Max Instructions: Maximum bytecode instruction count in any class " +
            "in package",
        category = MetricCategory.SIZE,
        level = MetricLevel.PACKAGE,
        csvHeader = "Max Instructions"
    ),
    AVG_CLASS_WMC(
        id = "avgClassWmc",
        displayName = "Avg WMC",
        description = "Avg WMC: Average Weighted Methods per Class (sum of cyclomatic complexity) " +
            "across package. >50 indicates high complexity",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.PACKAGE,
        csvHeader = "Avg WMC"
    ),
    MAX_CLASS_WMC(
        id = "maxClassWmc",
        displayName = "Max WMC",
        description = "Max WMC: Maximum Weighted Methods per Class in package. " +
            ">50 indicates high complexity",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.PACKAGE,
        csvHeader = "Max WMC"
    ),
    AVG_LCOM4(
        id = "avgLcom4",
        displayName = "Avg LCOM4",
        description = "Avg LCOM4: Average Lack of Cohesion (connected components). " +
            "1=cohesive, >1=should split class",
        category = MetricCategory.COHESION,
        level = MetricLevel.PACKAGE,
        csvHeader = "Avg LCOM4"
    ),
    MAX_METHOD_CC_PKG(
        id = "maxMethodCcPkg",
        displayName = "Max Method CC",
        description = "Max Method CC: Highest cyclomatic complexity of any method in package. " +
            ">10 indicates high complexity",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.PACKAGE,
        csvHeader = "Max Method CC"
    ),
    INTERNAL_DEPENDENCIES(
        id = "internalDependencies",
        displayName = "Int. Coupling",
        description = "Int. Coupling: Number of dependency relationships between classes " +
            "within this package (intra-package dependencies)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.PACKAGE,
        csvHeader = "Internal"
    ),

    // Quirk (kept, 18-RESEARCH.md section 5): 0.0 for an empty package.
    RELATIONAL_COHESION(
        id = "relationalCohesion",
        displayName = "Cohesion",
        description = "Cohesion: H = (R + 1) / N where R = Int. Coupling, N = Classes. " +
            "Recommended: 1.5-4.0. Low (<1.5) = weak cohesion, High (>4.0) = over-coupling",
        category = MetricCategory.COHESION,
        level = MetricLevel.PACKAGE,
        csvHeader = "Cohesion"
    ),
    AFFERENT_COUPLING_PKG(
        id = "afferentCouplingPkg",
        displayName = "Ca",
        description = "Ca: Afferent coupling - number of inter-package class dependencies " +
            "coming into this package (sum of incoming edge labels in graph)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.PACKAGE,
        csvHeader = "Ca"
    ),
    EFFERENT_COUPLING_PKG(
        id = "efferentCouplingPkg",
        displayName = "Ce",
        description = "Ce: Efferent coupling - number of inter-package class dependencies " +
            "going out of this package (sum of outgoing edge labels in graph)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.PACKAGE,
        csvHeader = "Ce"
    ),
    TOTAL_COUPLING_PKG(
        id = "totalCouplingPkg",
        displayName = "Coupling",
        description = "Coupling: Total inter-package coupling (Ca + Ce)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.PACKAGE,
        csvHeader = "Coupling"
    ),
    INSTABILITY_PKG(
        id = "instabilityPkg",
        displayName = "Instability",
        description = "Instability: I = Ce / (Ca + Ce). " +
            "Range: 0.0 (stable, max incoming) to 1.0 (unstable, max outgoing)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.PACKAGE,
        csvHeader = "Instability"
    ),

    // Quirk (kept, 18-RESEARCH.md section 5): HTML shows 0.0 where the CSV shows NaN for an empty package.
    ABSTRACTNESS(
        id = "abstractness",
        displayName = "Abstractness",
        description = "Abstractness: A = (Abstract Classes + Interfaces) / Total Classes. " +
            "Range: 0.0 (fully concrete) to 1.0 (fully abstract)",
        category = MetricCategory.DESIGN,
        level = MetricLevel.PACKAGE,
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
        category = MetricCategory.DESIGN,
        level = MetricLevel.PACKAGE,
        csvHeader = "Distance"
    ),
    PKG_CYCLE_COUNT(
        id = "pkgCycleCount",
        displayName = "Cycles",
        description = "Cycles: Number of dependency cycles this package participates in. " +
            "Hover over the number to see which cycles. Zero is ideal.",
        category = MetricCategory.STRUCTURE,
        level = MetricLevel.PACKAGE,
        csvHeader = "Cycles"
    ),

    // ===== ADDED IN 18-04 STEP 2 (the exporters read them from step 4) =====

    PROTECTED_CLASS_COUNT(
        id = "protectedClassCount",
        displayName = "Protected Classes",
        description = "Number of protected classes",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.PACKAGE,
        csvHeader = "Protected Classes"
    ),

    PACKAGE_PRIVATE_CLASS_COUNT(
        id = "packagePrivateClassCount",
        displayName = "Package-Private Classes",
        description = "Number of package-private classes",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.PACKAGE,
        csvHeader = "Package-Private Classes"
    ),

    PRIVATE_CLASS_COUNT(
        id = "privateClassCount",
        displayName = "Private Classes",
        description = "Number of private classes",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.PACKAGE,
        csvHeader = "Private Classes"
    ),

    PROTECTED_METHOD_COUNT(
        id = "protectedMethodCount",
        displayName = "Protected Methods",
        description = "Number of protected methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.CLASS,
        csvHeader = "Protected Methods"
    ),

    PACKAGE_PRIVATE_METHOD_COUNT(
        id = "packagePrivateMethodCount",
        displayName = "Package-Private Methods",
        description = "Number of package-private methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.CLASS,
        csvHeader = "Package-Private Methods"
    ),

    PRIVATE_METHOD_COUNT(
        id = "privateMethodCount",
        displayName = "Private Methods",
        description = "Number of private methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.CLASS,
        csvHeader = "Private Methods"
    ),

    AVG_CBO_PKG(
        id = "avgCboPkg",
        displayName = "Avg CBO",
        description = "Average CBO (coupling between objects) of the classes of the package",
        category = MetricCategory.COUPLING,
        level = MetricLevel.PACKAGE,
        csvHeader = "Avg CBO"
    ),

    // Quirk (kept, 18-RESEARCH.md section 5): averages over an empty list are 0.0.
    // The legend texts below are today's Excel Summary comments word for word, including the ones that say "in package"
    // (Classes, Total Instructions, Avg/Max WMC, Max Method CC, Avg LCOM4). Max LCOM4, Avg CBO and Max CBO have no
    // comment today; the texts here are new. 18-04 step 4c decides with the PO how the Summary sheet uses them.
    JAR_PACKAGES(
        id = "jarPackages",
        displayName = "Packages",
        description = "Total number of packages analyzed",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        csvHeader = "Packages"
    ),

    JAR_CLASSES(
        id = "jarClasses",
        displayName = "Classes",
        description = "Total number of classes in package",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        csvHeader = "Classes"
    ),

    JAR_ABSTRACT_CLASSES(
        id = "jarAbstractClasses",
        displayName = "Abstract Classes",
        description = "Number of abstract classes",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        csvHeader = "Abstract Classes"
    ),

    JAR_INTERFACES(
        id = "jarInterfaces",
        displayName = "Interfaces",
        description = "Number of interfaces",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        csvHeader = "Interfaces"
    ),

    JAR_ENUMS(
        id = "jarEnums",
        displayName = "Enums",
        description = "Number of enum types",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        csvHeader = "Enums"
    ),

    JAR_METHODS(
        id = "jarMethods",
        displayName = "Methods",
        description = "Total number of methods across all classes",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        csvHeader = "Methods"
    ),

    JAR_PUBLIC_METHODS(
        id = "jarPublicMethods",
        displayName = "Public Methods",
        description = "Number of public methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.JAR,
        csvHeader = "Public Methods"
    ),

    JAR_PROTECTED_METHODS(
        id = "jarProtectedMethods",
        displayName = "Protected Methods",
        description = "Number of protected methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.JAR,
        csvHeader = "Protected Methods"
    ),

    JAR_PACKAGE_PRIVATE_METHODS(
        id = "jarPackagePrivateMethods",
        displayName = "Package-Private Methods",
        description = "Number of package-private methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.JAR,
        csvHeader = "Package-Private Methods"
    ),

    JAR_PRIVATE_METHODS(
        id = "jarPrivateMethods",
        displayName = "Private Methods",
        description = "Number of private methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.JAR,
        csvHeader = "Private Methods"
    ),

    JAR_TOTAL_INSTRUCTIONS(
        id = "jarTotalInstructions",
        displayName = "Total Instructions",
        description = "Total Instructions: Sum of bytecode instructions across all classes in package",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        csvHeader = "Total Instructions"
    ),

    JAR_AVG_INSTRUCTIONS_PER_CLASS(
        id = "jarAvgInstructionsPerClass",
        displayName = "Avg Instructions Per Class",
        description = "Average bytecode instructions per class",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        csvHeader = "Avg Instructions Per Class"
    ),

    JAR_MAX_INSTRUCTIONS_PER_CLASS(
        id = "jarMaxInstructionsPerClass",
        displayName = "Max Instructions Per Class",
        description = "Maximum bytecode instructions in any single class",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        csvHeader = "Max Instructions Per Class"
    ),

    JAR_CYCLES(
        id = "jarCycles",
        displayName = "Cycles",
        description = "Number of circular dependency cycles detected",
        category = MetricCategory.STRUCTURE,
        level = MetricLevel.JAR,
        csvHeader = "Cycles"
    ),

    JAR_PACKAGES_IN_CYCLES(
        id = "jarPackagesInCycles",
        displayName = "Packages In Cycles",
        description = "Number of packages participating in at least one cycle",
        category = MetricCategory.STRUCTURE,
        level = MetricLevel.JAR,
        csvHeader = "Packages In Cycles"
    ),

    JAR_PACKAGE_TANGLE_PERCENT(
        id = "jarPackageTanglePercent",
        displayName = "Package Tangle %",
        description = "Percentage of packages in cycles (Packages In Cycles / Packages × 100). Target: <10%",
        category = MetricCategory.STRUCTURE,
        level = MetricLevel.JAR,
        csvHeader = "Package Tangle %"
    ),

    JAR_AVG_CA(
        id = "jarAvgCa",
        displayName = "Avg Ca",
        description = "Average afferent coupling (incoming dependencies) across packages",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        csvHeader = "Avg Ca"
    ),

    JAR_MAX_CA(
        id = "jarMaxCa",
        displayName = "Max Ca",
        description = "Maximum afferent coupling in any package",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        csvHeader = "Max Ca"
    ),

    JAR_AVG_CE(
        id = "jarAvgCe",
        displayName = "Avg Ce",
        description = "Average efferent coupling (outgoing dependencies) across packages",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        csvHeader = "Avg Ce"
    ),

    JAR_MAX_CE(
        id = "jarMaxCe",
        displayName = "Max Ce",
        description = "Maximum efferent coupling in any package",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        csvHeader = "Max Ce"
    ),

    JAR_AVG_INSTABILITY(
        id = "jarAvgInstability",
        displayName = "Avg Instability",
        description = "Average instability (Ce / (Ca + Ce)) across packages. Range: 0.0 (stable) to 1.0 (unstable)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        csvHeader = "Avg Instability"
    ),

    JAR_MIN_INSTABILITY(
        id = "jarMinInstability",
        displayName = "Min Instability",
        description = "Minimum instability value (most stable package)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        csvHeader = "Min Instability"
    ),

    JAR_MAX_INSTABILITY(
        id = "jarMaxInstability",
        displayName = "Max Instability",
        description = "Maximum instability value (most unstable package)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        csvHeader = "Max Instability"
    ),

    JAR_AVG_WMC(
        id = "jarAvgWmc",
        displayName = "Avg WMC",
        description = "Avg WMC: Average Weighted Methods per Class (sum of cyclomatic complexity) across package. " +
            ">50 indicates high complexity",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.JAR,
        csvHeader = "Avg WMC"
    ),

    JAR_MAX_WMC(
        id = "jarMaxWmc",
        displayName = "Max WMC",
        description = "Max WMC: Maximum Weighted Methods per Class in package. >50 indicates high complexity",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.JAR,
        csvHeader = "Max WMC"
    ),

    JAR_AVG_METHOD_CC(
        id = "jarAvgMethodCc",
        displayName = "Avg Method CC",
        description = "Avg CC: Average cyclomatic complexity per method. >10 = high complexity",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.JAR,
        csvHeader = "Avg Method CC"
    ),

    JAR_MAX_METHOD_CC(
        id = "jarMaxMethodCc",
        displayName = "Max Method CC",
        description = "Max Method CC: Highest cyclomatic complexity of any method in package. " +
            ">10 indicates high complexity",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.JAR,
        csvHeader = "Max Method CC"
    ),

    JAR_AVG_LCOM4(
        id = "jarAvgLcom4",
        displayName = "Avg LCOM4",
        description = "Avg LCOM4: Average Lack of Cohesion (connected components). 1=cohesive, >1=should split class",
        category = MetricCategory.COHESION,
        level = MetricLevel.JAR,
        csvHeader = "Avg LCOM4"
    ),

    JAR_MAX_LCOM4(
        id = "jarMaxLcom4",
        displayName = "Max LCOM4",
        description = "Maximum LCOM4 of any class",
        category = MetricCategory.COHESION,
        level = MetricLevel.JAR,
        csvHeader = "Max LCOM4"
    ),

    JAR_AVG_PACKAGE_COHESION(
        id = "jarAvgPackageCohesion",
        displayName = "Avg Package Cohesion",
        description = "Average package cohesion (H = (R+1)/N where R=internal deps, N=classes). Target: 1.5-4.0",
        category = MetricCategory.COHESION,
        level = MetricLevel.JAR,
        csvHeader = "Avg Package Cohesion"
    ),

    JAR_AVG_CBO(
        id = "jarAvgCbo",
        displayName = "Avg CBO",
        description = "Average CBO (coupling between objects) of all classes",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        csvHeader = "Avg CBO"
    ),

    JAR_MAX_CBO(
        id = "jarMaxCbo",
        displayName = "Max CBO",
        description = "Maximum CBO of any class",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        csvHeader = "Max CBO"
    ),

    JAR_PUBLIC_CLASSES_PERCENT(
        id = "jarPublicClassesPercent",
        displayName = "Public Classes %",
        description = "Percentage of classes with public visibility (API surface area)",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.JAR,
        csvHeader = "Public Classes %"
    ),

    JAR_AVG_DISTANCE(
        id = "jarAvgDistance",
        displayName = "Avg Distance",
        description = "Average distance from the main sequence across packages (D = |A + I - 1|)",
        category = MetricCategory.DESIGN,
        level = MetricLevel.JAR,
        csvHeader = "Avg Distance"
    ),

    JAR_LAYER_QUALITY(
        id = "jarLayerQuality",
        displayName = "Layer Quality",
        description = "Quality of the layered package order (DSM partitioning): 0.0 to 1.0, higher = better layering",
        category = MetricCategory.STRUCTURE,
        level = MetricLevel.JAR,
        csvHeader = "Layer Quality"
    ),

    JAR_MODULARITY(
        id = "jarModularity",
        displayName = "Modularity",
        description = "Modularity of the package clusters (DSM clustering): 0.0 to 1.0, higher = better clustering",
        category = MetricCategory.STRUCTURE,
        level = MetricLevel.JAR,
        csvHeader = "Modularity"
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
            values().filter { it.level == level }

        /**
         * Get all metrics in a category.
         */
        fun forCategory(category: MetricCategory): List<MetricMetadata> =
            values().filter { it.category == category }
    }
}
