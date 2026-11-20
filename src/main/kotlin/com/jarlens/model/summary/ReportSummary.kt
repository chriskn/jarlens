package com.jarlens.model.summary

import com.jarlens.model.findings.Severity
import com.jarlens.model.findings.ViolationType
import java.time.LocalDateTime

/**
 * What the reports say about an analysis as a whole, next to the JAR summary and the health scores: where the numbers
 * come from, how many violations there are, what kind the classes are, and the worst of methods, classes and
 * packages. Calculated once in the pipeline; the writers only read it.
 */
data class ReportSummary(
    val provenance: Provenance,
    val violations: ViolationCounts,
    val classes: ClassCounts,
    val topMethods: List<TopMethod>,
    val largestClasses: List<LargestClass>,
    val cycleHubs: List<CycleHub>,
    val zoneOfPain: List<ZoneOfPainPackage>,
    val mostDependent: List<MostDependentPackage>
) {
    companion object {
        /** The summary before it is calculated, for the result the calculator itself reads. */
        val PENDING = ReportSummary(
            Provenance(
                "",
                "",
                LocalDateTime.MIN,
                emptyList(),
                RunOptions(false, emptyList(), emptyList(), null, null, 0),
                DataQuality(0, emptyList())
            ),
            ViolationCounts(0, emptyMap(), emptyMap()),
            ClassCounts(emptyMap(), 0, 0),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList()
        )
    }
}

/** Where the numbers come from: the JAR, the tool, the limits and the options of the run, and what was left out. */
data class Provenance(
    val jarName: String,
    val jarlensVersion: String,
    val analysisDate: LocalDateTime,
    val thresholds: List<ThresholdEntry>,
    val options: RunOptions,
    val dataQuality: DataQuality
)

/** The acceptable range of one metric, as text such as `<= 100`. */
data class ThresholdEntry(val id: String, val acceptable: String)

/** The options of the run that change the numbers (or the length of the lists in the summary). */
data class RunOptions(
    val mergeNested: Boolean,
    val excludePackages: List<String>,
    val excludeClasses: List<String>,
    val frameworkAnnotationsFile: String?,
    val thresholdsFile: String?,
    val top: Int
)

/** What did not make it into the analysis: classes removed by the exclusions, and unparseable class files. */
data class DataQuality(val excludedClasses: Int, val warnings: List<String>) {
    val skippedClasses: Int get() = warnings.size
}

/** The violations by type and by severity; every type and severity is present, also with 0. */
data class ViolationCounts(
    val total: Int,
    val byType: Map<ViolationType, Int>,
    val bySeverity: Map<Severity, Int>
)

/** The classes by kind (only kinds that occur, in the order of the kinds), and the framework and generated counts. */
data class ClassCounts(
    val byKind: Map<String, Int>,
    val frameworkInstantiated: Int,
    val generatedMethods: Int
)

/** A method of the top by cyclomatic complexity. */
data class TopMethod(
    val className: String,
    val methodName: String,
    val descriptor: String,
    val cyclomaticComplexity: Int,
    val instructions: Int
)

/** A class of the top by WMC. */
data class LargestClass(
    val className: String,
    val kind: String,
    val wmc: Int,
    val cbo: Int,
    val lcom4: Int
)

/** A package of the cycle hubs: the packages in the most package cycles. */
data class CycleHub(
    val packageName: String,
    val cycles: Int,
    val afferent: Int,
    val efferent: Int,
    val classes: Int
)

/**
 * A package of the zone of pain: stable and concrete, so a change is expensive. Ranked by distance from the main
 * sequence weighted by Ca.
 */
data class ZoneOfPainPackage(
    val packageName: String,
    val distance: Double,
    val afferent: Int,
    val instability: Double,
    val abstractness: Double,
    val classes: Int
)

/** A package of the most dependent: the packages with the most outgoing dependencies, shown with their cycles. */
data class MostDependentPackage(
    val packageName: String,
    val efferent: Int,
    val cycles: Int,
    val afferent: Int,
    val classes: Int
)
