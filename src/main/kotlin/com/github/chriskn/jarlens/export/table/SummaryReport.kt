package com.github.chriskn.jarlens.export.table

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.findings.ViolationType
import com.github.chriskn.jarlens.model.summary.CandidateMethod
import com.github.chriskn.jarlens.model.summary.HistogramBin
import com.github.chriskn.jarlens.model.summary.MetricDistribution
import com.github.chriskn.jarlens.model.summary.Percentile
import com.github.chriskn.jarlens.model.summary.ReviewCandidate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * One named value of the summary: a number, a flag, a text, a list of texts, or nothing. The [key] is the name in JSON.
 */
internal data class SummaryEntry(val name: String, val value: Any?, val key: String = SummaryReport.camel(name))

/** A count of violations as it is: [raw] is every violation of the type, [afterFilter] those not suppressed. */
internal data class FilteredCount(val raw: Int, val afterFilter: Int)

/** A value that is an object in JSON (its [fields], keyed as in JSON) and one text in the CSV and Excel table. */
internal data class SummaryObject(val fields: List<Pair<String, Any?>>, val text: String)

/** One entry of a ranked section (top list): its subject (a method, class or package) and its values. */
internal data class RankedItem(val subject: String, val entries: List<SummaryEntry>)

/** A part of the summary; the same parts, in the same order, are written to CSV, Excel and JSON. */
internal sealed interface SummarySection {
    /** The name in the CSV and Excel table. */
    val title: String

    /** The name in JSON. It stays the identifier of a list when its [title] is a reading name. */
    val key: String
}

/** Named values without a rank: provenance, size, health, counts. */
internal data class ScalarSection(
    override val title: String,
    val entries: List<SummaryEntry>,
    override val key: String = SummaryReport.camel(title)
) : SummarySection

/**
 * A ranked list (top methods, worst packages); [subjectName] says what the subject is. The subject is
 * the key column of the CSV; [subjectInJson] false leaves it out of the JSON objects, whose entries already hold the
 * parts of the subject as fields.
 */
internal data class RankedSection(
    override val title: String,
    val subjectName: String,
    val items: List<RankedItem>,
    val subjectInJson: Boolean = true,
    override val key: String = SummaryReport.camel(title)
) : SummarySection

/**
 * The distributions of the class and method metrics. [population] and [settings] are written under their own names;
 * each of [groups] (`class`, `method`) holds the metrics of one level, by key (`wmc`, `cc`), with their statistics.
 */
internal data class DistributionSection(
    override val title: String,
    val population: List<SummaryEntry>,
    val settings: List<SummaryEntry>,
    val groups: List<Pair<String, List<Pair<String, List<SummaryEntry>>>>>,
    override val key: String = SummaryReport.camel(title)
) : SummarySection

/**
 * The summary report: provenance, judgment and counts as numbers, and the worst methods, classes and packages. It is
 * defined once, here, from what the pipeline attached to the result; the CSV and Excel writers flatten it to the long
 * table [HEADERS], the JSON writer nests it.
 */
@Suppress("TooManyFunctions") // one small function per section of the summary
internal object SummaryReport {
    const val SCHEMA_VERSION = 2

    /** The summary changed its meaning in 0.10.0: the filtered counts are objects of raw and afterFilter. */
    const val SUMMARY_SCHEMA_VERSION = 4

    /** The violations changed their meaning in 0.10.0: one circular dependency violation per cycle component. */
    const val VIOLATIONS_SCHEMA_VERSION = 3

    /** The columns of the long table: scalars have no rank and subject, ranked entries have both. */
    val HEADERS = listOf("Section", "Rank", "Subject", "Metric", "Value")

    val COLUMNS: List<Pair<String, String>> = listOf(
        "Section" to "Part of the summary: provenance, thresholds, size, health, violations, classes or a top list",
        "Rank" to "Position in a top list. Empty for the other sections",
        "Subject" to "Method, class or package of a top list entry. Empty for the other sections",
        "Metric" to "Name of the value",
        "Value" to "The value. A list is joined with semicolons, empty when undefined"
    )

    private val PERCENTILE_NAME = Regex("p[0-9]+")

    /** The reading name of each top list, by its identifier (the JSON key). The report uses the same names. */
    private val LIST_TITLES = mapOf(
        "Top Methods" to "Most complex methods",
        "Dominant Method" to "Dominant method",
        "Broad Classes" to "Broad classes",
        "Cycle Hubs" to "Packages in most cycles",
        "Zone of Pain" to "Zone of Pain",
        "Complex And Widely Used" to "Complex and widely used",
        "Most Dependent" to "Packages with most dependencies"
    )

