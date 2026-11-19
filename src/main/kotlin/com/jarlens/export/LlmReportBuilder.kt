package com.jarlens.export

import com.jarlens.model.AnalysisResult
import com.jarlens.model.Class
import com.jarlens.model.CoarseType
import com.jarlens.model.Method
import com.jarlens.model.MetricMetadata
import com.jarlens.model.MetricValues
import com.jarlens.model.cycleLength
import com.jarlens.model.llm.ClassMetrics
import com.jarlens.model.llm.ClassReport
import com.jarlens.model.llm.ClassType
import com.jarlens.model.llm.Cycle
import com.jarlens.model.llm.CycleReport
import com.jarlens.model.llm.DependencyEdge
import com.jarlens.model.llm.DependencyGraph
import com.jarlens.model.llm.HealthAssessment
import com.jarlens.model.llm.HealthScore
import com.jarlens.model.llm.LlmAnalysisReport
import com.jarlens.model.llm.MethodMetrics
import com.jarlens.model.llm.MethodReport
import com.jarlens.model.llm.PackageMetrics
import com.jarlens.model.llm.PackageReport
import com.jarlens.model.llm.ReportMetadata
import com.jarlens.model.llm.Severity
import com.jarlens.model.llm.Violation
import com.jarlens.model.llm.toDto
import com.jarlens.model.thresholds.ThresholdConfig
import java.time.LocalDateTime

/**
 * Builds comprehensive LLM-optimized analysis reports.
 */
@Suppress("TooManyFunctions", "MaxLineLength")
class LlmReportBuilder {
    // The thresholds of the result being reported; set at the start of build
    private var thresholds = ThresholdConfig(emptyMap())

    /**
     * Build complete LLM analysis report from analysis result.
     */
    fun build(
        result: AnalysisResult.Success,
        jarName: String
    ): LlmAnalysisReport {
        thresholds = result.thresholds

        // Calculate derived metrics
        val summary = JarSummaryCalculator.calculate(result, jarName)
        val health = HealthScoreCalculator.calculate(summary, result)

        // The violations of the analysis
        val violations = result.violations

        // Build health assessment
        val healthAssessment = buildHealthAssessment(health)

        // Build package reports (with nested classes and methods)
        val packageReports = buildPackageReports(result, violations.byPackage)

        // Build dependency graph
        val dependencyGraph = buildDependencyGraph(result)

        // Build cycle report
        val cycleReport = buildCycleReport(result)

        return LlmAnalysisReport(
            metadata = ReportMetadata(
                jarName = jarName,
                analysisDate = LocalDateTime.now().toString(),
                version = extractVersion(jarName)
            ),
            summary = summary.toDto(),
            health = healthAssessment,
            violations = violations,
            packages = packageReports,
            dependencies = dependencyGraph,
            cycles = cycleReport
        )
    }

    /**
     * Build health assessment from health scores.
     */
    private fun buildHealthAssessment(health: com.jarlens.model.HealthScores): HealthAssessment {
        return HealthAssessment(
            overall = buildHealthScore(
                health.overallHealth,
                listOf(
                    "Coupling: ${interpretScore(health.couplingHealth)}",
                    "Complexity: ${interpretScore(health.complexityHealth)}",
                    "Cohesion: ${interpretScore(health.cohesionHealth)}"
                )
            ),
            coupling = buildHealthScore(
                health.couplingHealth,
                listOf(
                    if (health.cyclesCount > 0) "Has ${health.cyclesCount} circular dependencies" else "No circular dependencies",
                    if (health.unstablePackages > 0) "${health.unstablePackages} unstable packages" else "Packages are stable",
                    if (health.highlyCoupledPackages > 0) "${health.highlyCoupledPackages} highly coupled packages" else "Coupling is acceptable"
                )
            ),
            complexity = buildHealthScore(
                health.complexityHealth,
                listOf(
                    if (health.godClasses > 0) "${health.godClasses} god classes detected" else "No god classes",
                    if (health.complexMethods > 0) "${health.complexMethods} complex methods" else "Methods have acceptable complexity"
                )
            ),
            cohesion = buildHealthScore(
                health.cohesionHealth,
                listOf(
                    if (health.lowCohesionClasses > 0) "${health.lowCohesionClasses} low cohesion classes" else "Classes have good cohesion"
                )
            ),
            designQuality = buildHealthScore(
                health.designQualityHealth,
                listOf("Package structure analysis", "Design principles adherence")
            ),
            interpretation = interpretOverallHealth(health.overallHealth)
        )
    }

