package com.github.chriskn.jarlens.testdata

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.RunInfo
import com.github.chriskn.jarlens.analysis.components.CycleComponentCalculator
import com.github.chriskn.jarlens.analysis.judgment.HealthScoreCalculator
import com.github.chriskn.jarlens.analysis.judgment.ViolationDetector
import com.github.chriskn.jarlens.analysis.metrics.ComplexityMetrics
import com.github.chriskn.jarlens.analysis.metrics.CouplingMetrics
import com.github.chriskn.jarlens.analysis.metrics.MetricsStage
import com.github.chriskn.jarlens.analysis.metrics.SizeMetrics
import com.github.chriskn.jarlens.analysis.structure.cycleMembershipCounts
import com.github.chriskn.jarlens.analysis.structure.dsm.DsmClusterer
import com.github.chriskn.jarlens.analysis.structure.dsm.DsmPartitioner
import com.github.chriskn.jarlens.analysis.summary.JarSummaryCalculator
import com.github.chriskn.jarlens.analysis.summary.ReportSummaryCalculator
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.code.Dependency
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.Field
import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.MethodCall
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.PackageDependency
import com.github.chriskn.jarlens.model.code.PackageLevelMetrics
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.model.findings.ViolationCatalog
import com.github.chriskn.jarlens.model.findings.ViolationSummary
import com.github.chriskn.jarlens.model.graph.ClassNode
import com.github.chriskn.jarlens.model.graph.CodeGraph
import com.github.chriskn.jarlens.model.graph.JarInfo
import com.github.chriskn.jarlens.model.graph.PackageNode
import com.github.chriskn.jarlens.model.jar.JarSummary
import com.github.chriskn.jarlens.model.metrics.MetricLevel
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.metrics.MetricValues
import com.github.chriskn.jarlens.model.structure.CycleComponents
import com.github.chriskn.jarlens.model.structure.DsmClusters
import com.github.chriskn.jarlens.model.structure.DsmLayers
import com.github.chriskn.jarlens.model.summary.ReportSummary
import com.github.chriskn.jarlens.model.summary.RunOptions
import com.github.chriskn.jarlens.model.thresholds.RuleSyntax
import com.github.chriskn.jarlens.model.thresholds.Threshold
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig
import java.time.LocalDateTime

/*
 * Test data builders (18-02 step 1a): tests build analysis results and model elements here, never through the model
 * constructors, so a model change touches this file and not the tests.
 *
 * Each builder takes the parameters of its constructor with the same names, order and defaults. Parameters the
 * constructor requires but tests often leave empty get a default here (no methods, no dependencies, a `()V`
 * descriptor, ...).
 */

