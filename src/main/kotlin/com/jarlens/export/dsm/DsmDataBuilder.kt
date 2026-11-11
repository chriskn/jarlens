package com.jarlens.export.dsm

import com.jarlens.model.Package
import com.jarlens.model.PackageDependency
import com.jarlens.model.PackageLevelMetrics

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
    fun buildPackageDsm(
        packages: List<Package>,
        packageDeps: List<PackageDependency>,
        packageMetrics: Map<String, PackageLevelMetrics>,
        ordering: List<String>,
        cycleDeps: Set<Pair<String, String>> = emptySet()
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
                            getClassDependencies(rowElement.id, colElement.id, packageMap)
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
     * Build a class-level DSM showing dependencies between classes in two packages.
     * Used for drill-down from package-level DSM.
     *
     * @param fromPackage Source package
     * @param toPackage Target package
     * @param orderingType Type of ordering: "alphabetical", "topological"
     * @return Class-level DSM data
     */
    fun buildClassDsm(
        fromPackage: Package,
        toPackage: Package,
        @Suppress("UNUSED_PARAMETER") orderingType: String = "alphabetical"
    ): DsmData {
        // Collect all classes from both packages
        val allClasses = fromPackage.classes + toPackage.classes

        // Detect cycles at class level using Tarjan's algorithm
        val cycleDeps = detectClassCycles(allClasses)

        // Determine ordering based on type
        // Note: topological ordering removed - ClassDsmSorter was never implemented
        val orderedClassNames = allClasses.map { it.name }.sorted()

        // Build class map for lookup
        val classMap = allClasses.associateBy { it.name }

        // Build elements
        val elements = orderedClassNames.mapNotNull { className ->
            val cls = classMap[className] ?: return@mapNotNull null
            DsmElement(
                id = className,
                label = className.split('.').last(), // Short name
                size = cls.internalCoupling, // Internal coupling
                metrics = null // No class-level metrics yet
            )
        }

        // Build matrix
        val matrix = elements.mapIndexed { rowIdx, rowElement ->
            elements.mapIndexed { colIdx, colElement ->
                when {
                    rowIdx == colIdx -> DsmCell(
                        value = rowElement.size,
                        type = CellType.SELF,
                        fromElement = rowElement.id,
                        toElement = colElement.id
                    )
                    else -> {
                        val fromClass = classMap.getValue(rowElement.id)
                        val depCount = fromClass.outgoingDependencies.count { it.to == colElement.id }

                        val cellType = when {
                            depCount == 0 -> CellType.NONE
                            rowIdx < colIdx -> CellType.FORWARD
                            // Check if this backward dependency is part of a cycle
                            cycleDeps.contains(rowElement.id to colElement.id) -> CellType.CYCLE
                            else -> CellType.BACKWARD
                        }

                        DsmCell(
                            value = depCount,
                            type = cellType,
                            fromElement = rowElement.id,
                            toElement = colElement.id
                        )
                    }
                }
            }
        }

        return DsmData(elements = elements, matrix = matrix)
    }

    /**
     * Detect cycles in class dependencies using Tarjan's SCC algorithm.
     * Returns a set of all dependency pairs that are part of cycles.
     */
    @Suppress("UNUSED_PARAMETER")
    private fun detectClassCycles(classes: List<com.jarlens.model.Class>): Set<Pair<String, String>> {
        // Note: Class-level cycle detection stubbed out - ClassDsmSorter was never implemented
        // This function is unused (buildClassDsm is never called - JavaScript buildClassDsmData is used instead)
        // Return empty set to satisfy type signature
        return emptySet()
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
        packageMap: Map<String, Package>
    ): List<ClassDependency> {
        val fromPackage = packageMap[fromPkg] ?: return emptyList()

        // Aggregate class-level dependencies
        val depMap = mutableMapOf<Pair<String, String>, Int>()

        fromPackage.classes.forEach { fromClass ->
            fromClass.outgoingDependencies.forEach { dep ->
                // Check if dependency target is in the target package
                if (dep.to.startsWith("$toPkg.") || dep.to == toPkg) {
                    val key = fromClass.name to dep.to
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
