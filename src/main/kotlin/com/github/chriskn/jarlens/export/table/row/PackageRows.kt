package com.github.chriskn.jarlens.export.table.row

import com.github.chriskn.jarlens.analysis.AnalysisResult.Success
import com.github.chriskn.jarlens.model.metrics.MetricMetadata

/**
 * One row per package for the tabular exports (packages.csv and the Excel "Packages" sheet).
 * Defines columns and values once, so both formats stay identical.
 */
internal object PackageRows {
    // Column header -> description. Descriptions go to metrics-legend.csv, not into the data files,
    // so packages.csv and classes.csv stay machine-readable (header row + data rows only).
    val COLUMNS: List<Pair<String, String>> = listOf(
        "Package" to "Fully qualified package name",
        MetricMetadata.CLASS_COUNT.column(),
        MetricMetadata.PUBLIC_CLASS_COUNT.column(),
        "Protected Classes" to "Number of protected classes",
        "Package-Private Classes" to "Number of package-private classes",
        "Private Classes" to "Number of private classes",
        MetricMetadata.INTERNAL_DEPENDENCIES.column(),
        MetricMetadata.RELATIONAL_COHESION.column(),
        MetricMetadata.AVG_CLASS_WMC.column(),
        MetricMetadata.MAX_CLASS_WMC.column(),
        MetricMetadata.AVG_LCOM4.column(),
        MetricMetadata.MAX_METHOD_CC_PKG.column(),
        MetricMetadata.TOTAL_INSTRUCTION_COUNT_PKG.column(),
        MetricMetadata.AVG_INSTRUCTION_COUNT_PKG.column(),
        MetricMetadata.MAX_INSTRUCTION_COUNT_PKG.column(),
        MetricMetadata.AFFERENT_COUPLING_PKG.column(),
        MetricMetadata.EFFERENT_COUPLING_PKG.column(),
        MetricMetadata.TOTAL_COUPLING_PKG.column(),
        MetricMetadata.INSTABILITY_PKG.column(),
        MetricMetadata.ABSTRACTNESS.column(),
        MetricMetadata.DISTANCE.column(),
        MetricMetadata.PKG_CYCLE_COUNT.csvHeader to
            "Number of package-level dependency cycles this package participates in " +
            "(listed in package-cycles.txt). Zero is ideal.",
        MetricMetadata.DATA_CLASS_SHARE.column(),
        VIOLATIONS_COLUMN,
        HOTSPOT_COUNT_COLUMN,
        HOTSPOT_LISTS_COLUMN,
        COMPONENT_COLUMN
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    /**
     * All packages of the result, in order; values in [COLUMNS] order: Int, String, or Double for the ratios (NaN
     * when undefined).
     */
    fun rows(result: Success): List<List<Any>> {
        val violations = result.violations.placeCounts
        val hotspots = HotspotMembership.of(result)
        return result.packages.map { pkg ->
            val values = result.valuesOf(pkg)
            listOf(
                pkg.name,
                values.int(MetricMetadata.CLASS_COUNT),
                values.int(MetricMetadata.PUBLIC_CLASS_COUNT),
                values.int(MetricMetadata.PROTECTED_CLASS_COUNT),
                values.int(MetricMetadata.PACKAGE_PRIVATE_CLASS_COUNT),
                values.int(MetricMetadata.PRIVATE_CLASS_COUNT),
                values.int(MetricMetadata.INTERNAL_DEPENDENCIES),
                values[MetricMetadata.RELATIONAL_COHESION],
                values[MetricMetadata.AVG_CLASS_WMC],
                values.int(MetricMetadata.MAX_CLASS_WMC),
                values[MetricMetadata.AVG_LCOM4],
                values.int(MetricMetadata.MAX_METHOD_CC_PKG),
                values.int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_PKG),
                values[MetricMetadata.AVG_INSTRUCTION_COUNT_PKG],
                values.int(MetricMetadata.MAX_INSTRUCTION_COUNT_PKG),
                values.int(MetricMetadata.AFFERENT_COUPLING_PKG),
                values.int(MetricMetadata.EFFERENT_COUPLING_PKG),
                values.int(MetricMetadata.TOTAL_COUPLING_PKG),
                values[MetricMetadata.INSTABILITY_PKG],
                values[MetricMetadata.ABSTRACTNESS],
                values[MetricMetadata.DISTANCE],
                values.int(MetricMetadata.PKG_CYCLE_COUNT),
                values[MetricMetadata.DATA_CLASS_SHARE],
                violations.ofPackage(pkg.name),
                hotspots.ofPackage(pkg.name).size,
                hotspots.ofPackage(pkg.name).joinToString(";"),
                result.cycleComponents.packageComponent(pkg.name)
            )
        }
    }
}

private fun MetricMetadata.column(): Pair<String, String> = csvHeader to description