@Suppress("LongParameterList") // mirrors the AnalysisResult.Success constructor
fun anAnalysisResult(
    packages: List<Package> = emptyList(),
    packageDependencies: List<PackageDependency> = emptyList(),
    cycles: List<List<String>> = emptyList(),
    classCycles: List<List<String>> = emptyList(),
    packageMetrics: Map<String, PackageLevelMetrics> = emptyMap(),
    warnings: List<String> = emptyList(),
    graph: CodeGraph = aCodeGraph(packages, packageDependencies),
    dsmLayers: DsmLayers = DsmPartitioner().partitionByLayers(packages, graph.packageDependencies()),
    dsmClusters: DsmClusters = DsmClusterer().clusterByModularity(packages, graph.packageDependencies()),
    packageCycleCounts: Map<String, Int> = cycleMembershipCounts(cycles),
    classCycleCounts: Map<String, Int> = cycleMembershipCounts(classCycles),
    methodValues: Map<String, List<MetricValues>> = methodValuesOf(packages),
    classValues: Map<String, MetricValues> = MetricsStage.classValues(packages, graph, methodValues, classCycleCounts),
    packageValues: Map<String, MetricValues> = packageValuesOf(
        packages,
        if (packageDependencies.isEmpty()) aCodeGraph(packages, derivedPackageDependencies(packages)) else graph,
        classValues,
        methodValues,
        packageCycleCounts,
        packageMetrics
    ),
    jarValues: MetricValues =
        MetricsStage.jarValues(packages, classValues, methodValues, packageValues, cycles, dsmLayers, dsmClusters),
    thresholds: ThresholdConfig = ThresholdLoader.defaults(),
    violations: ViolationCatalog? = null,
    cycleComponents: CycleComponents =
        CycleComponentCalculator.calculate(graph, cycles, classCycles, packageValues, classValues)
): AnalysisResult.Success {
    val noViolations = ViolationCatalog(ViolationSummary(0, 0, 0, 0, 0), emptyMap(), emptyMap(), emptyList())
    val summary = JarSummaryCalculator.calculate(jarValues, graph.jar.name)
    val result = AnalysisResult.Success(
        packages, cycles, classCycles, graph, dsmLayers, dsmClusters,
        packageCycleCounts, classCycleCounts, methodValues, classValues, packageValues, jarValues, thresholds,
        noViolations, summary, HealthScoreCalculator.pending(summary), ReportSummary.PENDING, warnings, cycleComponents
    )
    val detected = result.copy(violations = violations ?: ViolationDetector(thresholds).detectAll(result))
    val judged = detected.copy(health = HealthScoreCalculator.calculate(summary, detected))
    return judged.copy(report = ReportSummaryCalculator.calculate(judged, RunInfo("test"), defaultRunOptions(), 0))
}

/** The detector as tests called it before 18-06: the summary was never read. */
fun ViolationDetector.detectAll(
    result: AnalysisResult.Success,
    @Suppress("UNUSED_PARAMETER") summary: JarSummary
): ViolationCatalog =
    detectAll(result)

/**
 * The package values of [packages], with [stated] values by hand: for the packages listed there and, as tests state
 * package values of packages they do not build, for the other names of [stated] as well.
 */
@Suppress("LongParameterList") // the inputs of the package calculators and the hand-stated values
fun packageValuesOf(
    packages: List<Package>,
    graph: CodeGraph,
    classValues: Map<String, MetricValues>,
    methodValues: Map<String, List<MetricValues>>,
    cycleCounts: Map<String, Int>,
    stated: Map<String, PackageLevelMetrics>
): Map<String, MetricValues> {
    val calculated = MetricsStage.packageValues(packages, graph, classValues, methodValues, cycleCounts)
    val extra = (stated.keys - calculated.keys).associateWith { packageMetricsOf(aPackage(it)) }
    return (calculated + extra).mapValues { (name, values) -> values.overriddenByOrSelf(stated[name]) }
}

/** The classes [cls] depends on, as the code graph states them (outgoing), with their strength. */
fun AnalysisResult.Success.outgoingOf(cls: Class): Set<Dependency> =
    graph.dependenciesOf(cls.name).map { (to, type) -> Dependency(cls.name, to, type) }.toSet()

/** The classes that depend on [cls], as the code graph states them (incoming), with their strength. */
fun AnalysisResult.Success.incomingOf(cls: Class): Set<Dependency> =
    graph.classNamed(cls.name)?.let { node ->
        graph.dependentsOf(node).map { (from, type) -> Dependency(from.name, cls.name, type) }.toSet()
    }.orEmpty()

private fun packageCouplingOf(pkg: Package): MetricValues {
    pkg.classes.forEach {
        check(
            it in declaredDependencies
        ) { "${it.name} was not built by aClass: read it from the result" }
    }
    return packageMetricsOf(pkg)
}

/** The values of the package metrics of [pkg], on its own in a graph of its dependencies (no cycles). */
fun packageMetricsOf(pkg: Package): MetricValues {
    val packages = listOf(pkg)
    val graph = aCodeGraph(packages, derivedPackageDependencies(packages))
    val methods = methodValuesOf(packages)
    val classes = MetricsStage.classValues(packages, graph, methods, emptyMap())
    return MetricsStage.packageValues(packages, graph, classes, methods, emptyMap()).getValue(pkg.name)
}