    private fun listTitle(list: String): String = LIST_TITLES.getValue(list)

    /** A top list under its reading name, with the identifier of [list] as its JSON key. */
    private fun ranked(list: String, subject: String, items: List<RankedItem>, subjectInJson: Boolean = true) =
        RankedSection(listTitle(list), subject, items, subjectInJson, camel(list))

    /** What the rows of the section Distributions mean: the subject names the population or the metric. */
    val DISTRIBUTION_COLUMNS: List<Pair<String, String>> = listOf(
        "Subject: population" to "Which classes and methods the distributions are taken over, and how many",
        "Subject: settings" to "Percentile Method (how a percentile is interpolated), Confidence (level of every " +
            "interval, from the thresholds file), Min N (a population below this is flagged Low N)",
        "Subject: class.wmc, class.cbo, class.ce" to "WMC, CBO and Ce over the logic classes",
        "Subject: method.cc" to "Cyclomatic complexity over the methods of the population (Method Rule). No p50",
        "N" to "Number of entities the statistics are over. 0 gives empty statistics, never an error",
        "Low N" to "true if N is below Min N: the numbers are weak. The limits are heuristic",
        "p50, p75, p90" to "Percentile of the metric, linear interpolation (type 7). Empty for N 0",
        "p50 Lo, p50 Hi" to "Interval of the percentile (95%, or the Confidence of the settings) from order " +
            "statistics, no model",
        "p50 Lo Open, p50 Hi Open" to "true if the sample cannot bound the percentile on that side: the end is the " +
            "sample minimum or maximum. Expected for p90 on small JARs",
        "Max" to "Largest value",
        "Limit" to "The acceptable limit of the metric in the thresholds of the run. Empty if it has none",
        "Share Above" to "Percent of the entities above the Limit. Empty without a limit",
        "Instruction Share Above" to "Percent of the instructions of the population in entities above the Limit",
        "Bins" to "Settings: the bins of every Histogram, the same for every JAR: 0, 1, 2, 3-4, 5-9, 10-14, 15-19, " +
            "20-29, 30-49, 50-99, 100-199, 200+",
        "Histogram" to "Entities per bin, in the order of Bins, joined with semicolons. Empty for N 0"
    )

    fun sections(result: AnalysisResult.Success): List<SummarySection> {
        val report = result.report
        val provenance = report.provenance
        return listOf(
            provenanceSection(result),
            ScalarSection("Thresholds", provenance.thresholds.map { SummaryEntry(it.id, it.acceptable, key = it.id) }),
            sizeSection(result),
            healthSection(result),
            inputsSection(result),
            ScalarSection("Violations", listOf(SummaryEntry("Total", report.violations.total))),
            counts("Violations by Type", report.violations.byType.mapKeys { it.key.name }),
            ScalarSection(
                "Worst Severity by Type",
                report.violations.worstSeverityByType.map { (type, severity) ->
                    SummaryEntry(type.name, severity.name, key = type.name)
                }
            ),
            counts("Violations by Severity", report.violations.bySeverity.mapKeys { it.key.name }),
            counts("Classes by Kind", report.classes.byKind),
            ScalarSection(
                "Classes",
                listOf(
                    SummaryEntry("Framework Instantiated", report.classes.frameworkInstantiated),
                    SummaryEntry("Generated Methods", report.classes.generatedMethods)
                )
            ),
            topMethods(result),
            dominantMethod(result),
            broadClasses(result),
            reviewCandidateCounts(result),
            distributions(result),
            listDefinitions(result),
            ScalarSection(
                "Suppressed In Top Lists",
                listOf(SummaryEntry(listTitle("Top Methods"), report.skipped.topMethods, key = "topMethods"))
            ),
            cycleHubs(result),
            zoneOfPain(result),
            complexAndWidelyUsed(result),
            mostDependent(result)
        )
    }

    /** Counts by a name that is also the JSON key: an enum name or a class kind. */
    private fun counts(title: String, byName: Map<String, Int>) =
        ScalarSection(title, byName.map { (name, count) -> SummaryEntry(name, count, key = name) })

