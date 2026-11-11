package com.jarlens.model

data class Package(
    val name: String, // Package name (e.g., "com.example.service")
    val classes: List<Class>
) {
    /**
     * Afferent coupling: number of class-to-class dependencies from classes in other packages
     * into this package. Intra-package dependencies are not counted.
     * Same definition as [PackageLevelMetrics.afferentCoupling].
     */
    val afferentCoupling: Int
        get() = classes.sumOf { cls -> cls.incomingDependencies.count { packageOf(it.from) != name } }

    /**
     * Efferent coupling: number of class-to-class dependencies from this package to classes
     * in other packages. Intra-package dependencies are not counted.
     * Same definition as [PackageLevelMetrics.efferentCoupling].
     */
    val efferentCoupling: Int
        get() = classes.sumOf { cls -> cls.outgoingDependencies.count { packageOf(it.to) != name } }

    /** Instability: I = Ce / (Ca + Ce). Range 0.0 (stable) to 1.0 (unstable). NaN if no dependencies. */
    val instability: Double
        get() = if (afferentCoupling + efferentCoupling == 0) {
            Double.NaN
        } else {
            efferentCoupling.toDouble() / (afferentCoupling + efferentCoupling)
        }

    /**
     * Count of non-private classes (publicly accessible or package-visible).
     * Useful for measuring the exposed API surface of a package.
     */
    val nonPrivateClassCount: Int
        get() = classes.count { it.visibility != Visibility.PRIVATE }

    /**
     * Count of public classes.
     * Measures the package's exposed public API.
     */
    val publicClassCount: Int
        get() = classes.count { it.visibility == Visibility.PUBLIC }

    private fun packageOf(className: String): String = className.substringBeforeLast('.', "")
}