    /**
     * Build individual health score component.
     */
    private fun buildHealthScore(score: Int, factors: List<String>): HealthScore {
        return HealthScore(
            score = score,
            grade = gradeFromScore(score),
            factors = factors
        )
    }

    /**
     * Convert numeric score to grade string.
     */
    private fun gradeFromScore(score: Int): String =
        checkNotNull(thresholds.evaluate("overallHealth", score.toDouble()).classification) { "No grade for $score" }

    /**
     * Interpret score for display.
     */
    private fun interpretScore(score: Int): String = gradeFromScore(score)

    /**
     * Interpret overall health score.
     */
    private fun interpretOverallHealth(score: Int): String {
        val grade = gradeFromScore(score)
        val range = when (grade) {
            "Excellent" -> "90-100"
            "Good" -> "70-89"
            "Acceptable" -> "50-69"
            else -> "0-49"
        }
        return "$grade ($range) - The codebase has ${grade.lowercase()} architecture health"
    }

    /**
     * Build package reports with nested classes and methods.
     */
    private fun buildPackageReports(
        result: AnalysisResult.Success,
        violationsByPackage: Map<String, List<Violation>>
    ): List<PackageReport> {
        return result.packages.map { pkg ->
            val packageViolations = violationsByPackage[pkg.name] ?: emptyList()
            PackageReport(
                name = pkg.name,
                metrics = buildPackageMetrics(result.valuesOf(pkg)),
                violations = packageViolations,
                classes = pkg.classes.map { clazz ->
                    buildClassReport(
                        pkg.name,
                        clazz,
                        result.valuesOf(clazz),
                        result.methodValues.getValue(clazz.name),
                        packageViolations
                    )
                }
            )
        }
    }