    private fun provenanceSection(result: AnalysisResult.Success): ScalarSection {
        val provenance = result.report.provenance
        val options = provenance.options
        return ScalarSection(
            "Provenance",
            listOf(
                SummaryEntry("JAR", provenance.jarName),
                SummaryEntry("JarLens Version", provenance.jarlensVersion, key = "jarlensVersion"),
                SummaryEntry("Analysis Date", provenance.analysisDate.toString()),
                SummaryEntry("Root Package", provenance.rootPackage),
                SummaryEntry("Merge Nested", options.mergeNested),
                SummaryEntry("Excluded Packages", options.excludePackages),
                SummaryEntry("Excluded Class Patterns", options.excludeClasses),
                SummaryEntry("Framework Annotations File", options.frameworkAnnotationsFile),
                SummaryEntry("Thresholds File", options.thresholdsFile),
                SummaryEntry("Top", options.top),
                SummaryEntry("Excluded Classes", provenance.dataQuality.excludedClasses),
                SummaryEntry("Skipped Classes", provenance.dataQuality.skippedClasses),
                SummaryEntry("Warnings", provenance.dataQuality.warnings)
            )
        )
    }

    private fun sizeSection(result: AnalysisResult.Success) = ScalarSection(
        "Size",
        listOf(
            SummaryEntry("Packages", result.summary.packages),
            SummaryEntry("Classes", result.summary.classes),
            SummaryEntry("Methods", result.summary.methods),
            SummaryEntry("Instructions", result.summary.totalInstructions)
        )
    )

    private fun healthSection(result: AnalysisResult.Success) = ScalarSection(
        "Health",
        listOf(
            SummaryEntry("Overall Health", result.health.overallHealth),
            SummaryEntry("Coupling Health", result.health.couplingHealth),
            SummaryEntry("Complexity Health", result.health.complexityHealth),
            SummaryEntry("Cohesion Health", result.health.cohesionHealth),
            SummaryEntry("Design Quality Health", result.health.designQualityHealth)
        )
    )

    /** The counts behind the health scores, as numbers. */
    private fun filtered(result: AnalysisResult.Success, type: ViolationType) = FilteredCount(
        raw = result.report.violations.byType.getValue(type),
        afterFilter = result.report.violations.afterFilterByType.getValue(type)
    )

    private fun inputsSection(result: AnalysisResult.Success): ScalarSection {
        val components = result.cycleComponents
        return ScalarSection(
            "Judgment Inputs",
            listOf(
                SummaryEntry("Package Cycles", result.health.cyclesCount),
                SummaryEntry("Packages In Cycles", result.summary.packagesInCycles),
                SummaryEntry("Package Tangle Percent", result.summary.packageTanglePercent),
                SummaryEntry("Class Tangle Percent", result.health.classTanglePercent),
                SummaryEntry(
                    "Package Tangle Percent Without Parent Child",
                    result.health.packageTanglePercentWithoutParentChild
                ),
                SummaryEntry("Package Tangles", components.packages.size),
                SummaryEntry("Class Tangles", components.classes.size),
                SummaryEntry("Largest Package Tangle", components.packages.maxOfOrNull { it.size } ?: 0),
                SummaryEntry("Package Parent Child Only Tangles", components.packages.count { it.parentChildOnly }),
                SummaryEntry("Largest Class Tangle", components.classes.maxOfOrNull { it.size } ?: 0),
                SummaryEntry("Nested Only Class Tangles", components.classes.count { it.parentChildOnly }),
                SummaryEntry("Unstable Packages", filtered(result, ViolationType.UNSTABLE_PACKAGE)),
                SummaryEntry("Highly Coupled Packages", result.health.highlyCoupledPackages),
                SummaryEntry("God Classes", filtered(result, ViolationType.GOD_CLASS)),
                SummaryEntry("Highly Coupled Classes", filtered(result, ViolationType.HIGH_COUPLING_CLASS)),
                SummaryEntry("Complex Methods", filtered(result, ViolationType.HIGH_COMPLEXITY_METHOD)),
                SummaryEntry("Low Cohesion Classes", filtered(result, ViolationType.LOW_COHESION_CLASS))
            )
        )
    }

