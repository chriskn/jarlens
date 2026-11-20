package com.jarlens.export.llm

import com.jarlens.model.findings.Location
import com.jarlens.model.findings.MetricViolation
import com.jarlens.model.findings.Severity
import com.jarlens.model.findings.Violation
import com.jarlens.model.findings.ViolationCatalog
import com.jarlens.model.findings.ViolationCategory
import com.jarlens.model.findings.ViolationType
import kotlinx.serialization.Serializable

/** A violation as the LLM report shows it. */
@Serializable
data class ViolationDto(
    val id: String,
    val type: ViolationType,
    val severity: Severity,
    val category: ViolationCategory,
    val title: String,
    val description: String,
    val location: LocationDto,
    val metric: MetricViolationDto,
    val impact: String,
    val suggestion: String? = null,
    val relatedViolations: List<String> = emptyList()
)

@Serializable
data class LocationDto(
    val `package`: String,
    val `class`: String? = null,
    val method: String? = null,
    val descriptor: String? = null,
    val declaringClass: String? = null,
    val classKind: String? = null
)

@Serializable
data class MetricViolationDto(
    val name: String,
    val value: Double,
    val threshold: Double,
    val unit: String? = null
)

@Serializable
data class ViolationCatalogDto(
    val summary: ViolationSummaryDto,
    val byCategory: Map<String, List<ViolationDto>>,
    val byPackage: Map<String, List<ViolationDto>>,
    val topCritical: List<ViolationDto>
)

@Serializable
data class ViolationSummaryDto(
    val total: Int,
    val critical: Int,
    val high: Int,
    val medium: Int,
    val low: Int
)

fun Violation.toDto() = ViolationDto(
    id, type, severity, category, title, description, location.toDto(), metric.toDto(), impact, suggestion,
    relatedViolations
)

private fun Location.toDto() = LocationDto(`package`, `class`, method, descriptor, declaringClass, classKind)

private fun MetricViolation.toDto() = MetricViolationDto(name, value, threshold, unit)

fun ViolationCatalog.toDto() = ViolationCatalogDto(
    ViolationSummaryDto(summary.total, summary.critical, summary.high, summary.medium, summary.low),
    byCategory.mapValues { (_, v) -> v.map { it.toDto() } },
    byPackage.mapValues { (_, v) -> v.map { it.toDto() } },
    topCritical.map { it.toDto() }
)