    private fun buildPackageMetrics(values: MetricValues): PackageMetrics = PackageMetrics(
        classCount = values.int(MetricMetadata.CLASS_COUNT),
        publicClassCount = values.int(MetricMetadata.PUBLIC_CLASS_COUNT),
        afferentCoupling = values.int(MetricMetadata.AFFERENT_COUPLING_PKG),
        efferentCoupling = values.int(MetricMetadata.EFFERENT_COUPLING_PKG),
        instability = values[MetricMetadata.INSTABILITY_PKG].takeIf { !it.isNaN() },
        internalDependencies = values.int(MetricMetadata.INTERNAL_DEPENDENCIES),
        relationalCohesion = values[MetricMetadata.RELATIONAL_COHESION],
        abstractness = values[MetricMetadata.ABSTRACTNESS],
        distance = values[MetricMetadata.DISTANCE].takeIf { !it.isNaN() },
        dataClassShare = values[MetricMetadata.DATA_CLASS_SHARE].takeIf { !it.isNaN() },
        averageClassWMC = values[MetricMetadata.AVG_CLASS_WMC],
        maxClassWMC = values.int(MetricMetadata.MAX_CLASS_WMC),
        averageClassLCOM4 = values[MetricMetadata.AVG_LCOM4],
        maxMethodComplexity = values.int(MetricMetadata.MAX_METHOD_CC_PKG),
        totalInstructionCount = values.int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_PKG),
        averageInstructionCount = values[MetricMetadata.AVG_INSTRUCTION_COUNT_PKG],
        maxInstructionCount = values.int(MetricMetadata.MAX_INSTRUCTION_COUNT_PKG)
    )

    /**
     * Build class report with nested methods.
     */
    private fun buildClassReport(
        packageName: String,
        clazz: Class,
        values: MetricValues,
        methodValues: List<MetricValues>,
        packageViolations: List<Violation>
    ): ClassReport {
        val classViolations = packageViolations.filter { it.location.`class` == clazz.name }

        return ClassReport(
            name = clazz.name,
            type = determineClassType(clazz),
            kind = clazz.kind.label,
            visibility = clazz.visibility.name,
            frameworkInstantiated = clazz.frameworkInstantiated,
            metrics = ClassMetrics(
                wmc = values.int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS),
                lcom4 = values.int(MetricMetadata.LCOM4),
                cbo = values.int(MetricMetadata.COUPLING_BETWEEN_OBJECTS),
                rfc = values.int(MetricMetadata.RESPONSE_FOR_CLASS),
                methodCount = clazz.methods.size,
                publicMethodCount = values.int(MetricMetadata.PUBLIC_METHOD_COUNT),
                afferentCoupling = values.int(MetricMetadata.AFFERENT_COUPLING_CLASS),
                efferentCoupling = values.int(MetricMetadata.EFFERENT_COUPLING_CLASS),
                internalCoupling = values.int(MetricMetadata.INTERNAL_COUPLING),
                instability = values[MetricMetadata.INSTABILITY_CLASS].takeIf { !it.isNaN() },
                tcc = values[MetricMetadata.TIGHT_CLASS_COHESION].takeUnless { it.isNaN() },
                averageMethodComplexity = values[MetricMetadata.AVG_METHOD_COMPLEXITY],
                maxMethodComplexity = values.int(MetricMetadata.MAX_METHOD_COMPLEXITY),
                averageMethodParameterCount = values[MetricMetadata.AVG_METHOD_PARAMETER_COUNT],
                maxMethodParameterCount = values.int(MetricMetadata.MAX_METHOD_PARAMETER_COUNT),
                totalInstructionCount = values.int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS),
                dit = clazz.depthOfInheritance,
                noc = clazz.numberOfChildren,
                maxMethodStack = values.int(MetricMetadata.MAX_STACK_CLASS),
                maxMethodLocals = values.int(MetricMetadata.MAX_LOCALS_CLASS),
                constructorCount = values.int(MetricMetadata.CONSTRUCTOR_COUNT),
                getterCount = values.int(MetricMetadata.GETTER_COUNT),
                setterCount = values.int(MetricMetadata.SETTER_COUNT),
                factoryCount = values.int(MetricMetadata.FACTORY_COUNT),
                delegateCount = values.int(MetricMetadata.DELEGATE_COUNT),
                accessorRatio = values[MetricMetadata.ACCESSOR_RATIO].takeUnless { it.isNaN() },
                delegationRatio = values[MetricMetadata.DELEGATION_RATIO].takeUnless { it.isNaN() },
                atfd = values.int(MetricMetadata.ATFD_CLASS),
                atfdClasses = values.int(MetricMetadata.ATFD_CLASSES),
                generatedMethodCount = clazz.generatedMethodCount,
                atfdResolved = values.int(MetricMetadata.ATFD_RESOLVED_CLASS),
                atfdClassesResolved = values.int(MetricMetadata.ATFD_CLASSES_RESOLVED)
            ),
            violations = classViolations,
            methods = clazz.methods.zip(methodValues) { method, values ->
                buildMethodReport(packageName, clazz, method, values, classViolations)
            }
        )
    }

    /**
     * Build method report.
     */
    @Suppress("UnusedParameter")
    private fun buildMethodReport(
        packageName: String,
        clazz: Class,
        method: Method,
        values: MetricValues,
        classViolations: List<Violation>
    ): MethodReport {
        val declaringClass = clazz.declaringClassOf(method)
        // Name, descriptor and declaring class: the name alone gave every overload the violations of all
        // of them, and merged anonymous or nested classes can add methods with the same signature (bug 4).
        val methodViolations = classViolations.filter {
            it.location.method == method.name &&
                it.location.descriptor == method.descriptor &&
                it.location.declaringClass == declaringClass
        }

        return MethodReport(
            name = method.name,
            signature = method.descriptor,
            visibility = method.visibility.name,
            isLambda = method.isLambda,
            kind = method.kind.name,
            isStatic = method.isStatic,
            hasBody = method.hasBody,
            isGenerated = method.isGenerated,
            enclosingMethod = method.enclosingMethod,
            firstLine = method.firstLine,
            declaringClass = declaringClass,
            metrics = MethodMetrics(
                cyclomaticComplexity = values.int(MetricMetadata.CYCLOMATIC_COMPLEXITY),
                instructionCount = values.int(MetricMetadata.INSTRUCTION_COUNT),
                parameterCount = values.int(MetricMetadata.PARAMETER_COUNT),
                loopCount = values.int(MetricMetadata.LOOP_COUNT),
                maxLoopNestingDepth = values.int(MetricMetadata.MAX_LOOP_NESTING_DEPTH),
                switchCaseCount = values.int(MetricMetadata.SWITCH_CASE_COUNT),
                maxStack = values.int(MetricMetadata.MAX_STACK),
                maxLocals = values.int(MetricMetadata.MAX_LOCALS),
                fanIn = values.int(MetricMetadata.FAN_IN),
                fanOut = values.int(MetricMetadata.FAN_OUT),
                distinctCalledClasses = values.int(MetricMetadata.DISTINCT_CALLED_CLASSES),
                atfd = values.int(MetricMetadata.ATFD_METHOD),
                atfdResolved = values.int(MetricMetadata.ATFD_RESOLVED_METHOD),
                couplingFactor = values[MetricMetadata.COUPLING_FACTOR].takeUnless { it.isNaN() }
            ),
            violations = methodViolations
        )
    }

    /**
     * The class type of the LLM report: the Type column under its report names.
     */
    private fun determineClassType(clazz: Class): ClassType = when (clazz.coarseType) {
        CoarseType.INTERFACE -> ClassType.INTERFACE
        CoarseType.ABSTRACT -> ClassType.ABSTRACT_CLASS
        CoarseType.ENUM -> ClassType.ENUM
        CoarseType.CLASS -> ClassType.CLASS
    }

    /**
     * Build dependency graph.
     */
    private fun buildDependencyGraph(result: AnalysisResult.Success): DependencyGraph {
        // Package dependencies (the package edges of the code graph)
        val packageDeps = result.graph.packageDependencies().map { dep ->
            DependencyEdge(
                from = dep.from,
                to = dep.to,
                type = "internal"
            )
        }

        // Class dependencies (the class edges of the code graph)
        val classDeps = result.packages.flatMap { pkg ->
            pkg.classes.flatMap { clazz ->
                result.graph.dependenciesOf(clazz.name).keys.map { to ->
                    DependencyEdge(
                        from = clazz.name,
                        to = to,
                        type = if (isInternalDependency(result, to)) "internal" else "external"
                    )
                }
            }
        }.distinctBy { "${it.from}:${it.to}" }

        return DependencyGraph(
            packageDependencies = packageDeps,
            classDependencies = classDeps
        )
    }

    /**
     * Check if a class is internal to the JAR.
     */
    private fun isInternalDependency(result: AnalysisResult.Success, className: String): Boolean {
        return result.packages.any { pkg ->
            pkg.classes.any { it.name == className }
        }
    }

    /**
     * Build cycle report.
     */
    private fun buildCycleReport(result: AnalysisResult.Success): CycleReport {
        val packageCycles = result.cycles.mapIndexed { index, cycle ->
            Cycle(
                id = "CYCLE_PKG_${String.format(java.util.Locale.US, "%03d", index + 1)}",
                path = cycle,
                severity = Severity.CRITICAL,
                impact = "Prevents independent testing and deployment of these packages",
                suggestion = "Introduce shared interfaces or use dependency inversion to break the cycle"
            )
        }

        val classCycles = result.classCycles.mapIndexed { index, cycle ->
            Cycle(
                id = "CYCLE_CLASS_${String.format(java.util.Locale.US, "%03d", index + 1)}",
                path = cycle,
                severity = determineCycleSeverity(cycle.cycleLength()),
                impact = "Creates tight coupling between classes, making them hard to change independently",
                suggestion = "Refactor to use interfaces, extract common functionality, or apply design patterns"
            )
        }

        return CycleReport(
            packageCycles = packageCycles,
            classCycles = classCycles
        )
    }

    /**
     * Determine severity based on the number of distinct classes in the cycle.
     */
    private fun determineCycleSeverity(cycleSize: Int): Severity =
        thresholds.evaluate("classCycleLength", cycleSize.toDouble()).severity?.let { Severity.valueOf(it.name) }
            ?: Severity.LOW

    /**
     * Extract version from JAR name (e.g., "app-1.0.0.jar" -> "1.0.0").
     */
    private fun extractVersion(jarName: String): String? {
        val versionPattern = Regex("""(\d+\.\d+(?:\.\d+)?)""")
        return versionPattern.find(jarName)?.value
    }
}
