package com.github.chriskn.jarlens.model.metrics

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
    HEALTH // health scores; no registry entries, HealthScoreCalculator gives them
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
    "whose JAR implementations are all plain accessors. With one implementation its field counts. With several, " +
    "the accessor counts once (its getter and setter together), for its declaring type"

/**
 * Centralized metadata for all metrics in JarLens.
 * Single source of truth for metric names, descriptions, categories, and thresholds. Every metric has exactly one
 * level and one category. Properties, classifications and relations are not metrics; see [ValueDescriptor].
 */
@Suppress("LongParameterList")
enum class MetricMetadata(
    val id: String,
    val description: String,
    val category: MetricCategory,
    val level: MetricLevel,
    val columnName: String,
    val shortName: String? = null
) {
    // ===== METRICS =====

    INSTRUCTION_COUNT(
        id = "instructionCount",
        description = "Number of bytecode instructions, a direct measure of size",
        category = MetricCategory.SIZE,
        level = MetricLevel.METHOD,
        columnName = "Instructions"
    ),
    PARAMETER_COUNT(
        id = "parameterCount",
        description = "Number of parameters of the method",
        category = MetricCategory.SIZE,
        level = MetricLevel.METHOD,
        columnName = "Parameters",
        shortName = "Params"
    ),
    CYCLOMATIC_COMPLEXITY(
        id = "cyclomaticComplexity",
        description = "Decision points in the control flow of the method (McCabe)",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.METHOD,
        columnName = "Cyclomatic Complexity",
        shortName = "CC"
    ),
    LOOP_COUNT(
        id = "loopCount",
        description = "Number of loops in the method (backward jumps grouped by loop header)",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.METHOD,
        columnName = "Loops"
    ),
    MAX_LOOP_NESTING_DEPTH(
        id = "maxLoopNestingDepth",
        description = "Deepest loop nesting in the method (0 = no loops, 2 = loop inside a loop)",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.METHOD,
        columnName = "Max Loop Nesting"
    ),
    MAX_STACK(
        id = "maxStack",
        description = "Peak JVM operand stack depth, a sign of expression complexity. Deeply chained calls or " +
            "complex arithmetic raise it",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.METHOD,
        columnName = "Max Stack"
    ),
    MAX_LOCALS(
        id = "maxLocals",
        description = "Local variable slots: this, the parameters and the local variables. A sign of the state a " +
            "method holds",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.METHOD,
        columnName = "Max Locals"
    ),
    SWITCH_CASE_COUNT(
        id = "switchCaseCount",
        description = "Cases of tableswitch and lookupswitch instructions, the default branch excluded. A high " +
            "cyclomatic complexity with many switch cases is a flat dispatch, not tangled logic",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.METHOD,
        columnName = "Switch Cases"
    ),
    DISTINCT_CALLED_CLASSES(
        id = "distinctCalledClasses",
        description = "Distinct classes of the JAR called by this method, excluding its own class",
        category = MetricCategory.COUPLING,
        level = MetricLevel.METHOD,
        columnName = "Distinct Called Classes",
        shortName = "Called Classes"
    ),
    ATFD_METHOD(
        id = "atfdMethod",
        description = "Access To Foreign Data: fields of unrelated classes of the JAR this method reads or " +
            "writes, directly or through getters and setters. Constants (static final) are not counted",
        category = MetricCategory.COUPLING,
        level = MetricLevel.METHOD,
        columnName = "ATFD"
    ),
    ATFD_RESOLVED_METHOD(
        id = "atfdResolvedMethod",
        description = "$ATFD_RESOLVED. Equals ATFD when the method uses no such accessors",
        category = MetricCategory.COUPLING,
        level = MetricLevel.METHOD,
        columnName = "ATFD Resolved"
    ),
    FAN_IN(
        id = "fanIn",
        description = "Number of methods calling this method",
        category = MetricCategory.COUPLING,
        level = MetricLevel.METHOD,
        columnName = "Fan-In"
    ),
    FAN_OUT(
        id = "fanOut",
        description = "Number of methods called by this method",
        category = MetricCategory.COUPLING,
        level = MetricLevel.METHOD,
        columnName = "Fan-Out"
    ),
    COUPLING_FACTOR(
        id = "couplingFactor",
        description = "Instability of the method, Fan-Out / (Fan-In + Fan-Out), as for classes and packages: 0 if " +
            "it is only called, 1 if it only calls. Not defined for methods without calls",
        category = MetricCategory.COUPLING,
        level = MetricLevel.METHOD,
        columnName = "Instability"
    ),

    // Ids are keys of the thresholds file, so a rename breaks user files. A level suffix (`Class`, `Pkg`) tells apart
    // the same metric on two levels (`instabilityClass`, `instabilityPkg`); a metric on one level has none; the JAR
    // level metrics start with `jar`.
    METHOD_COUNT(
        id = "methodCount",
        description = "Total number of methods in class",
        category = MetricCategory.SIZE,
        level = MetricLevel.CLASS,
        columnName = "Method Count"
    ),
    PUBLIC_METHOD_COUNT(
        id = "publicMethodCount",
        description = "Number of public methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.CLASS,
        columnName = "Public Methods"
    ),
    NON_PRIVATE_METHOD_COUNT(
        id = "nonPrivateMethodCount",
        description = "Methods accessible outside the class: public, protected and package-private, without the " +
            "private ones",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.CLASS,
        columnName = "Non-Private Methods"
    ),
    TOTAL_INSTRUCTION_COUNT_CLASS(
        id = "totalInstructionCountClass",
        description = "Total bytecode instructions of the class, a direct measure of size",
        category = MetricCategory.SIZE,
        level = MetricLevel.CLASS,
        columnName = "Instructions"
    ),
    MAX_STACK_CLASS(
        id = "maxMethodStack",
        description = "Peak JVM operand stack depth across all methods, a sign of deeply nested expressions",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.CLASS,
        columnName = "Max Stack"
    ),
    MAX_LOCALS_CLASS(
        id = "maxMethodLocals",
        description = "Most local variable slots of any method (this, parameters and locals)",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.CLASS,
        columnName = "Max Locals"
    ),
    AVG_METHOD_PARAMETER_COUNT(
        id = "avgMethodParameterCount",
        description = "Average parameter count per method",
        category = MetricCategory.SIZE,
        level = MetricLevel.CLASS,
        columnName = "Avg Params"
    ),
    MAX_METHOD_PARAMETER_COUNT(
        id = "maxMethodParameterCount",
        description = "Largest parameter count of any method of the class",
        category = MetricCategory.SIZE,
        level = MetricLevel.CLASS,
        columnName = "Max Params"
    ),
    WEIGHTED_METHODS_PER_CLASS(
        id = "weightedMethodsPerClass",
        description = "Weighted Methods per Class: the sum of the cyclomatic complexity of the methods of the class",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.CLASS,
        columnName = "WMC"
    ),
    AVG_METHOD_COMPLEXITY(
        id = "avgMethodComplexity",
        description = "Average cyclomatic complexity per method of the class",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.CLASS,
        columnName = "Avg Method CC"
    ),
    MAX_METHOD_COMPLEXITY(
        id = "maxMethodComplexity",
        description = "Highest cyclomatic complexity of any method of the class",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.CLASS,
        columnName = "Max Method CC"
    ),
    INTERNAL_COUPLING(
        id = "internalCoupling",
        description = "Number of method-to-method calls inside the class (internal method dependencies)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        columnName = "Internal Coupling"
    ),
    AFFERENT_COUPLING_CLASS(
        id = "afferentCouplingClass",
        description = "Afferent coupling: number of classes that depend on this class (incoming dependencies)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        columnName = "Ca"
    ),
    EFFERENT_COUPLING_CLASS(
        id = "efferentCouplingClass",
        description = "Efferent coupling: number of classes this class depends on (outgoing dependencies)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        columnName = "Ce"
    ),
    TOTAL_COUPLING_CLASS(
        id = "totalCouplingClass",
        description = "Ca + Ce, the total number of dependencies of the class",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        columnName = "Coupling"
    ),
    INSTABILITY_CLASS(
        id = "instabilityClass",
        description = "I = Ce / (Ca + Ce), from 0 to 1. 0 is stable (only incoming dependencies), 1 is unstable " +
            "(only outgoing)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        columnName = "Instability"
    ),
    COUPLING_BETWEEN_OBJECTS(
        id = "couplingBetweenObjects",
        description = "Coupling Between Objects: distinct classes that use this class or are used by it, the union " +
            "of Ca and Ce. Ce alone counts only the outgoing ones",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        columnName = "CBO"
    ),
    RESPONSE_FOR_CLASS(
        id = "responseForClass",
        description = "Response For Class: the methods of the class plus the distinct methods of other classes that " +
            "they call",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        columnName = "RFC"
    ),

    // Quirk (kept, 18-RESEARCH.md section 5): LCOM4 is 1 when undefined, so it cannot tell "cohesive" from "no data".
    LCOM4(
        id = "lcom4",
        description = "Lack of Cohesion of Methods, as connected components of methods and fields. 1 is cohesive, " +
            "more than 1 means the class could be split",
        category = MetricCategory.COHESION,
        level = MetricLevel.CLASS,
        columnName = "LCOM4"
    ),
    TIGHT_CLASS_COHESION(
        id = "tightClassCohesion",
        description = "Tight Class Cohesion, from 0 to 1, higher is more cohesive: the share of method pairs that " +
            "use a common instance field. Not defined without instance fields or with fewer than 2 methods",
        category = MetricCategory.COHESION,
        level = MetricLevel.CLASS,
        columnName = "TCC"
    ),
    DEPTH_OF_INHERITANCE(
        id = "depthOfInheritance",
        description = "Depth of the Inheritance Tree: the longest path from this class to the root of its hierarchy",
        category = MetricCategory.INHERITANCE,
        level = MetricLevel.CLASS,
        columnName = "DIT"
    ),
    NUMBER_OF_CHILDREN(
        id = "numberOfChildren",
        description = "Number of direct subclasses. A high value means a widely reused class, a change affects many " +
            "subclasses",
        category = MetricCategory.INHERITANCE,
        level = MetricLevel.CLASS,
        columnName = "NOC"
    ),
    CONSTRUCTOR_COUNT(
        id = "constructorCount",
        description = "Number of constructors (no synthetic or default-argument constructors)",
        category = MetricCategory.ROLE,
        level = MetricLevel.CLASS,
        columnName = "Constructors"
    ),
    GETTER_COUNT(
        id = "getterCount",
        description = "Number of getters: methods that only return one field of the class. " +
            "Kotlin data class componentN and copy are not counted",
        category = MetricCategory.ROLE,
        level = MetricLevel.CLASS,
        columnName = "Getters"
    ),
    SETTER_COUNT(
        id = "setterCount",
        description = "Number of setters: methods that only store their parameter in one field of the class",
        category = MetricCategory.ROLE,
        level = MetricLevel.CLASS,
        columnName = "Setters"
    ),
    FACTORY_COUNT(
        id = "factoryCount",
        description = "Number of factory methods: methods that only create and return an instance of another type",
        category = MetricCategory.ROLE,
        level = MetricLevel.CLASS,
        columnName = "Factories"
    ),
    DELEGATE_COUNT(
        id = "delegateCount",
        description = "Number of delegating methods: methods that only forward to one instance method " +
            "of another class of the JAR",
        category = MetricCategory.ROLE,
        level = MetricLevel.CLASS,
        columnName = "Delegates"
    ),
    ACCESSOR_RATIO(
        id = "accessorRatio",
        description = "Share of behavioural methods that are plain getters or setters (0.0-1.0). " +
            "Close to 1 = data holder. $BEHAVIOURAL_METHODS. Undefined without behavioural methods",
        category = MetricCategory.ROLE,
        level = MetricLevel.CLASS,
        columnName = "Accessor Ratio"
    ),
    DELEGATION_RATIO(
        id = "delegationRatio",
        description = "Share of behavioural methods that only forward to another class of the JAR (0.0-1.0). " +
            "Close to 1 = facade or wrapper. $BEHAVIOURAL_METHODS. Undefined without behavioural methods",
        category = MetricCategory.ROLE,
        level = MetricLevel.CLASS,
        columnName = "Delegation Ratio"
    ),
    ATFD_CLASS(
        id = "atfd",
        description = "Access To Foreign Data (Lanza & Marinescu): distinct fields of unrelated classes of the JAR " +
            "that the class reads or writes, directly or through getters and setters. Unrelated: not the class, " +
            "its nested classes or their supertypes. Constants (static final) are not counted",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        columnName = "ATFD"
    ),
    ATFD_CLASSES(
        id = "atfdClasses",
        description = "Distinct classes whose fields make up ATFD",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        columnName = "ATFD Classes"
    ),
    CLASS_CYCLE_COUNT(
        id = "cycleCountClass",
        description = "Number of dependency cycles this class takes part in. Zero is ideal",
        category = MetricCategory.STRUCTURE,
        level = MetricLevel.CLASS,
        columnName = "Cycles"
    ),
    GENERATED_METHOD_COUNT(
        id = "generatedMethodCount",
        description = "Compiler-generated methods: $GENERATED_METHODS. Lambda bodies are code of the class and " +
            "not counted. Synthetic methods are not in Method Count or in the method table. Generated methods are " +
            "not behavioural (Accessor Ratio, Delegation Ratio)",
        category = MetricCategory.SIZE,
        level = MetricLevel.CLASS,
        columnName = "Generated Methods"
    ),
    ATFD_RESOLVED_CLASS(
        id = "atfdResolved",
        description = "$ATFD_RESOLVED. Equals ATFD when the class uses no such accessors",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        columnName = "ATFD Resolved"
    ),
    ATFD_CLASSES_RESOLVED(
        id = "atfdClassesResolved",
        description = "Distinct classes whose fields make up ATFD Resolved",
        category = MetricCategory.COUPLING,
        level = MetricLevel.CLASS,
        columnName = "ATFD Classes Resolved"
    ),
    DATA_CLASS_SHARE(
        id = "dataClassShare",
        description = "Share of the classes of the package that hold data, from 0 to 1: Kotlin data classes, " +
            "records and classes with an Accessor Ratio of at least 0.5, each class once. Interfaces count in the " +
            "denominator. A stable, concrete package with a high share is a data package (DTOs, domain model), for " +
            "which a large Distance towards the Zone of Pain is expected. Not defined for an empty package",
        category = MetricCategory.ROLE,
        level = MetricLevel.PACKAGE,
        columnName = "Data Class Share"
    ),
    CLASS_COUNT(
        id = "classCount",
        description = "Total number of classes in package",
        category = MetricCategory.SIZE,
        level = MetricLevel.PACKAGE,
        columnName = "Classes"
    ),
    PUBLIC_CLASS_COUNT(
        id = "publicClassCount",
        description = "Number of public classes",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.PACKAGE,
        columnName = "Public Classes"
    ),
    NON_PRIVATE_CLASS_COUNT(
        id = "nonPrivateClassCount",
        description = "Classes accessible outside their declaring class: public, protected and package-private, " +
            "without private nested classes",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.PACKAGE,
        columnName = "Non-Private Classes"
    ),
    TOTAL_INSTRUCTION_COUNT_PKG(
        id = "totalInstructionCountPkg",
        description = "Sum of the bytecode instructions of all classes of the package",
        category = MetricCategory.SIZE,
        level = MetricLevel.PACKAGE,
        columnName = "Total Instructions",
        shortName = "Total Inst"
    ),
    AVG_INSTRUCTION_COUNT_PKG(
        id = "avgInstructionCountPkg",
        description = "Average bytecode instruction count per class of the package",
        category = MetricCategory.SIZE,
        level = MetricLevel.PACKAGE,
        columnName = "Avg Instructions",
        shortName = "Avg Inst"
    ),
    MAX_INSTRUCTION_COUNT_PKG(
        id = "maxInstructionCountPkg",
        description = "Highest bytecode instruction count of any class of the package",
        category = MetricCategory.SIZE,
        level = MetricLevel.PACKAGE,
        columnName = "Max Instructions",
        shortName = "Max Inst"
    ),
    AVG_CLASS_WMC(
        id = "avgClassWmc",
        description = "Average Weighted Methods per Class (the sum of the cyclomatic complexity of the methods) " +
            "over the classes of the package",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.PACKAGE,
        columnName = "Avg WMC"
    ),
    MAX_CLASS_WMC(
        id = "maxClassWmc",
        description = "Highest Weighted Methods per Class of any class of the package",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.PACKAGE,
        columnName = "Max WMC"
    ),
    AVG_LCOM4(
        id = "avgLcom4",
        description = "Average Lack of Cohesion of Methods (connected components) over the classes of the package",
        category = MetricCategory.COHESION,
        level = MetricLevel.PACKAGE,
        columnName = "Avg LCOM4"
    ),
    MAX_METHOD_CC_PKG(
        id = "maxMethodCcPkg",
        description = "Highest cyclomatic complexity of any method of the package",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.PACKAGE,
        columnName = "Max Method CC"
    ),
    INTERNAL_DEPENDENCIES(
        id = "internalDependencies",
        description = "Number of dependency relationships between classes inside the package",
        category = MetricCategory.COUPLING,
        level = MetricLevel.PACKAGE,
        columnName = "Internal Coupling"
    ),

    // Quirk (kept, 18-RESEARCH.md section 5): 0.0 for an empty package.
    RELATIONAL_COHESION(
        id = "relationalCohesion",
        description = "H = (R + 1) / N, where R is the Internal Coupling and N the number of classes. Low values " +
            "mean weak cohesion, high values over-coupling",
        category = MetricCategory.COHESION,
        level = MetricLevel.PACKAGE,
        columnName = "Relational Cohesion"
    ),
    AFFERENT_COUPLING_PKG(
        id = "afferentCouplingPkg",
        description = "Afferent coupling: number of class dependencies from other packages into this package",
        category = MetricCategory.COUPLING,
        level = MetricLevel.PACKAGE,
        columnName = "Ca"
    ),
    EFFERENT_COUPLING_PKG(
        id = "efferentCouplingPkg",
        description = "Efferent coupling: number of class dependencies from this package to other packages",
        category = MetricCategory.COUPLING,
        level = MetricLevel.PACKAGE,
        columnName = "Ce"
    ),
    TOTAL_COUPLING_PKG(
        id = "totalCouplingPkg",
        description = "Ca + Ce, the total inter-package coupling",
        category = MetricCategory.COUPLING,
        level = MetricLevel.PACKAGE,
        columnName = "Coupling"
    ),
    INSTABILITY_PKG(
        id = "instabilityPkg",
        description = "I = Ce / (Ca + Ce), from 0 to 1. 0 is stable (only incoming dependencies), 1 is unstable " +
            "(only outgoing)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.PACKAGE,
        columnName = "Instability"
    ),

    // Quirk (kept, 18-RESEARCH.md section 5): HTML shows 0.0 where the CSV shows NaN for an empty package.
    ABSTRACTNESS(
        id = "abstractness",
        description = "A = (abstract classes + interfaces) / classes, from 0 (fully concrete) to 1 (fully abstract)",
        category = MetricCategory.DESIGN,
        level = MetricLevel.PACKAGE,
        columnName = "Abstractness"
    ),
    DISTANCE(
        id = "distance",
        description = "Distance from the main sequence, D = |A + I - 1|, from 0 (ideal balance of abstraction and " +
            "stability) to 1. High values mean either the Zone of Pain (concrete and stable, rigid and hard to " +
            "change) or the Zone of Uselessness (abstract and unstable, no implementations). A high value is " +
            "acceptable for foundation packages such as DTOs, models and utilities, which are concrete and stable " +
            "on purpose",
        category = MetricCategory.DESIGN,
        level = MetricLevel.PACKAGE,
        columnName = "Distance"
    ),
    PKG_CYCLE_COUNT(
        id = "cycleCountPkg",
        description = "Number of dependency cycles this package takes part in. Zero is ideal",
        category = MetricCategory.STRUCTURE,
        level = MetricLevel.PACKAGE,
        columnName = "Cycles"
    ),

    // ===== ADDED IN 18-04 (the exporters read them) =====

    PROTECTED_CLASS_COUNT(
        id = "protectedClassCount",
        description = "Number of protected classes",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.PACKAGE,
        columnName = "Protected Classes"
    ),

    PACKAGE_PRIVATE_CLASS_COUNT(
        id = "packagePrivateClassCount",
        description = "Number of package-private classes",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.PACKAGE,
        columnName = "Package-Private Classes"
    ),

    PRIVATE_CLASS_COUNT(
        id = "privateClassCount",
        description = "Number of private classes",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.PACKAGE,
        columnName = "Private Classes"
    ),

    PROTECTED_METHOD_COUNT(
        id = "protectedMethodCount",
        description = "Number of protected methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.CLASS,
        columnName = "Protected Methods"
    ),

    PACKAGE_PRIVATE_METHOD_COUNT(
        id = "packagePrivateMethodCount",
        description = "Number of package-private methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.CLASS,
        columnName = "Package-Private Methods"
    ),

    PRIVATE_METHOD_COUNT(
        id = "privateMethodCount",
        description = "Number of private methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.CLASS,
        columnName = "Private Methods"
    ),

    AVG_CBO_PKG(
        id = "avgCboPkg",
        description = "Average CBO (Coupling Between Objects) of the classes of the package",
        category = MetricCategory.COUPLING,
        level = MetricLevel.PACKAGE,
        columnName = "Avg CBO"
    ),

    // Quirk (kept, 18-RESEARCH.md section 5): averages over an empty list are 0.0.
    // The legend texts below are today's Excel Summary comments word for word, including the ones that say "in package"
    // (Classes, Total Instructions, Avg/Max WMC, Max Method CC, Avg LCOM4). Max LCOM4, Avg CBO and Max CBO have no
    // comment today; the texts here are new. The Summary sheet shows them as cell comments (ExcelExporter).
    JAR_PACKAGES(
        id = "jarPackages",
        description = "Total number of packages analyzed",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        columnName = "Packages"
    ),

    JAR_CLASSES(
        id = "jarClasses",
        description = "Total number of classes in the JAR",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        columnName = "Classes"
    ),

    JAR_ABSTRACT_CLASSES(
        id = "jarAbstractClasses",
        description = "Number of abstract classes",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        columnName = "Abstract Classes"
    ),

    JAR_INTERFACES(
        id = "jarInterfaces",
        description = "Number of interfaces",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        columnName = "Interfaces"
    ),

    JAR_ENUMS(
        id = "jarEnums",
        description = "Number of enum types",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        columnName = "Enums"
    ),

    JAR_METHODS(
        id = "jarMethods",
        description = "Total number of methods across all classes",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        columnName = "Methods"
    ),

    JAR_PUBLIC_METHODS(
        id = "jarPublicMethods",
        description = "Number of public methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.JAR,
        columnName = "Public Methods"
    ),

    JAR_PROTECTED_METHODS(
        id = "jarProtectedMethods",
        description = "Number of protected methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.JAR,
        columnName = "Protected Methods"
    ),

    JAR_PACKAGE_PRIVATE_METHODS(
        id = "jarPackagePrivateMethods",
        description = "Number of package-private methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.JAR,
        columnName = "Package-Private Methods"
    ),

    JAR_PRIVATE_METHODS(
        id = "jarPrivateMethods",
        description = "Number of private methods",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.JAR,
        columnName = "Private Methods"
    ),

    JAR_TOTAL_INSTRUCTIONS(
        id = "jarTotalInstructions",
        description = "Sum of the bytecode instructions of all classes of the JAR",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        columnName = "Total Instructions"
    ),

    JAR_AVG_INSTRUCTIONS_PER_CLASS(
        id = "jarAvgInstructionsPerClass",
        description = "Average bytecode instructions per class",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        columnName = "Avg Instructions"
    ),

    JAR_MAX_INSTRUCTIONS_PER_CLASS(
        id = "jarMaxInstructionsPerClass",
        description = "Maximum bytecode instructions in any single class",
        category = MetricCategory.SIZE,
        level = MetricLevel.JAR,
        columnName = "Max Instructions"
    ),

    JAR_CYCLES(
        id = "jarCycles",
        description = "Number of package dependency cycles",
        category = MetricCategory.STRUCTURE,
        level = MetricLevel.JAR,
        columnName = "Package Cycles"
    ),

    JAR_PACKAGES_IN_CYCLES(
        id = "jarPackagesInCycles",
        description = "Number of packages in a tangle: a package that is part of at least one cycle is in a tangle",
        category = MetricCategory.STRUCTURE,
        level = MetricLevel.JAR,
        columnName = "Packages In Cycles"
    ),

    JAR_PACKAGE_TANGLE_PERCENT(
        id = "jarPackageTanglePercent",
        description = "Packages In Cycles as a percentage of Packages",
        category = MetricCategory.STRUCTURE,
        level = MetricLevel.JAR,
        columnName = "Package Tangle Percent"
    ),

    JAR_AVG_CA(
        id = "jarAvgCa",
        description = "Average afferent coupling (incoming dependencies) across packages",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        columnName = "Avg Ca"
    ),

    JAR_MAX_CA(
        id = "jarMaxCa",
        description = "Maximum afferent coupling in any package",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        columnName = "Max Ca"
    ),

    JAR_AVG_CE(
        id = "jarAvgCe",
        description = "Average efferent coupling (outgoing dependencies) across packages",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        columnName = "Avg Ce"
    ),

    JAR_MAX_CE(
        id = "jarMaxCe",
        description = "Maximum efferent coupling in any package",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        columnName = "Max Ce"
    ),

    JAR_AVG_INSTABILITY(
        id = "jarAvgInstability",
        description = "Average instability, Ce / (Ca + Ce), over the packages. From 0 (stable) to 1 (unstable)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        columnName = "Avg Instability"
    ),

    JAR_MIN_INSTABILITY(
        id = "jarMinInstability",
        description = "Minimum instability value (most stable package)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        columnName = "Min Instability"
    ),

    JAR_MAX_INSTABILITY(
        id = "jarMaxInstability",
        description = "Maximum instability value (most unstable package)",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        columnName = "Max Instability"
    ),

    JAR_AVG_WMC(
        id = "jarAvgWmc",
        description = "Average Weighted Methods per Class over the classes of the JAR",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.JAR,
        columnName = "Avg WMC"
    ),

    JAR_MAX_WMC(
        id = "jarMaxWmc",
        description = "Highest Weighted Methods per Class of any class of the JAR",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.JAR,
        columnName = "Max WMC"
    ),

    JAR_AVG_METHOD_CC(
        id = "jarAvgMethodCc",
        description = "Average cyclomatic complexity per method",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.JAR,
        columnName = "Avg Method CC"
    ),

    JAR_MAX_METHOD_CC(
        id = "jarMaxMethodCc",
        description = "Highest cyclomatic complexity of any method of the JAR",
        category = MetricCategory.COMPLEXITY,
        level = MetricLevel.JAR,
        columnName = "Max Method CC"
    ),

    JAR_AVG_LCOM4(
        id = "jarAvgLcom4",
        description = "Average Lack of Cohesion of Methods (connected components) over the classes of the JAR",
        category = MetricCategory.COHESION,
        level = MetricLevel.JAR,
        columnName = "Avg LCOM4"
    ),

    JAR_MAX_LCOM4(
        id = "jarMaxLcom4",
        description = "Maximum LCOM4 of any class",
        category = MetricCategory.COHESION,
        level = MetricLevel.JAR,
        columnName = "Max LCOM4"
    ),

    JAR_AVG_PACKAGE_COHESION(
        id = "jarAvgPackageCohesion",
        description = "Average relational cohesion, H = (R + 1) / N, over the packages",
        category = MetricCategory.COHESION,
        level = MetricLevel.JAR,
        columnName = "Avg Relational Cohesion"
    ),

    JAR_AVG_CBO(
        id = "jarAvgCbo",
        description = "Average CBO (coupling between objects) of all classes",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        columnName = "Avg CBO"
    ),

    JAR_MAX_CBO(
        id = "jarMaxCbo",
        description = "Maximum CBO of any class",
        category = MetricCategory.COUPLING,
        level = MetricLevel.JAR,
        columnName = "Max CBO"
    ),

    JAR_PUBLIC_CLASSES_PERCENT(
        id = "jarPublicClassesPercent",
        description = "Percentage of classes with public visibility (API surface area)",
        category = MetricCategory.VISIBILITY,
        level = MetricLevel.JAR,
        columnName = "Public Classes Percent"
    ),

    JAR_AVG_DISTANCE(
        id = "jarAvgDistance",
        description = "Average distance from the main sequence, D = |A + I - 1|, over the packages",
        category = MetricCategory.DESIGN,
        level = MetricLevel.JAR,
        columnName = "Avg Distance"
    ),

    JAR_LAYER_QUALITY(
        id = "jarLayerQuality",
        description = "Quality of the layered package order (DSM partitioning), from 0 to 1, higher is better " +
            "layering",
        category = MetricCategory.STRUCTURE,
        level = MetricLevel.JAR,
        columnName = "Layer Quality"
    ),

    JAR_MODULARITY(
        id = "jarModularity",
        description = "Modularity of the package clusters (DSM clustering), from 0 to 1, higher is better " +
            "clustering",
        category = MetricCategory.STRUCTURE,
        level = MetricLevel.JAR,
        columnName = "Modularity"
    )
}