/** The package dependencies the class dependency sets of [packages] state, in both directions, one per class pair. */
fun derivedPackageDependencies(packages: List<Package>): List<PackageDependency> {
    val pairs = LinkedHashSet<Pair<String, String>>()
    packages.flatMap { it.classes }.forEach { cls ->
        cls.outgoingDependencies.forEach { pairs.add(cls.name to it.to) }
        cls.incomingDependencies.forEach { pairs.add(it.from to cls.name) }
    }
    fun packageOf(className: String) = className.substringBeforeLast('.', "")
    return pairs.filter { packageOf(it.first) != packageOf(it.second) && packageOf(it.second).isNotEmpty() }
        .groupingBy { packageOf(it.first) to packageOf(it.second) }.eachCount()
        .map { (pair, count) -> PackageDependency(pair.first, pair.second, count) }
}

/** These package values with [m] stated by hand, or unchanged without it. */
fun MetricValues.overriddenByOrSelf(m: PackageLevelMetrics?): MetricValues = if (m == null) this else overriddenBy(m)

/** These package values with [m] stated by hand: Ca, Ce, instability, internal dependencies, cohesion, A, D, share. */
fun MetricValues.overriddenBy(m: PackageLevelMetrics): MetricValues {
    val builder = MetricValues.Builder(MetricLevel.PACKAGE)
    metricsOfLevel(MetricLevel.PACKAGE).forEach { builder[it] = this[it] }
    builder[MetricMetadata.AFFERENT_COUPLING_PKG] = m.afferentCoupling
    builder[MetricMetadata.EFFERENT_COUPLING_PKG] = m.efferentCoupling
    builder[MetricMetadata.TOTAL_COUPLING_PKG] = m.afferentCoupling + m.efferentCoupling
    builder[MetricMetadata.INSTABILITY_PKG] = m.instability
    builder[MetricMetadata.INTERNAL_DEPENDENCIES] = m.internalDependencies
    builder[MetricMetadata.RELATIONAL_COHESION] = m.relationalCohesion
    builder[MetricMetadata.ABSTRACTNESS] = m.abstractness
    builder[MetricMetadata.DISTANCE] = m.distance
    builder[MetricMetadata.DATA_CLASS_SHARE] = m.dataClassShare
    return builder.build()
}

/** This result with [metrics] stated by hand for some packages; the JAR values follow from the package values. */
fun AnalysisResult.Success.withPackageMetrics(metrics: Map<String, PackageLevelMetrics>): AnalysisResult.Success {
    val values = packageValues.mapValues { (name, calculated) ->
        metrics[name]?.let {
            calculated.overriddenBy(it)
        } ?: calculated
    }
    return copy(
        packageValues = values,
        jarValues = MetricsStage.jarValues(packages, classValues, methodValues, values, cycles, dsmLayers, dsmClusters)
    )
}

/** The package values of a result, as the hand-stated values (see [PackageLevelMetrics]). */
val AnalysisResult.Success.packageMetrics: Map<String, PackageLevelMetrics>
    get() = packageValues.mapValues { (_, v) ->
        PackageLevelMetrics(
            v.int(MetricMetadata.AFFERENT_COUPLING_PKG),
            v.int(MetricMetadata.EFFERENT_COUPLING_PKG),
            v[MetricMetadata.INSTABILITY_PKG],
            v.int(MetricMetadata.INTERNAL_DEPENDENCIES),
            v[MetricMetadata.RELATIONAL_COHESION],
            v[MetricMetadata.ABSTRACTNESS],
            v[MetricMetadata.DISTANCE],
            v[MetricMetadata.DATA_CLASS_SHARE]
        )
    }

/*
 * The package getters that 18-04 step 4c removed, as test-side views on the calculated values.
 */
