package com.github.chriskn.jarlens.export.html.dsm

import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.PackageDependency
import com.github.chriskn.jarlens.model.graph.CodeGraph
import com.github.chriskn.jarlens.model.metrics.MetricValues

/**
 * Builds Dependency Structure Matrix (DSM) data from package analysis results.
 */
class DsmDataBuilder {

    companion object {
        /** Maximum number of class-level dependencies to include in tooltips */
        private const val MAX_TOOLTIP_DEPS = 5
    }

    /**
     * Build a package-level DSM with the given ordering.
     *
     * @param packages All packages in the analysis
     * @param packageDeps Package-to-package dependencies
     * @param packageMetrics Metrics for each package
     * @param ordering List of package names defining row/column order
     * @param cycleDeps Set of dependencies that are part of cycles (optional)
     * @return Complete DSM data structure
     */
    @Suppress("LongParameterList") // the inputs of one DSM
    fun buildPackageDsm(
        packages: List<Package>,
        packageDeps: List<PackageDependency>,
        packageMetrics: Map<String, MetricValues>,
        ordering: List<String>,
        cycleDeps: Set<Pair<String, String>> = emptySet(),
        graph: CodeGraph
    ): DsmData {
        // Create lookup maps for efficiency
        val packageMap = packages.associateBy { it.name }
        val depMap = buildDependencyMap(packageDeps)

        // Build elements in specified order
        val elements = ordering.mapNotNull { name ->
            val pkg = packageMap[name] ?: return@mapNotNull null
            val metrics = packageMetrics[name]

            DsmElement(
                id = name,
                label = name,
                size = pkg.classes.size, // Number of classes in package
                metrics = metrics?.toDsmMetrics()
            )
        }

        // Build NxN matrix
        val matrix = elements.mapIndexed { rowIdx, rowElement ->
            elements.mapIndexed { colIdx, colElement ->
                when {
                    // Diagonal: show internal coupling
                    rowIdx == colIdx -> DsmCell(
                        value = rowElement.size,
                        type = CellType.SELF,
                        fromElement = rowElement.id,
                        toElement = colElement.id
                    )

                    // Off-diagonal: check for dependencies
                    else -> {
                        val depCount = depMap[rowElement.id to colElement.id] ?: 0
                        val cellType = when {
                            depCount == 0 -> CellType.NONE
                            rowIdx < colIdx -> CellType.FORWARD
                            // Check if this backward dependency is part of a cycle
                            cycleDeps.contains(rowElement.id to colElement.id) -> CellType.CYCLE
                            else -> CellType.BACKWARD
                        }

                        // Get class-level dependencies for non-empty cells
                        val classDeps = if (depCount > 0) {
                            getClassDependencies(rowElement.id, colElement.id, packageMap, graph)
                        } else {
                            null
                        }

                        DsmCell(
                            value = depCount,
                            type = cellType,
                            fromElement = rowElement.id,
                            toElement = colElement.id,
                            classDependencies = classDeps
                        )
                    }
                }
            }
        }

        return DsmData(elements = elements, matrix = matrix)
    }

    /**
     * Build map of (from, to) -> dependency count for O(1) lookup.
     */
    private fun buildDependencyMap(
        packageDeps: List<PackageDependency>
    ): Map<Pair<String, String>, Int> {
        return packageDeps.associate { dep ->
            (dep.from to dep.to) to dep.classCount
        }
    }

    /**
     * Extract class-level dependencies between two packages.
     * Returns the top dependencies sorted by count (descending).
     *
     * @param fromPkg Package name (source)
     * @param toPkg Package name (target)
     * @param packageMap Map of package name to Package object
     * @return List of class-level dependencies, limited to top 5 by count
     */
    @Suppress("ReturnCount")
    private fun getClassDependencies(
        fromPkg: String,
        toPkg: String,
        packageMap: Map<String, Package>,
        graph: CodeGraph
    ): List<ClassDependency> {
        val fromPackage = packageMap[fromPkg] ?: return emptyList()

        // Aggregate class-level dependencies
        val depMap = mutableMapOf<Pair<String, String>, Int>()

        fromPackage.classes.forEach { fromClass ->
            graph.dependenciesOf(fromClass.name).keys.forEach { to ->
                // Check if dependency target is in the target package
                if (to.startsWith("$toPkg.") || to == toPkg) {
                    val key = fromClass.name to to
                    depMap[key] = depMap.getOrDefault(key, 0) + 1
                }
            }
        }

        // Convert to ClassDependency list, sorted by count (descending), limit to top 5
        return depMap.map { (pair, count) ->
            ClassDependency(from = pair.first, to = pair.second, count = count)
        }.sortedByDescending { it.count }.take(MAX_TOOLTIP_DEPS)
    }
}
