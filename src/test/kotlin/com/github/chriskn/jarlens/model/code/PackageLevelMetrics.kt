package com.github.chriskn.jarlens.model.code

/**
 * The package values a test states by hand (Ca, Ce, instability, ...): the description of what the Metrics stage would
 * calculate. `anAnalysisResult` turns it into package values; a result shows them again through
 * `AnalysisResult.Success.packageMetrics` (testdata). It was the model type of the same name until 18-04 step 4c.
 */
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
