package com.github.chriskn.jarlens.analysis.summary

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.RunInfo
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.findings.Severity
import com.github.chriskn.jarlens.model.findings.Violation
import com.github.chriskn.jarlens.model.findings.ViolationType
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.summary.ClassCounts
import com.github.chriskn.jarlens.model.summary.CycleHub
import com.github.chriskn.jarlens.model.summary.DataQuality
import com.github.chriskn.jarlens.model.summary.LargestClass
import com.github.chriskn.jarlens.model.summary.ListDefinition
import com.github.chriskn.jarlens.model.summary.MostDependentPackage
import com.github.chriskn.jarlens.model.summary.Provenance
import com.github.chriskn.jarlens.model.summary.ReportSummary
import com.github.chriskn.jarlens.model.summary.RiskHotspot
import com.github.chriskn.jarlens.model.summary.RunOptions
import com.github.chriskn.jarlens.model.summary.SkippedInTopLists
import com.github.chriskn.jarlens.model.summary.ThresholdEntry
import com.github.chriskn.jarlens.model.summary.TopMethod
import com.github.chriskn.jarlens.model.summary.ViolationCounts
import com.github.chriskn.jarlens.model.summary.ZoneOfPainPackage
import com.github.chriskn.jarlens.model.thresholds.Condition
import com.github.chriskn.jarlens.model.thresholds.describe

/** Calculates the [ReportSummary]: provenance, counts and the worst methods, classes and packages. */
@Suppress("TooManyFunctions") // one small function per part of the summary
object ReportSummaryCalculator {

    /**
     * @param result the result with its violations; its `summary` gives the JAR and the date
     * @param info the tool version, the option files and the length of the top lists
     * @param options the options of the run that change the numbers
     * @param excludedClasses how many classes the exclusions removed
     */
    fun calculate(
        result: AnalysisResult.Success,
        info: RunInfo,
        options: RunOptions,
        excludedClasses: Int
    ): ReportSummary {
        val (methods, skippedMethods) = topMethods(result, info.top)
        val (classes, skippedClasses) = largestClasses(result, info.top)
        return ReportSummary(
            provenance = Provenance(
                jarName = result.summary.jarName,
                jarlensVersion = info.jarlensVersion,
                analysisDate = result.summary.analysisDate,
                thresholds = thresholdEntries(result),
                options = options,
                dataQuality = DataQuality(excludedClasses, result.warnings),
                rootPackage = rootPackage(result.packages.map { it.name })
            ),
            violations = violationCounts(result),
            classes = classCounts(result),
            topMethods = methods,
            largestClasses = classes,
            cycleHubs = cycleHubs(result, info.top),
            zoneOfPain = zoneOfPain(result, info.top),
            riskHotspots = riskHotspots(result, info.top),
            mostDependent = mostDependent(result, info.top),
            skipped = SkippedInTopLists(skippedMethods, skippedClasses),
            reviewCandidates = ReviewCandidateCalculator.calculate(result),
            listDefinitions = listDefinitions(result, info.top),
            reviewCandidateCounts = ReviewCandidateCalculator.counts(result),
            distributions = DistributionCalculator.calculate(result)
        )
    }

    /** The acceptable range of every metric that has one and the values of the suppression and review rules, by id. */
    private fun thresholdEntries(result: AnalysisResult.Success): List<ThresholdEntry> {
        val metrics = result.thresholds.ids.mapNotNull { id ->
            result.thresholds[id]?.acceptable?.let { ThresholdEntry(id, describe(it)) }
        }
        val rules = (
            result.thresholds.suppression.entries(::describe) + result.thresholds.reviewCandidates.entries(::describe) +
                result.thresholds.distributions.entries() + result.thresholds.summaryLists.entries()
            ).map { (id, text) -> ThresholdEntry(id, text) }
        return (metrics + rules).sortedBy { it.id }
    }

    private fun describe(condition: Condition): String = condition.describe()

    /**
     * The longest package path that all packages share, by whole segments. A package of the JAR is never the root
     * itself (a single package has its parent as root), so a shortened name always keeps something.
     */
    internal fun rootPackage(packages: List<String>): String {
        val paths = packages.filter { it.isNotEmpty() }.map { it.split('.') }
        val shortest = paths.minOfOrNull { it.size } ?: return ""
        val shared = (0 until shortest - 1).takeWhile { i -> paths.all { it[i] == paths.first()[i] } }.size
        return paths.first().take(shared).joinToString(".")
    }