val Package.afferentCoupling: Int get() = packageCouplingOf(this).int(MetricMetadata.AFFERENT_COUPLING_PKG)
val Package.efferentCoupling: Int get() = packageCouplingOf(this).int(MetricMetadata.EFFERENT_COUPLING_PKG)
val Package.instability: Double get() = packageCouplingOf(this)[MetricMetadata.INSTABILITY_PKG]
val Package.nonPrivateClassCount: Int get() = packageMetricsOf(this).int(MetricMetadata.NON_PRIVATE_CLASS_COUNT)
val Package.publicClassCount: Int get() = packageMetricsOf(this).int(MetricMetadata.PUBLIC_CLASS_COUNT)

/** The method values of [packages] as the Metrics stage computes them: by class name, in the order of the methods. */
fun methodValuesOf(packages: List<Package>): Map<String, List<MetricValues>> = MetricsStage.methodValues(packages)

/**
 * The coupling values of [cls] (Ca, Ce, I, CBO) depend on the other classes of the JAR: a hand-built class states them
 * with its dependencies, a parsed class has them in the values of its result.
 */
private fun couplingOf(cls: Class): MetricValues {
    check(cls in declaredDependencies) { "${cls.name} was not built by aClass: read its coupling from the result" }
    return classMetricsOf(cls)
}

/** The values of the class metrics of [cls], on its own in a graph of its dependencies (no cycles). */
fun classMetricsOf(cls: Class): MetricValues {
    val packages = listOf(aPackage(cls.name.substringBeforeLast('.', ""), listOf(cls)))
    return MetricsStage.classValues(
        packages,
        aCodeGraph(packages),
        methodValuesOf(packages),
        emptyMap()
    ).getValue(cls.name)
}

/** The values of the method metrics of [method], from the calculators of the Metrics stage. */
fun metricsOf(method: Method): MetricValues = MetricValues.Builder(MetricLevel.METHOD).apply {
    SizeMetrics.method(method, this)
    ComplexityMetrics.method(method, this)
    CouplingMetrics.method(method, this)
}.build()

/*
 * The method getters that 18-04 step 4a removed, as test-side views on the calculated values: tests that assert on a
 * hand-built or parsed method keep their expectations and read the value the Metrics stage attaches.
 */
val Method.fanIn: Int get() = metricsOf(this).int(MetricMetadata.FAN_IN)
val Method.fanOut: Int get() = metricsOf(this).int(MetricMetadata.FAN_OUT)
val Method.couplingFactor: Double get() = metricsOf(this)[MetricMetadata.COUPLING_FACTOR]
val Method.distinctCalledClasses: Int get() = metricsOf(this).int(MetricMetadata.DISTINCT_CALLED_CLASSES)
val Method.atfd: Int get() = metricsOf(this).int(MetricMetadata.ATFD_METHOD)
val Method.atfdResolved: Int get() = metricsOf(this).int(MetricMetadata.ATFD_RESOLVED_METHOD)

/*
 * The class getters that 18-04 step 4b removed, as test-side views on the calculated values (see the method
 * views above).
 */