    private fun topMethods(result: AnalysisResult.Success) = ranked(
        "Top Methods",
        "Method",
        result.report.topMethods.map {
            RankedItem(
                "${it.className}.${it.methodName}${it.descriptor}",
                listOf(
                    SummaryEntry("Class", it.className),
                    SummaryEntry("Name", it.methodName),
                    SummaryEntry("Descriptor", it.descriptor),
                    SummaryEntry("First Line", it.firstLine),
                    SummaryEntry("Kind", it.kind),
                    SummaryEntry("Cyclomatic Complexity", it.cyclomaticComplexity),
                    SummaryEntry("Instructions", it.instructions),
                    SummaryEntry("Declaring Class", it.declaringClass)
                )
            )
        },
        subjectInJson = false
    )

    /** How many classes the rules found before the lists are cut, and how many the flat switch filter dropped. */
    private fun reviewCandidateCounts(result: AnalysisResult.Success) = ScalarSection(
        "Review Candidate Counts",
        listOf(
            SummaryEntry("Dominant method", result.report.reviewCandidateCounts.dominantMethod),
            SummaryEntry("Broad classes", result.report.reviewCandidateCounts.broad),
            SummaryEntry("Dropped As Flat Switch", result.report.reviewCandidateCounts.droppedAsFlatSwitch)
        )
    )

    /** The shape of the class and method metrics: percentiles with intervals and the share above the limits. */
    private fun distributions(result: AnalysisResult.Success): DistributionSection {
        val distributions = result.report.distributions
        val population = distributions.population
        return DistributionSection(
            "Distributions",
            population = listOf(
                SummaryEntry("Logic Kinds", population.logicKinds),
                SummaryEntry("Classes", population.classes),
                SummaryEntry("Logic Classes", population.logicClasses),
                SummaryEntry("Instructions", population.instructions),
                SummaryEntry("Logic Instructions", population.logicInstructions),
                SummaryEntry("Methods", population.methods),
                SummaryEntry("Method Rule", population.methodRule)
            ),
            settings = listOf(
                SummaryEntry("Percentile Method", distributions.percentileMethod),
                SummaryEntry("Confidence", distributions.confidence),
                SummaryEntry("Min N", distributions.minN),
                SummaryEntry("Bins", distributions.bins.map(::binOf))
            ),
            groups = listOf(
                "class" to distributions.classMetrics.map { (key, metric) -> key to metricEntries(metric) },
                "method" to distributions.methodMetrics.map { (key, metric) -> key to metricEntries(metric) }
            )
        )
    }

    private fun metricEntries(metric: MetricDistribution): List<SummaryEntry> =
        listOf(SummaryEntry("N", metric.n), SummaryEntry("Low N", metric.lowN)) +
            metric.percentiles.map { (name, percentile) -> SummaryEntry(name, percentile) } +
            listOf(
                SummaryEntry("Max", metric.max),
                SummaryEntry("Limit", metric.limit),
                SummaryEntry("Share Above", metric.shareAbove),
                SummaryEntry("Instruction Share Above", metric.instructionShareAbove),
                SummaryEntry("Histogram", metric.histogram)
            )

    /** A bin of the histograms: an object in JSON, its range as text (`3-4`, `200+`) in the CSV. */
    private fun binOf(bin: HistogramBin): SummaryObject {
        val range = when (bin.to) {
            null -> "${bin.from}+"
            bin.from -> "${bin.from}"
            else -> "${bin.from}-${bin.to}"
        }
        return SummaryObject(listOf("from" to bin.from, "to" to bin.to), range)
    }

    /** The order and the filter of each top list, one object per list. */
    private fun listDefinitions(result: AnalysisResult.Success) = ScalarSection(
        "List Definitions",
        result.report.listDefinitions.map {
            SummaryEntry(
                listTitle(it.list),
                key = camel(it.list),
                value = SummaryObject(listOf("order" to it.order, "filter" to it.filter), "${it.order}; ${it.filter}")
            )
        }
    )

    /** Classes that deserve a human look, no verdict: the classes with a dominant method, by impact. */
    private fun dominantMethod(result: AnalysisResult.Success) =
        candidates("Dominant Method", result.report.dominantMethod)

    /** Classes that deserve a human look, no verdict: the broad classes, by WMC. */
    private fun broadClasses(result: AnalysisResult.Success) = candidates("Broad Classes", result.report.broadClasses)

