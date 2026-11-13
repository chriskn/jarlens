package com.jarlens.analyzer

import com.jarlens.filter.ExclusionFilter
import com.jarlens.model.AnalysisResult
import com.jarlens.model.ClassKind
import com.jarlens.model.Package
import com.jarlens.model.PackageDependency
import com.jarlens.model.PackageLevelMetrics
import com.jarlens.parser.BytecodeParser
import com.jarlens.parser.FrameworkAnnotations
import com.jarlens.parser.ParseResult

class PackageAnalyzer(
    private val mergeNested: Boolean = false,
    private val exclusionFilter: ExclusionFilter = ExclusionFilter.NONE,
    private val frameworkAnnotations: FrameworkAnnotations = FrameworkAnnotations.DEFAULT,
    private val parser: BytecodeParser = BytecodeParser(
        mergeNested = mergeNested,
        exclusionFilter = exclusionFilter,
        frameworkAnnotations = frameworkAnnotations
    ),
    private val cycleDetector: CycleDetector = CycleDetector()
) {
    /**
     * Analyze a JAR file for package-level metrics and circular dependencies.
     */
    fun analyze(jarPath: String): AnalysisResult {
        // Step 1: Parse JAR with BytecodeParser
        val parseResult = parser.parseJar(jarPath)
        if (parseResult is ParseResult.Failure) {
            return AnalysisResult.Failure(parseResult.error)
        }
        val packages = (parseResult as ParseResult.Success).packages
        val parseWarnings = parseResult.warnings

        // Step 2: Aggregate class dependencies to package dependencies
        val packageDependencies = aggregatePackageDependencies(packages)

        // Step 3: Detect package-level cycles
        val cycles = cycleDetector.detectCycles(packageDependencies)

        // Step 4: Detect class-level cycles
        val classCycles = detectClassCycles(packages)

        // Step 5: Calculate correct package-level coupling metrics
        val packageMetrics = calculatePackageLevelMetrics(packages, packageDependencies)

        // Step 6: Return result with corrected package metrics and both cycle types
        return AnalysisResult.Success(
            packages,
            packageDependencies,
            cycles,
            classCycles,
            packageMetrics,
            warnings = parseWarnings
        )
    }

    @Suppress("NestedBlockDepth") // Complex aggregation logic
    private fun aggregatePackageDependencies(packages: List<Package>): List<PackageDependency> {
        // Map from (sourcePackage, targetPackage) -> count of class-level dependencies
        val dependencyCounts = mutableMapOf<Pair<String, String>, Int>()

        packages.forEach { pkg ->
            pkg.classes.forEach { cls ->
                val sourcePackage = packageOf(cls.name)

                cls.outgoingDependencies.forEach { dep ->
                    val targetPackage = packageOf(dep.to)

                    // Only count inter-package dependencies (exclude intra-package)
                    if (sourcePackage != targetPackage && targetPackage.isNotEmpty()) {
                        val key = sourcePackage to targetPackage
                        dependencyCounts[key] = (dependencyCounts[key] ?: 0) + 1
                    }
                }
            }
        }

        return dependencyCounts.map { (key, count) ->
            PackageDependency(from = key.first, to = key.second, classCount = count)
        }
    }

    private fun calculatePackageLevelMetrics(
        packages: List<Package>,
        packageDependencies: List<PackageDependency>
    ): Map<String, PackageLevelMetrics> {
        val metrics = mutableMapOf<String, PackageLevelMetrics>()

        // Build map of package -> afferent coupling (sum of class dependencies coming in)
        val afferentMap = mutableMapOf<String, Int>()
        packageDependencies.forEach { dep ->
            afferentMap[dep.to] = (afferentMap[dep.to] ?: 0) + dep.classCount
        }

        // Build map of package -> efferent coupling (sum of class dependencies going out)
        val efferentMap = mutableMapOf<String, Int>()
        packageDependencies.forEach { dep ->
            efferentMap[dep.from] = (efferentMap[dep.from] ?: 0) + dep.classCount
        }

        // Calculate metrics for each package
        packages.forEach { pkg ->
            val packageName = pkg.name

            val ca = afferentMap[packageName] ?: 0
            val ce = efferentMap[packageName] ?: 0
            val instability = if (ca + ce == 0) {
                Double.NaN
            } else {
                ce.toDouble() / (ca + ce)
            }

            // Calculate internal dependencies (intra-package)
            val internalDeps = calculateInternalDependencies(pkg)

            // Calculate relational cohesion: H = (R + 1) / N
            val classCount = pkg.classes.size
            val relationalCohesion = if (classCount > 0) {
                (internalDeps + 1).toDouble() / classCount
            } else {
                0.0
            }

            // Calculate abstractness: A = (Abstract Classes + Interfaces) / Total Classes
            val abstractCount = pkg.classes.count { it.isAbstract || it.isInterface }
            val abstractness = if (classCount > 0) {
                abstractCount.toDouble() / classCount
            } else {
                0.0
            }

            // Calculate distance from main sequence: D = |A + I - 1|
            val distance = if (instability.isNaN()) {
                Double.NaN
            } else {
                kotlin.math.abs(abstractness + instability - 1.0)
            }

            metrics[packageName] = PackageLevelMetrics(
                afferentCoupling = ca,
                efferentCoupling = ce,
                instability = instability,
                internalDependencies = internalDeps,
                relationalCohesion = relationalCohesion,
                abstractness = abstractness,
                distance = distance,
                dataClassShare = dataClassShare(pkg)
            )
        }

        return metrics
    }

    /**
     * Share of the package's classes that hold data: Kotlin data classes, records, and classes whose Accessor
     * Ratio is at least 0.5, each class once. Interfaces and abstract classes count in the denominator. NaN for
     * an empty package.
     */
    private fun dataClassShare(pkg: Package): Double {
        if (pkg.classes.isEmpty()) return Double.NaN
        val dataClasses = pkg.classes.count { cls ->
            cls.kind == ClassKind.DATA_CLASS || cls.kind == ClassKind.RECORD ||
                (!cls.accessorRatio.isNaN() && cls.accessorRatio >= DATA_ACCESSOR_RATIO)
        }
        return dataClasses.toDouble() / pkg.classes.size
    }

    /**
     * Calculate the number of internal dependency relationships within a package.
     * This counts dependencies between classes that are in the same package.
     */
    private fun calculateInternalDependencies(pkg: Package): Int {
        val classNamesInPackage = pkg.classes.map { it.name }.toSet()
        var internalDepCount = 0

        pkg.classes.forEach { cls ->
            cls.outgoingDependencies.forEach { dep ->
                if (dep.to in classNamesInPackage) {
                    internalDepCount++
                }
            }
        }

        return internalDepCount
    }

    /**
     * Detect class-level cycles across the entire codebase.
     * Converts class dependencies into a format suitable for CycleDetector.
     */
    @Suppress("NestedBlockDepth")
    private fun detectClassCycles(packages: List<Package>): List<List<String>> {
        // Build list of class-to-class dependencies
        val classDependencies = mutableListOf<PackageDependency>()

        packages.forEach { pkg ->
            pkg.classes.forEach { cls ->
                cls.outgoingDependencies.forEach { dep ->
                    // Include all class dependencies (both intra-package and inter-package)
                    if (dep.from != dep.to) { // Exclude self-dependencies
                        classDependencies.add(
                            PackageDependency(
                                from = dep.from,
                                to = dep.to,
                                classCount = 1
                            )
                        )
                    }
                }
            }
        }

        // Reuse CycleDetector for class-level cycles
        return cycleDetector.detectCycles(classDependencies)
    }

    private fun packageOf(className: String): String =
        className.substringBeforeLast('.', "")

    private companion object {
        const val DATA_ACCESSOR_RATIO = 0.5 // A class with at least half plain accessors holds data
    }
}