val Class.afferentCoupling: Int get() = couplingOf(this).int(MetricMetadata.AFFERENT_COUPLING_CLASS)
val Class.efferentCoupling: Int get() = couplingOf(this).int(MetricMetadata.EFFERENT_COUPLING_CLASS)
val Class.instability: Double get() = couplingOf(this)[MetricMetadata.INSTABILITY_CLASS]
val Class.internalCoupling: Int get() = classMetricsOf(this).int(MetricMetadata.INTERNAL_COUPLING)
val Class.nonPrivateMethodCount: Int get() = classMetricsOf(this).int(MetricMetadata.NON_PRIVATE_METHOD_COUNT)
val Class.publicMethodCount: Int get() = classMetricsOf(this).int(MetricMetadata.PUBLIC_METHOD_COUNT)
val Class.constructorCount: Int get() = classMetricsOf(this).int(MetricMetadata.CONSTRUCTOR_COUNT)
val Class.getterCount: Int get() = classMetricsOf(this).int(MetricMetadata.GETTER_COUNT)
val Class.setterCount: Int get() = classMetricsOf(this).int(MetricMetadata.SETTER_COUNT)
val Class.factoryCount: Int get() = classMetricsOf(this).int(MetricMetadata.FACTORY_COUNT)
val Class.delegateCount: Int get() = classMetricsOf(this).int(MetricMetadata.DELEGATE_COUNT)
val Class.accessorRatio: Double get() = classMetricsOf(this)[MetricMetadata.ACCESSOR_RATIO]
val Class.delegationRatio: Double get() = classMetricsOf(this)[MetricMetadata.DELEGATION_RATIO]
val Class.atfd: Int get() = classMetricsOf(this).int(MetricMetadata.ATFD_CLASS)
val Class.atfdClasses: Int get() = classMetricsOf(this).int(MetricMetadata.ATFD_CLASSES)
val Class.atfdResolved: Int get() = classMetricsOf(this).int(MetricMetadata.ATFD_RESOLVED_CLASS)
val Class.atfdClassesResolved: Int get() = classMetricsOf(this).int(MetricMetadata.ATFD_CLASSES_RESOLVED)
val Class.weightedMethodsPerClass: Int get() = classMetricsOf(this).int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS)
val Class.averageMethodComplexity: Double get() = classMetricsOf(this)[MetricMetadata.AVG_METHOD_COMPLEXITY]
val Class.maxMethodComplexity: Int get() = classMetricsOf(this).int(MetricMetadata.MAX_METHOD_COMPLEXITY)
val Class.averageMethodParameterCount: Double get() = classMetricsOf(this)[MetricMetadata.AVG_METHOD_PARAMETER_COUNT]
val Class.maxMethodParameterCount: Int get() = classMetricsOf(this).int(MetricMetadata.MAX_METHOD_PARAMETER_COUNT)
val Class.totalInstructionCount: Int get() = classMetricsOf(this).int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS)
val Class.maxMethodStack: Int get() = classMetricsOf(this).int(MetricMetadata.MAX_STACK_CLASS)
val Class.maxMethodLocals: Int get() = classMetricsOf(this).int(MetricMetadata.MAX_LOCALS_CLASS)
val Class.responseForClass: Int get() = classMetricsOf(this).int(MetricMetadata.RESPONSE_FOR_CLASS)
val Class.couplingBetweenObjects: Int get() = couplingOf(this).int(MetricMetadata.COUPLING_BETWEEN_OBJECTS)
val Class.tightClassCohesion: Double get() = classMetricsOf(this)[MetricMetadata.TIGHT_CLASS_COHESION]
val Class.lackOfCohesionOfMethods4: Int get() = classMetricsOf(this).int(MetricMetadata.LCOM4)

/**
 * The code graph of hand-built [packages]: their classes, a `DependsOn` edge for every outgoing dependency of a class,
 * and a `PackageDependsOn` edge for each of [packageDependencies], as given. A class's incoming dependencies add the
 * edges of its dependents. Ends outside [packages] become nodes too,
 * so hand-built data keeps every relation it states; self-dependencies are left out, as the parser leaves them out.
 */
fun aCodeGraph(
    packages: List<Package>,
    packageDependencies: List<PackageDependency> = emptyList(),
    jar: JarInfo = JarInfo("test.jar", emptySet())
): CodeGraph {
    val builder = CodeGraph.Builder()
    val packageNodes = LinkedHashMap<String, PackageNode>()
    val classNodes = LinkedHashMap<String, ClassNode>()
    fun packageNode(name: String) = packageNodes.getOrPut(name) { PackageNode(name).also { builder.addPackage(it) } }
    fun classNode(cls: Class, pkg: String) = classNodes.getOrPut(cls.name) {
        ClassNode(cls).also { builder.addClass(packageNode(pkg), it) }
    }
    packages.forEach { pkg ->
        packageNode(pkg.name)
        pkg.classes.forEach { classNode(it, pkg.name) }
    }
    addDependencies(
        builder,
        packages,
        classNodes
    ) { name -> classNode(aClass(name), name.substringBeforeLast('.', "")) }
    packageDependencies.filter { it.from != it.to }.forEach {
        builder.packageDependsOn(packageNode(it.from), packageNode(it.to), it.classCount)
    }
    return builder.build(jar)
}

