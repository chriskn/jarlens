package com.github.chriskn.jarlens.export.html.dsm

import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.metrics.MetricValues
import kotlinx.serialization.Serializable

/**
 * Represents a complete Dependency Structure Matrix with elements and dependency matrix.
 */
@Serializable
data class DsmData(
    val elements: List<DsmElement>,
    val matrix: List<List<DsmCell>>
)

/**
 * Represents a single element (row/column) in the DSM.
 * For package-level DSM, this is a package.
 */
@Serializable
data class DsmElement(
    val id: String, // Fully qualified name (e.g., "com.github.chriskn.jarlens.export")
    val label: String, // Display name (e.g., "com.github.chriskn.jarlens.export" or shortened)
    val size: Int, // Number of classes in package (for diagonal display)
    val metrics: DsmElementMetrics? // Package metrics for tooltip
)

/**
 * Metrics for a DSM element (package).
 * Nullable Double fields handle NaN values (converted to null for JSON compatibility).
 */
@Serializable
data class DsmElementMetrics(
    val ca: Int,
    val ce: Int,
    val instability: Double?,
    val abstractness: Double?,
    val distance: Double?
)

/**
 * Represents a single cell in the DSM matrix.
 */
@Serializable
data class DsmCell(
    val value: Int, // Dependency count (0 = no dependency)
    val type: CellType, // Cell classification
    val fromElement: String, // Row element ID
    val toElement: String, // Column element ID
    val classDependencies: List<ClassDependency>? = null // Class-level details for tooltips/drill-down
)

/**
 * Represents a class-level dependency between two specific classes.
 * Used in cell tooltips and class-level drill-down.
 */
@Serializable
data class ClassDependency(
    val from: String, // Fully qualified class name
    val to: String, // Fully qualified class name
    val count: Int // Number of dependencies between these classes
)

/**
 * Classification of DSM cells based on position and dependencies.
 */
@Serializable
enum class CellType {
    SELF, // Diagonal cell (element depends on itself)
    FORWARD, // Above diagonal (row < col) - good dependency direction
    BACKWARD, // Below diagonal (row > col) - feedback dependency - problematic
    CYCLE, // Below diagonal AND part of circular dependency - very problematic!
    NONE // No dependency exists
}

/**
 * Extension to convert the package values to DsmElementMetrics.
 * Converts NaN to null for JSON compatibility (NaN is not valid JSON).
 */
fun MetricValues.toDsmMetrics() = DsmElementMetrics(
    ca = int(MetricMetadata.AFFERENT_COUPLING_PKG),
    ce = int(MetricMetadata.EFFERENT_COUPLING_PKG),
    instability = this[MetricMetadata.INSTABILITY_PKG].takeUnless { it.isNaN() },
    abstractness = this[MetricMetadata.ABSTRACTNESS].takeUnless { it.isNaN() },
    distance = this[MetricMetadata.DISTANCE].takeUnless { it.isNaN() }
)