    private fun violationCounts(result: AnalysisResult.Success): ViolationCounts {
        val all = result.violations.byCategory.values.flatten()
        return ViolationCounts(
            total = all.size,
            byType = ViolationType.entries.associateWith { type -> all.count { it.type == type } },
            bySeverity = Severity.entries.associateWith { severity -> all.count { it.severity == severity } },
            afterFilterByType = ViolationType.entries.associateWith { type ->
                all.count { it.type == type && it.suppressed == null }
            }
        )
    }

    private fun classCounts(result: AnalysisResult.Success): ClassCounts {
        val classes = result.packages.flatMap { it.classes }
        return ClassCounts(
            byKind = ClassKind.entries
                .map { kind -> kind.label to classes.count { it.kind == kind } }
                .filter { (_, count) -> count > 0 }
                .toMap(),
            frameworkInstantiated = classes.count { it.frameworkInstantiated.isNotEmpty() },
            generatedMethods = classes.sumOf { it.generatedMethodCount }
        )
    }

    private fun topMethods(result: AnalysisResult.Success, top: Int): Pair<List<TopMethod>, Int> {
        val suppressedMethods = suppressedViolations(result, ViolationType.HIGH_COMPLEXITY_METHOD)
            .map { Triple(it.location.`class`, it.location.method, it.location.descriptor) }.toSet()
        return result.packages.flatMap { it.classes }
            .flatMap { cls ->
                cls.methods.zip(result.methodValues.getValue(cls.name)) { method, values ->
                    TopMethod(
                        cls.name,
                        method.name,
                        method.descriptor,
                        method.firstLine,
                        cls.kind.label,
                        values.int(MetricMetadata.CYCLOMATIC_COMPLEXITY),
                        values.int(MetricMetadata.INSTRUCTION_COUNT),
                        cls.declaringClassOf(method)
                    )
                }
            }
            .sortedWith(
                compareByDescending<TopMethod> { it.cyclomaticComplexity }
                    .thenByDescending { it.instructions }
                    .thenBy { it.className }
                    .thenBy { it.methodName }
                    .thenBy { it.descriptor }
            )
            .let { sorted ->
                pick(sorted, top) { Triple(it.className, it.methodName, it.descriptor) in suppressedMethods }
            }
    }

