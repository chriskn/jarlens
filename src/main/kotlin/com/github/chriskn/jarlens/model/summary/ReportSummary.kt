package com.github.chriskn.jarlens.model.summary

import com.github.chriskn.jarlens.model.findings.Severity
import com.github.chriskn.jarlens.model.findings.ViolationType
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
    val cycleHubs: List<CycleHub>,
    val zoneOfPain: List<ZoneOfPainPackage>,
    val mostDependent: List<MostDependentPackage>,
    val skipped: SkippedInTopLists,
    val dominantMethod: List<ReviewCandidate> = emptyList(),
    val broadClasses: List<ReviewCandidate> = emptyList(),
    val complexAndWidelyUsed: List<ComplexAndWidelyUsedClass> = emptyList(),
    val listDefinitions: List<ListDefinition> = emptyList(),
    val reviewCandidateCounts: ReviewCandidateCounts = ReviewCandidateCounts(0, 0, 0),
    val distributions: Distributions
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
            ViolationCounts(0, emptyMap(), emptyMap(), emptyMap()),
            ClassCounts(emptyMap(), 0, 0),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            SkippedInTopLists(0),
            distributions = Distributions.PENDING
        )
    }
}

/** How many suppressed methods the top list passed over to fill its entries. */
data class SkippedInTopLists(val topMethods: Int)

/** Where the numbers come from: the JAR, the tool, the limits and the options of the run, and what was left out. */
data class Provenance(
    val jarName: String,
    val jarlensVersion: String,
    val analysisDate: LocalDateTime,
    val thresholds: List<ThresholdEntry>,
    val options: RunOptions,
    val dataQuality: DataQuality,
    /** The package every package of the JAR lies in (at least one segment, never a package itself), or empty. */
    val rootPackage: String = ""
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

/**
 * The violations by type and by severity; every type and severity is present, also with 0. [afterFilterByType] counts
 * the violations of each type that are not suppressed (a finding, not expected for the kind of class).
 */
data class ViolationCounts(
    val total: Int,
    val byType: Map<ViolationType, Int>,
    val bySeverity: Map<Severity, Int>,
    val afterFilterByType: Map<ViolationType, Int>,
    /** The most severe severity of each type that has a violation; a type without one is absent. */
    val worstSeverityByType: Map<ViolationType, Severity> = emptyMap()
)

/** The classes by kind (only kinds that occur, in the order of the kinds), and the framework and generated counts. */
data class ClassCounts(
    val byKind: Map<String, Int>,
    val frameworkInstantiated: Int,
    val generatedMethods: Int
)

/** A method of the top by cyclomatic complexity; [className] is the key that joins it to classes.csv. */
data class TopMethod(
    val className: String,
    val methodName: String,
    val descriptor: String,
    val firstLine: Int?, // null without debug info
    val kind: String, // the kind of the class (Class, Interface, DataClass, ...)
    val cyclomaticComplexity: Int,
    val instructions: Int,
    val declaringClass: String // the class the method was compiled into: tells merged methods apart
)

/** How a top list is ordered and what it leaves out, as text; [list] is the title of its section in the summary. */
data class ListDefinition(val list: String, val order: String, val filter: String)

/**
 * How many classes are in each of the two lists (dominant method, broad) before they are cut to `top` rows, and how
 * many classes the flat switch filter dropped: they have a method of the complexity of a dominant method but neither
 * pass the filter nor are broad (flat switches such as a table of names), so the lists stay explainable.
 */
data class ReviewCandidateCounts(
    val dominantMethod: Int,
    val broad: Int,
    val droppedAsFlatSwitch: Int
)

/** The most complex method of a review candidate. */
data class CandidateMethod(
    val name: String,
    val descriptor: String,
    val cyclomaticComplexity: Int,
    val firstLine: Int?, // null without debug info
    val maxLocals: Int,
    val declaringClass: String // the class the method was compiled into: tells merged methods apart
)

/**
 * A class that deserves a human look: a pre-selection, not a verdict. It is in the list of the dominant methods, of the
 * broad classes, or of both. [reasons] are the metrics that fired for the list (`maxCc=34`), [impact] what ordered the
 * dominant methods: the complexity of the top method weighted by the number of classes that use the class.
 * [className] is the key that joins it to classes.csv.
 */
data class ReviewCandidate(
    val className: String,
    val packageName: String,
    val kind: String,
    val reasons: List<String>,
    val topMethod: CandidateMethod,
    val afferent: Int,
    val cbo: Int,
    val lcom4: Int,
    val frameworkInstantiated: List<String>,
    val impact: Int,
    val wmc: Int // what ordered the broad classes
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

/**
 * A class that is both complex and much used, ranked by [impact]: WMC x (1 + Ca), doubled for a class in a class
 * tangle ([inTangle]).
 */
data class ComplexAndWidelyUsedClass(
    val className: String,
    val kind: String,
    val wmc: Int,
    val afferent: Int,
    val inTangle: Boolean,
    val impact: Long
)

/** A package of the most dependent: the packages with the most outgoing dependencies, shown with their cycles. */
data class MostDependentPackage(
    val packageName: String,
    val efferent: Int,
    val cycles: Int,
    val afferent: Int,
    val classes: Int
)