    private fun candidates(title: String, classes: List<ReviewCandidate>) = ranked(
        title,
        "Class",
        classes.map {
            RankedItem(
                it.className,
                listOf(
                    SummaryEntry("Package", it.packageName),
                    SummaryEntry("Kind", it.kind),
                    SummaryEntry("Reasons", it.reasons),
                    SummaryEntry("Top Method", topMethodOf(it.topMethod)),
                    SummaryEntry("Ca", it.afferent),
                    SummaryEntry("CBO", it.cbo),
                    SummaryEntry("LCOM4", it.lcom4),
                    SummaryEntry("Framework Instantiated", it.frameworkInstantiated),
                    SummaryEntry("Impact", it.impact),
                    SummaryEntry("WMC", it.wmc)
                )
            )
        }
    )

    private fun topMethodOf(method: CandidateMethod) = SummaryObject(
        listOf(
            "name" to method.name,
            "descriptor" to method.descriptor,
            "cyclomaticComplexity" to method.cyclomaticComplexity,
            "firstLine" to method.firstLine,
            "maxLocals" to method.maxLocals,
            "declaringClass" to method.declaringClass
        ),
        listOfNotNull(
            "CC ${method.cyclomaticComplexity}",
            method.firstLine?.let { "line $it" },
            "${method.maxLocals} locals"
        ).joinToString(", ", "${method.name}${method.descriptor} (", ")")
    )

    private fun cycleHubs(result: AnalysisResult.Success) = ranked(
        "Cycle Hubs",
        "Package",
        result.report.cycleHubs.map {
            RankedItem(
                it.packageName,
                listOf(
                    SummaryEntry("Cycles", it.cycles),
                    SummaryEntry("Ca", it.afferent),
                    SummaryEntry("Ce", it.efferent),
                    SummaryEntry("Classes", it.classes)
                )
            )
        }
    )

    private fun zoneOfPain(result: AnalysisResult.Success) = ranked(
        "Zone of Pain",
        "Package",
        result.report.zoneOfPain.map {
            RankedItem(
                it.packageName,
                listOf(
                    SummaryEntry("Distance", it.distance),
                    SummaryEntry("Ca", it.afferent),
                    SummaryEntry("Instability", it.instability),
                    SummaryEntry("Abstractness", it.abstractness),
                    SummaryEntry("Classes", it.classes)
                )
            )
        }
    )

    private fun complexAndWidelyUsed(result: AnalysisResult.Success) = ranked(
        "Complex And Widely Used",
        "Class",
        result.report.complexAndWidelyUsed.map {
            RankedItem(
                it.className,
                listOf(
                    SummaryEntry("Kind", it.kind),
                    SummaryEntry("WMC", it.wmc),
                    SummaryEntry("Ca", it.afferent),
                    SummaryEntry("In Tangle", it.inTangle),
                    SummaryEntry("Impact", it.impact)
                )
            )
        }
    )

    private fun mostDependent(result: AnalysisResult.Success) = ranked(
        "Most Dependent",
        "Package",
        result.report.mostDependent.map {
            RankedItem(
                it.packageName,
                listOf(
                    SummaryEntry("Ce", it.efferent),
                    SummaryEntry("Cycles", it.cycles),
                    SummaryEntry("Ca", it.afferent),
                    SummaryEntry("Classes", it.classes)
                )
            )
        }
    )

    /** The long table: one row per value, with the rank and subject of ranked entries; values as written to CSV. */
    fun rows(result: AnalysisResult.Success): List<List<Any>> = sections(result).flatMap { section ->
        when (section) {
            is ScalarSection -> section.entries.flatMap { entry ->
                val value = entry.value
                if (value is FilteredCount) {
                    listOf(
                        listOf(section.title, "", "", entry.name, value.raw),
                        listOf(section.title, "", "", "${entry.name} After Filter", value.afterFilter)
                    )
                } else {
                    listOf(listOf(section.title, "", "", entry.name, cell(entry.value)))
                }
            }
            is RankedSection -> section.items.flatMapIndexed { index, item ->
                item.entries.map { listOf(section.title, index + 1, item.subject, it.name, cell(it.value)) }
            }
            is DistributionSection -> distributionRows(section)
        }
    }

    /** One row per value; the subject is `population`, `settings` or the metric (`class.wmc`). */
    private fun distributionRows(section: DistributionSection): List<List<Any>> {
        val subjects = listOf("population" to section.population, "settings" to section.settings) +
            section.groups.flatMap { (group, metrics) -> metrics.map { (key, entries) -> "$group.$key" to entries } }
        return subjects.flatMap { (subject, entries) ->
            entries.flatMap { entry ->
                val value = entry.value
                if (value is Percentile || (value == null && PERCENTILE_NAME.matches(entry.name))) {
                    percentileCells(value).map { (suffix, cell) ->
                        listOf(section.title, "", subject, "${entry.name}$suffix", cell)
                    }
                } else {
                    listOf(listOf(section.title, "", subject, entry.name, cell(value)))
                }
            }
        }
    }