    private fun largestClasses(result: AnalysisResult.Success, top: Int): Pair<List<LargestClass>, Int> {
        val suppressedClasses = suppressedViolations(
            result,
            ViolationType.GOD_CLASS
        ).mapNotNull { it.location.`class` }.toSet()
        return result.packages.flatMap { it.classes }
            .map { cls ->
                val values = result.valuesOf(cls)
                LargestClass(
                    cls.name,
                    cls.kind.label,
                    values.int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS),
                    values.int(MetricMetadata.COUPLING_BETWEEN_OBJECTS),
                    values.int(MetricMetadata.LCOM4)
                )
            }
            .sortedWith(compareByDescending<LargestClass> { it.wmc }.thenBy { it.className })
            .let { sorted -> pick(sorted, top) { it.className in suppressedClasses } }
    }

    /** The suppressed violations of [type]: what a top list does not show. */
    private fun suppressedViolations(result: AnalysisResult.Success, type: ViolationType): List<Violation> =
        result.violations.byCategory.values.flatten().filter { it.type == type && it.suppressed != null }

    /**
     * The first [top] entries of [sorted] that are not suppressed, and how many suppressed entries were passed over to
     * fill the list.
     */
    private fun <T> pick(sorted: List<T>, top: Int, isSuppressed: (T) -> Boolean): Pair<List<T>, Int> {
        val shown = ArrayList<T>()
        var skipped = 0
        for (entry in sorted) {
            if (shown.size == top) break
            if (isSuppressed(entry)) skipped++ else shown.add(entry)
        }
        return shown to skipped
    }

    /** The packages in cycles, the most cycles first. */
    private fun cycleHubs(result: AnalysisResult.Success, top: Int): List<CycleHub> =
        result.packages
            .map { pkg ->
                val values = result.valuesOf(pkg)
                CycleHub(
                    pkg.name,
                    values.int(MetricMetadata.PKG_CYCLE_COUNT),
                    values.int(MetricMetadata.AFFERENT_COUPLING_PKG),
                    values.int(MetricMetadata.EFFERENT_COUPLING_PKG),
                    values.int(MetricMetadata.CLASS_COUNT)
                )
            }
            .filter { it.cycles > 0 }
            .sortedWith(compareByDescending<CycleHub> { it.cycles }.thenBy { it.packageName })
            .take(top)

    /**
     * Stable, concrete packages that many others depend on, by distance weighted by Ca. A package must have at least
     * `summaryLists.zoneOfPainMinClasses` classes and a defined instability, and not be a data package (Data Class
     * Share at the limit of `suppression.dataPackage.share`); one without dependents or with distance 0 has nothing
     * to rank.
     */
    private fun zoneOfPain(result: AnalysisResult.Success, top: Int): List<ZoneOfPainPackage> {
        val minClasses = zoneOfPainMin(result)
        return result.packages
            .map { pkg ->
                val values = result.valuesOf(pkg)
                ZoneOfPainPackage(
                    pkg.name,
                    values[MetricMetadata.DISTANCE],
                    values.int(MetricMetadata.AFFERENT_COUPLING_PKG),
                    values[MetricMetadata.INSTABILITY_PKG],
                    values[MetricMetadata.ABSTRACTNESS],
                    values.int(MetricMetadata.CLASS_COUNT)
                ) to values[MetricMetadata.DATA_CLASS_SHARE]
            }
            .filter { (entry, dataShare) ->
                entry.classes >= minClasses &&
                    !entry.instability.isNaN() &&
                    !isDataPackage(result, dataShare) &&
                    entry.distance > 0.0 &&
                    entry.afferent > 0
            }
            .map { it.first }
            .sortedWith(
                compareByDescending<ZoneOfPainPackage> { it.distance * it.afferent }
                    .thenByDescending { it.distance }
                    .thenBy { it.packageName }
            )
            .take(top)
    }

    /**
     * The classes of the logic kinds with at least `summaryLists.riskHotspotsMinWmc` by WMC x (1 + Ca), multiplied by
     * `summaryLists.riskHotspotsTangleFactor` for a class in a class tangle.
     */
    private fun riskHotspots(result: AnalysisResult.Success, top: Int): List<RiskHotspot> {
        val kinds = logicKinds(result)
        val rules = riskRules(result)
        return result.packages.flatMap { it.classes }
            .filter { it.kind in kinds }
            .map { cls ->
                val values = result.valuesOf(cls)
                val wmc = values.int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS)
                val afferent = values.int(MetricMetadata.AFFERENT_COUPLING_CLASS)
                val inTangle = result.cycleComponents.classComponent(cls.name).isNotEmpty()
                RiskHotspot(
                    cls.name,
                    cls.kind.label,
                    wmc,
                    afferent,
                    inTangle,
                    wmc.toLong() * (1 + afferent) * if (inTangle) rules.tangleFactor else 1
                )
            }
            .filter { it.wmc >= rules.minWmc }
            .sortedWith(compareByDescending<RiskHotspot> { it.priority }.thenBy { it.className })
            .take(top)
    }

    private class RiskRules(val minWmc: Int, val tangleFactor: Int)

    /** The settings of the risk hotspots; the bundled defaults fill what the thresholds leave unset. */
    private fun riskRules(result: AnalysisResult.Success): RiskRules {
        val rules = ThresholdLoader.defaults().summaryLists.overriddenBy(result.thresholds.summaryLists)
        return RiskRules(checkNotNull(rules.riskHotspotsMinWmc), checkNotNull(rules.riskHotspotsTangleFactor))
    }

    /** The kinds the distributions count as logic; the bundled defaults fill what the thresholds leave unset. */
    private fun logicKinds(result: AnalysisResult.Success): Set<ClassKind> =
        checkNotNull(ThresholdLoader.defaults().distributions.overriddenBy(result.thresholds.distributions).logicKinds)

    /** How each top list is ordered and what it leaves out, from the code and the thresholds of this run. */
    private fun listDefinitions(result: AnalysisResult.Success, top: Int): List<ListDefinition> {
        val zoneOfPainMin = zoneOfPainMin(result)
        val mostDependentMin = mostDependentMin(result)
        val dataShare = result.thresholds.suppression.dataPackageShare?.let(::describe)
        val riskKinds = ClassKind.entries.filter { it in logicKinds(result) }.joinToString { it.label }
        val risk = riskRules(result)
        val riskMin = if (risk.minWmc > 0) " with WMC of at least ${risk.minWmc}" else ""
        return listOf(
            ListDefinition(
                "Top Methods",
                "cyclomatic complexity desc, then instructions desc, then class, method, descriptor",
                "methods with a suppressed complexity violation (generated methods) are skipped; the first $top"
            ),
            ListDefinition(
                "Largest Classes",
                "WMC desc, then class",
                "classes with a suppressed God class violation are skipped; the first $top"
            ),
            ListDefinition(
                "Review Candidates",
                "dominant method and both first, by impact desc (impact = complexity of the top method x (1 + Ca)), " +
                    "then class; then broad, by WMC desc, then class",
                reviewCandidateFilter(result)
            ),
            ListDefinition("Cycle Hubs", "cycles desc, then package", "packages in at least one cycle; the first $top"),
            ListDefinition(
                "Zone of Pain",
                "distance x Ca desc, then distance desc, then package",
                "at least $zoneOfPainMin classes, a defined instability, no data package " +
                    "(Data Class Share ${dataShare ?: "not set"}), " +
                    "distance above 0 and Ca above 0; the first $top"
            ),
            ListDefinition(
                "Risk Hotspots",
                "priority desc, then class (priority = WMC x (1 + Ca), " +
                    "times ${risk.tangleFactor} for a class in a class tangle)",
                "classes of the kinds $riskKinds$riskMin; the first $top"
            ),
            ListDefinition(
                "Most Dependent",
                "Ce desc, then package",
                "at least $mostDependentMin classes and Ce above 0; the first $top"
            )
        )
    }

    /** The rules of the review candidates as a sentence, with the values of the thresholds. */
    private fun reviewCandidateFilter(result: AnalysisResult.Success): String {
        val rules = result.thresholds.reviewCandidates
        fun text(condition: Condition?) = condition?.let(::describe) ?: "not set"
        val skipped = result.thresholds.suppression.godClassKinds.orEmpty().joinToString(", ") { it.label }
        return "a dominant method (max method CC ${text(rules.maxMethodCc)} with a top method of CC " +
            "${text(rules.hotspotMethodCc)} and ${text(rules.hotspotMaxLocals)} local slots) or a broad class " +
            "(WMC ${text(rules.wmc)} with ${text(rules.methodCount)} methods); classes of the kinds $skipped are " +
            "skipped; the first ${rules.rows ?: DEFAULT_REVIEW_ROWS} of each group"
    }

    /** True if [dataShare], the Data Class Share of a package, makes it a data package by the thresholds. */
    private fun isDataPackage(result: AnalysisResult.Success, dataShare: Double): Boolean =
        result.thresholds.suppression.dataPackageShare?.test(dataShare) == true

    /** The packages with the most outgoing dependencies; at least `summaryLists.mostDependentMinClasses` classes. */
    private fun mostDependent(result: AnalysisResult.Success, top: Int): List<MostDependentPackage> {
        val minClasses = mostDependentMin(result)
        return result.packages
            .map { pkg ->
                val values = result.valuesOf(pkg)
                MostDependentPackage(
                    pkg.name,
                    values.int(MetricMetadata.EFFERENT_COUPLING_PKG),
                    values.int(MetricMetadata.PKG_CYCLE_COUNT),
                    values.int(MetricMetadata.AFFERENT_COUPLING_PKG),
                    values.int(MetricMetadata.CLASS_COUNT)
                )
            }
            .filter { it.classes >= minClasses && it.efferent > 0 }
            .sortedWith(compareByDescending<MostDependentPackage> { it.efferent }.thenBy { it.packageName })
            .take(top)
    }

    private fun zoneOfPainMin(result: AnalysisResult.Success) =
        result.thresholds.summaryLists.zoneOfPainMinClasses ?: 0

    private fun mostDependentMin(result: AnalysisResult.Success) =
        result.thresholds.summaryLists.mostDependentMinClasses ?: 0

    private const val DEFAULT_REVIEW_ROWS = 25
}