/** The `DependsOn` edges of the dependency sets of [packages], one per class pair, as outgoing and as incoming. */
private fun addDependencies(
    builder: CodeGraph.Builder,
    packages: List<Package>,
    classNodes: Map<String, ClassNode>,
    nodeOf: (String) -> ClassNode
) {
    val edges = HashSet<Pair<String, String>>()
    fun dependsOn(from: String, to: String, type: DependencyType) {
        if (from == to || !edges.add(from to to)) return
        builder.dependsOn(classNodes[from] ?: nodeOf(from), classNodes[to] ?: nodeOf(to), type)
    }
    packages.flatMap { it.classes }.forEach { cls ->
        cls.outgoingDependencies.forEach { dependsOn(cls.name, it.to, it.type) }
        cls.incomingDependencies.forEach { dependsOn(it.from, cls.name, it.type) }
    }
}

fun aPackage(name: String, classes: List<Class> = emptyList()): Package = Package(name, classes)

@Suppress("LongParameterList") // mirrors the Class constructor
fun aClass(
    name: String,
    methods: List<Method> = emptyList(),
    incomingDependencies: Set<Dependency> = emptySet(),
    outgoingDependencies: Set<Dependency> = emptySet(),
    isAbstract: Boolean = false,
    isInterface: Boolean = false,
    isEnum: Boolean = false,
    superClassName: String? = null,
    depthOfInheritance: Int = 0,
    numberOfChildren: Int = 0,
    visibility: Visibility = Visibility.PUBLIC,
    fields: List<Field> = emptyList(),
    frameworkInstantiated: List<String> = emptyList(),
    kind: ClassKind = ClassKind.CLASS,
    generatedMethodCount: Int = 0,
    sourceFile: String = ""
): Class = Class(
    name = name,
    methods = methods,
    isAbstract = isAbstract,
    isInterface = isInterface,
    isEnum = isEnum,
    superClassName = superClassName,
    depthOfInheritance = depthOfInheritance,
    numberOfChildren = numberOfChildren,
    visibility = visibility,
    fields = fields,
    frameworkInstantiated = frameworkInstantiated,
    kind = kind,
    generatedMethodCount = generatedMethodCount,
    sourceFile = sourceFile
).also {
    declaredDependencies[it] = incomingDependencies to outgoingDependencies
}

/*
 * The class dependencies a test states with `aClass` (incoming and outgoing), by the identity of the class: the
 * model has no dependency sets since 18-04 step 4d, so `aCodeGraph` turns these into `DependsOn` edges.
 */
private val declaredDependencies = java.util.IdentityHashMap<Class, Pair<Set<Dependency>, Set<Dependency>>>()

/** The incoming dependencies stated for a hand-built class. */
val Class.incomingDependencies: Set<Dependency>
    get() = declaredDependencies[this]?.first.orEmpty()

/** The outgoing dependencies stated for a hand-built class. */
val Class.outgoingDependencies: Set<Dependency>
    get() = declaredDependencies[this]?.second.orEmpty()