    /** A percentile as the cells it has: the value and the interval with its open flags. */
    private fun percentileCells(percentile: Percentile?): List<Pair<String, Any>> = listOf(
        "" to cell(percentile?.value),
        " Lo" to cell(percentile?.interval?.lo),
        " Hi" to cell(percentile?.interval?.hi),
        " Lo Open" to cell(percentile?.interval?.loOpen),
        " Hi Open" to cell(percentile?.interval?.hiOpen)
    )

    /** A value as a cell of the long table: numbers stay numbers (an undefined ratio is NaN), lists are joined. */
    private fun cell(value: Any?): Any = when (value) {
        null -> ""
        is List<*> -> value.joinToString("; ") { cell(it).toString() }
        is SummaryObject -> value.text
        else -> value
    }

    /** The summary as a JSON object: scalar sections as objects, ranked sections as arrays; `schemaVersion` first. */
    fun json(result: AnalysisResult.Success): JsonObject = JsonObject(
        linkedMapOf<String, JsonElement>("schemaVersion" to JsonPrimitive(SUMMARY_SCHEMA_VERSION)).apply {
            sections(result).forEach { section ->
                put(section.key, jsonOf(section))
            }
        }
    )

    private fun jsonOf(section: SummarySection): JsonElement = when (section) {
        is ScalarSection -> JsonObject(section.entries.associate { it.key to jsonValue(it.value) })
        is DistributionSection -> distributionsJson(section)
        is RankedSection -> JsonArray(
            section.items.mapIndexed { index, item ->
                JsonObject(
                    linkedMapOf<String, JsonElement>("rank" to JsonPrimitive(index + 1)).apply {
                        if (section.subjectInJson) put(camel(section.subjectName), JsonPrimitive(item.subject))
                        item.entries.forEach { put(it.key, jsonValue(it.value)) }
                    }
                )
            }
        )
    }

    private fun distributionsJson(section: DistributionSection) = JsonObject(
        linkedMapOf<String, JsonElement>(
            "population" to JsonObject(section.population.associate { it.key to jsonValue(it.value) })
        ).apply {
            section.settings.forEach { put(it.key, jsonValue(it.value)) }
            section.groups.forEach { (group, metrics) ->
                put(
                    group,
                    JsonObject(
                        metrics.associate { (key, entries) ->
                            key to JsonObject(entries.associate { it.key to jsonValue(it.value) })
                        }
                    )
                )
            }
        }
    )

    private fun jsonValue(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is Double -> MetricText.json(value)
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is List<*> -> JsonArray(
            value.map { if (it is SummaryObject || it is Number) jsonValue(it) else JsonPrimitive(it.toString()) }
        )
        is SummaryObject -> JsonObject(value.fields.associate { it.first to jsonValue(it.second) })
        is Percentile -> JsonObject(
            linkedMapOf(
                "value" to jsonValue(value.value),
                "lo" to jsonValue(value.interval.lo),
                "hi" to jsonValue(value.interval.hi),
                "loOpen" to JsonPrimitive(value.interval.loOpen),
                "hiOpen" to JsonPrimitive(value.interval.hiOpen)
            )
        )
        is FilteredCount -> JsonObject(
            linkedMapOf("raw" to JsonPrimitive(value.raw), "afterFilter" to JsonPrimitive(value.afterFilter))
        )
        else -> JsonPrimitive(value.toString())
    }

    /** "Package Tangle Percent" -> "packageTanglePercent", "JAR" -> "jar", "Avg WMC" -> "avgWmc", "Ca" -> "ca". */
    fun camel(title: String): String {
        val words = title.split(' ', '-').filter { it.isNotEmpty() }
        return words.mapIndexed { index, word ->
            when {
                index == 0 && word == word.uppercase() -> word.lowercase()
                index == 0 -> word.replaceFirstChar { it.lowercase() }
                word.length > 1 && word == word.uppercase() -> word.lowercase().replaceFirstChar { it.uppercase() }
                else -> word.replaceFirstChar { it.uppercase() }
            }
        }.joinToString("")
    }
}
