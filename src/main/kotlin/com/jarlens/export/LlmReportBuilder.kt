package com.jarlens.export

import com.jarlens.analyzer.ViolationDetector
import com.jarlens.analyzer.cycleLength
import com.jarlens.model.AnalysisResult
import com.jarlens.model.Class
import com.jarlens.model.Method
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
import java.time.LocalDateTime

/**
 * Builds comprehensive LLM-optimized analysis reports.
 */
@Suppress("TooManyFunctions", "MaxLineLength")
class LlmReportBuilder {

    /**
     * Build complete LLM analysis report from analysis result.
     */
    fun build(
        result: AnalysisResult.Success,
        jarName: String
    ): LlmAnalysisReport {
        // Calculate derived metrics
        val summary = JarSummaryCalculator.calculate(result, jarName)
        val health = HealthScoreCalculator.calculate(summary, result)

        // Detect violations
        val violations = ViolationDetector().detectAll(result, summary)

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
    private fun gradeFromScore(score: Int): String = when {
        score >= EXCELLENT_THRESHOLD -> "Excellent"
        score >= GOOD_THRESHOLD -> "Good"
        score >= ACCEPTABLE_THRESHOLD -> "Acceptable"
        else -> "Poor"
    }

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
            val pkgMetrics = result.packageMetrics[pkg.name]
            val packageViolations = violationsByPackage[pkg.name] ?: emptyList()
            PackageReport(
                name = pkg.name,
                metrics = buildPackageMetrics(pkg, pkgMetrics),
                violations = packageViolations,
                classes = pkg.classes.map { clazz ->
                    buildClassReport(pkg.name, clazz, packageViolations)
                }
            )
        }
    }

    private fun buildPackageMetrics(
        pkg: com.jarlens.model.Package,
        pkgMetrics: com.jarlens.model.PackageLevelMetrics?
    ): PackageMetrics {
        val classes = pkg.classes
        return PackageMetrics(
            classCount = classes.size,
            publicClassCount = pkg.publicClassCount,
            afferentCoupling = pkgMetrics?.afferentCoupling ?: 0,
            efferentCoupling = pkgMetrics?.efferentCoupling ?: 0,
            instability = pkgMetrics?.instability?.takeIf { !it.isNaN() },
            internalDependencies = pkgMetrics?.internalDependencies ?: 0,
            relationalCohesion = pkgMetrics?.relationalCohesion ?: 0.0,
            abstractness = pkgMetrics?.abstractness ?: 0.0,
            distance = pkgMetrics?.distance?.takeIf { !it.isNaN() },
            dataClassShare = pkgMetrics?.dataClassShare?.takeIf { !it.isNaN() },
            averageClassWMC = classes.map { it.weightedMethodsPerClass }.average().takeIf { classes.isNotEmpty() } ?: 0.0,
            maxClassWMC = classes.maxOfOrNull { it.weightedMethodsPerClass } ?: 0,
            averageClassLCOM4 = classes.map { it.lackOfCohesionOfMethods4 }.average().takeIf { classes.isNotEmpty() } ?: 0.0,
            maxMethodComplexity = classes.flatMap { it.methods }.maxOfOrNull { it.cyclomaticComplexity } ?: 0,
            totalInstructionCount = classes.sumOf { it.totalInstructionCount },
            averageInstructionCount = classes.map { it.totalInstructionCount }.average().takeIf { classes.isNotEmpty() } ?: 0.0,
            maxInstructionCount = classes.maxOfOrNull { it.totalInstructionCount } ?: 0
        )
    }

    /**
     * Build class report with nested methods.
     */
    private fun buildClassReport(
        packageName: String,
        clazz: Class,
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
                wmc = clazz.weightedMethodsPerClass,
                lcom4 = clazz.lackOfCohesionOfMethods4,
                cbo = clazz.couplingBetweenObjects,
                rfc = clazz.responseForClass,
                methodCount = clazz.methods.size,
                publicMethodCount = clazz.publicMethodCount,
                afferentCoupling = clazz.afferentCoupling,
                efferentCoupling = clazz.efferentCoupling,
                internalCoupling = clazz.internalCoupling,
                instability = clazz.instability.takeIf { !it.isNaN() },
                tcc = clazz.tightClassCohesion.takeUnless { it.isNaN() },
                averageMethodComplexity = clazz.averageMethodComplexity,
                maxMethodComplexity = clazz.maxMethodComplexity,
                averageMethodParameterCount = clazz.averageMethodParameterCount,
                maxMethodParameterCount = clazz.maxMethodParameterCount,
                totalInstructionCount = clazz.totalInstructionCount,
                dit = clazz.depthOfInheritance,
                noc = clazz.numberOfChildren,
                maxMethodStack = clazz.maxMethodStack,
                maxMethodLocals = clazz.maxMethodLocals,
                constructorCount = clazz.constructorCount,
                getterCount = clazz.getterCount,
                setterCount = clazz.setterCount,
                factoryCount = clazz.factoryCount,
                delegateCount = clazz.delegateCount,
                accessorRatio = clazz.accessorRatio.takeUnless { it.isNaN() },
                delegationRatio = clazz.delegationRatio.takeUnless { it.isNaN() },
                atfd = clazz.atfd,
                atfdClasses = clazz.atfdClasses,
                generatedMethodCount = clazz.generatedMethodCount,
                atfdResolved = clazz.atfdResolved,
                atfdClassesResolved = clazz.atfdClassesResolved
            ),
            violations = classViolations,
            methods = clazz.methods.map { method ->
                buildMethodReport(packageName, clazz, method, classViolations)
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
                cyclomaticComplexity = method.cyclomaticComplexity,
                instructionCount = method.instructionCount,
                parameterCount = method.parameterCount,
                loopCount = method.loopCount,
                maxLoopNestingDepth = method.maxLoopNestingDepth,
                switchCaseCount = method.switchCaseCount,
                maxStack = method.maxStack,
                maxLocals = method.maxLocals,
                fanIn = method.fanIn,
                fanOut = method.fanOut,
                distinctCalledClasses = method.distinctCalledClasses,
                atfd = method.atfd,
                atfdResolved = method.atfdResolved,
                couplingFactor = if (method.couplingFactor.isNaN()) null else method.couplingFactor
            ),
            violations = methodViolations
        )
    }

    /**
     * Determine class type from flags.
     */
    private fun determineClassType(clazz: Class): ClassType = when {
        clazz.isInterface -> ClassType.INTERFACE
        clazz.isAbstract -> ClassType.ABSTRACT_CLASS
        clazz.isEnum -> ClassType.ENUM
        else -> ClassType.CLASS
    }

    /**
     * Build dependency graph.
     */
    private fun buildDependencyGraph(result: AnalysisResult.Success): DependencyGraph {
        // Package dependencies (from result.packageDependencies)
        val packageDeps = result.packageDependencies.map { dep ->
            DependencyEdge(
                from = dep.from,
                to = dep.to,
                type = "internal"
            )
        }

        // Class dependencies (from class outgoing dependencies)
        val classDeps = result.packages.flatMap { pkg ->
            pkg.classes.flatMap { clazz ->
                clazz.outgoingDependencies.map { dep ->
                    DependencyEdge(
                        from = clazz.name,
                        to = dep.to,
                        type = if (isInternalDependency(result, dep.to)) "internal" else "external"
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
    private fun determineCycleSeverity(cycleSize: Int): Severity = when {
        cycleSize >= LARGE_CYCLE_THRESHOLD -> Severity.HIGH
        cycleSize >= MEDIUM_CYCLE_THRESHOLD -> Severity.MEDIUM
        else -> Severity.LOW
    }

    /**
     * Extract version from JAR name (e.g., "app-1.0.0.jar" -> "1.0.0").
     */
    private fun extractVersion(jarName: String): String? {
        val versionPattern = Regex("""(\d+\.\d+(?:\.\d+)?)""")
        return versionPattern.find(jarName)?.value
    }

    companion object {
        private const val EXCELLENT_THRESHOLD = 90
        private const val GOOD_THRESHOLD = 70
        private const val ACCEPTABLE_THRESHOLD = 50
        private const val LARGE_CYCLE_THRESHOLD = 5
        private const val MEDIUM_CYCLE_THRESHOLD = 3
    }
}
