package com.jarlens.model

sealed class AnalysisResult {
    data class Success(
        val packages: List<Package>,
        val packageDependencies: List<PackageDependency>,
        val cycles: List<List<String>>, // Each cycle is list of package names (package-level cycles)
        val classCycles: List<List<String>>, // Each cycle is list of class names (class-level cycles)
        val packageMetrics: Map<String, PackageLevelMetrics>, // Package name -> corrected metrics
        val warnings: List<String> = emptyList()
    ) : AnalysisResult()

    data class Failure(val error: String) : AnalysisResult()
}

data class PackageLevelMetrics(
    val afferentCoupling: Int, // Number of inter-package class dependencies coming into this package
    val efferentCoupling: Int, // Number of inter-package class dependencies going out of this package
    val instability: Double, // I = Ce / (Ca + Ce)
    val internalDependencies: Int, // Number of dependency relationships within the package (intra-package)
    val relationalCohesion: Double, // H = (R + 1) / N where R = internal dependencies, N = number of classes
    val abstractness: Double, // A = (Abstract Classes + Interfaces) / Total Classes
    val distance: Double, // D = |A + I - 1| - Distance from Main Sequence
    // Share of data classes (data class, record or Accessor Ratio >= 0.5); NaN for an empty package
    val dataClassShare: Double = Double.NaN
)