@Suppress("LongParameterList") // mirrors the Method constructor
fun aMethod(
    name: String,
    descriptor: String = "()V",
    incomingCalls: Set<MethodCall> = emptySet(),
    outgoingCalls: Set<MethodCall> = emptySet(),
    selfFieldAccesses: Set<String> = emptySet(),
    visibility: Visibility = Visibility.PUBLIC,
    cyclomaticComplexity: Int = 1,
    instructionCount: Int = 0,
    loopCount: Int = 0,
    maxLoopNestingDepth: Int = 0,
    maxStack: Int = 0,
    maxLocals: Int = 0,
    switchCaseCount: Int = 0,
    kind: MethodKind = MethodKind.OTHER,
    accessedField: FieldRef? = null,
    foreignDataAccesses: Set<FieldRef> = emptySet(),
    resolvedAccessorData: Set<FieldRef> = emptySet(),
    isGenerated: Boolean = false,
    isStatic: Boolean = false,
    hasBody: Boolean = true,
    enclosingMethod: String? = null,
    firstLine: Int? = null,
    declaringClass: String? = null
): Method = Method(
    name = name,
    descriptor = descriptor,
    incomingCalls = incomingCalls,
    outgoingCalls = outgoingCalls,
    selfFieldAccesses = selfFieldAccesses,
    visibility = visibility,
    cyclomaticComplexity = cyclomaticComplexity,
    instructionCount = instructionCount,
    loopCount = loopCount,
    maxLoopNestingDepth = maxLoopNestingDepth,
    maxStack = maxStack,
    maxLocals = maxLocals,
    switchCaseCount = switchCaseCount,
    kind = kind,
    accessedField = accessedField,
    foreignDataAccesses = foreignDataAccesses,
    resolvedAccessorData = resolvedAccessorData,
    isGenerated = isGenerated,
    isStatic = isStatic,
    hasBody = hasBody,
    enclosingMethod = enclosingMethod,
    firstLine = firstLine,
    declaringClass = declaringClass
)

fun aDependency(from: String, to: String, type: DependencyType = DependencyType.DEPENDENCY): Dependency =
    Dependency(from, to, type)

fun aPackageDependency(from: String, to: String, classCount: Int = 1): PackageDependency =
    PackageDependency(from, to, classCount)

@Suppress("LongParameterList") // mirrors the PackageLevelMetrics constructor
fun aPackageLevelMetrics(
    afferentCoupling: Int = 0,
    efferentCoupling: Int = 0,
    instability: Double = 0.0,
    internalDependencies: Int = 0,
    relationalCohesion: Double = 0.0,
    abstractness: Double = 0.0,
    distance: Double = 0.0,
    dataClassShare: Double = Double.NaN
): PackageLevelMetrics = PackageLevelMetrics(
    afferentCoupling = afferentCoupling,
    efferentCoupling = efferentCoupling,
    instability = instability,
    internalDependencies = internalDependencies,
    relationalCohesion = relationalCohesion,
    abstractness = abstractness,
    distance = distance,
    dataClassShare = dataClassShare
)

fun aField(
    name: String,
    descriptor: String = "I",
    visibility: Visibility = Visibility.PRIVATE,
    isStatic: Boolean = false,
    isFinal: Boolean = false
): Field = Field(name, descriptor, visibility, isStatic, isFinal)

fun aMethodCall(
    fromClass: String,
    fromMethod: String,
    toClass: String,
    toMethod: String,
    type: DependencyType = DependencyType.DEPENDENCY
): MethodCall = MethodCall(fromClass, fromMethod, toClass, toMethod, type)

fun aFieldRef(owner: String, name: String): FieldRef = FieldRef(owner, name)

@Suppress("LongParameterList") // mirrors the JarSummary constructor
fun aJarSummary(
    jarName: String,
    analysisDate: LocalDateTime,
    packages: Int,
    classes: Int,
    abstractClasses: Int,
    interfaces: Int,
    enums: Int,
    methods: Int,
    publicMethods: Int,
    protectedMethods: Int,
    packagePrivateMethods: Int,
    privateMethods: Int,
    totalInstructions: Long,
    avgInstructionsPerClass: Double,
    maxInstructionsPerClass: Long,
    cycles: Int,
    packagesInCycles: Int,
    packageTanglePercent: Double,
    avgCa: Double,
    maxCa: Int,
    avgCe: Double,
    maxCe: Int,
    avgInstability: Double,
    minInstability: Double,
    maxInstability: Double,
    avgCBO: Double,
    maxCBO: Int,
    avgWMC: Double,
    maxWMC: Int,
    avgMethodCC: Double,
    maxMethodCC: Int,
    avgLCOM4: Double,
    maxLCOM4: Int,
    avgPackageCohesion: Double,
    publicClassesPercent: Double
): JarSummary = JarSummary(
    jarName = jarName,
    analysisDate = analysisDate,
    packages = packages,
    classes = classes,
    abstractClasses = abstractClasses,
    interfaces = interfaces,
    enums = enums,
    methods = methods,
    publicMethods = publicMethods,
    protectedMethods = protectedMethods,
    packagePrivateMethods = packagePrivateMethods,
    privateMethods = privateMethods,
    totalInstructions = totalInstructions,
    avgInstructionsPerClass = avgInstructionsPerClass,
    maxInstructionsPerClass = maxInstructionsPerClass,
    cycles = cycles,
    packagesInCycles = packagesInCycles,
    packageTanglePercent = packageTanglePercent,
    avgCa = avgCa,
    maxCa = maxCa,
    avgCe = avgCe,
    maxCe = maxCe,
    avgInstability = avgInstability,
    minInstability = minInstability,
    maxInstability = maxInstability,
    avgCBO = avgCBO,
    maxCBO = maxCBO,
    avgWMC = avgWMC,
    maxWMC = maxWMC,
    avgMethodCC = avgMethodCC,
    maxMethodCC = maxMethodCC,
    avgLCOM4 = avgLCOM4,
    maxLCOM4 = maxLCOM4,
    avgPackageCohesion = avgPackageCohesion,
    publicClassesPercent = publicClassesPercent
)

/**
 * The violation thresholds of a test as a [ThresholdConfig]: the limits it names, and the severities of 0.7.1 scaled
 * with them (MEDIUM from 1.5 x the limit, HIGH from 2 x, for LCOM4 3 x), so tests keep their limits and severities.
 */
@Suppress("FunctionName", "LongParameterList")
fun ViolationThresholds(
    wmc: Int = 50,
    cc: Int = 10,
    instability: Double = 0.8,
    cbo: Int = 10,
    lcom4: Int = 2
): ThresholdConfig {
    fun scaled(limit: Int, high: Double) = listOf(">= ${limit * high}: HIGH", ">= ${limit * 1.5}: MEDIUM", "else: LOW")
    fun threshold(limit: Number, severity: List<String>) = Threshold(
        acceptable = RuleSyntax.parseCondition("<= $limit"),
        severity = RuleSyntax.parseRule(severity, RuleSyntax::parseSeverity)
    )
    return ThresholdConfig(
        mapOf(
            "weightedMethodsPerClass" to threshold(wmc, scaled(wmc, 2.0)),
            "cyclomaticComplexity" to threshold(cc, scaled(cc, 2.0)),
            "couplingBetweenObjects" to threshold(cbo, scaled(cbo, 2.0)),
            "lcom4" to threshold(lcom4, scaled(lcom4, 3.0)),
            "instabilityPkg" to threshold(instability, listOf("else: MEDIUM")),
            "avgCboPkg" to threshold(cbo, listOf("else: MEDIUM")),
            "packageComponentSize" to threshold(0, listOf(">= 3: CRITICAL", "else: HIGH")),
            "packageParentChildComponent" to threshold(0, listOf("else: MEDIUM")),
            "classComponentWithinPackage" to threshold(0, listOf("else: MEDIUM")),
            "classComponentAcrossPackages" to threshold(0, listOf(">= 3: HIGH", "else: MEDIUM"))
        )
    )
}

/** The registry entries of one level (the production code never selects by level). */
fun metricsOfLevel(level: MetricLevel): List<MetricMetadata> = MetricMetadata.entries.filter { it.level == level }

/** The options of a run without any: what the builders pass to the summary calculator. */
fun defaultRunOptions() = RunOptions(false, emptyList(), emptyList(), null, null, RunInfo.DEFAULT_TOP)
