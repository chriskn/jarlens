package com.jarlens.export.table

import com.jarlens.model.AnalysisResult
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * One named value of the summary: a number, a flag, a text, a list of texts, or nothing. The [key] is the name in JSON.
 */
internal data class SummaryEntry(val name: String, val value: Any?, val key: String = SummaryReport.camel(name))

/** One entry of a ranked section (top list): its subject (a method, class or package) and its values. */
internal data class RankedItem(val subject: String, val entries: List<SummaryEntry>)

/** A part of the summary; the same parts, in the same order, are written to CSV, Excel and JSON. */
internal sealed interface SummarySection {
    val title: String
}

/** Named values without a rank: provenance, size, health, counts. */
internal data class ScalarSection(override val title: String, val entries: List<SummaryEntry>) : SummarySection

/** A ranked list (top methods, largest classes, worst packages); [subjectName] says what the subject is. */
internal data class RankedSection(
    override val title: String,
    val subjectName: String,
    val items: List<RankedItem>
) : SummarySection

/**
 * The summary report: provenance, judgment and counts as numbers, and the worst methods, classes and packages. It is
 * defined once, here, from what the pipeline attached to the result; the CSV and Excel writers flatten it to the long
 * table [HEADERS], the JSON writer nests it.
 */
@Suppress("TooManyFunctions") // one small function per section of the summary
internal object SummaryReport {
    const val SCHEMA_VERSION = 1

    /** The columns of the long table: scalars have no rank and subject, ranked entries have both. */
    val HEADERS = listOf("Section", "Rank", "Subject", "Metric", "Value")

    val COLUMNS: List<Pair<String, String>> = listOf(
        "Section" to "Part of the summary: provenance, thresholds, size, health, violations, classes or a top list",
        "Rank" to "Position in a top list; empty for the other sections",
        "Subject" to "Method, class or package of a top list entry; empty for the other sections",
        "Metric" to "Name of the value",
        "Value" to "The value; a list is joined with semicolons, N/A when undefined"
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
            largestClasses(result),
            cycleHubs(result),
            zoneOfPain(result),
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
    private fun inputsSection(result: AnalysisResult.Success) = ScalarSection(
        "Judgment Inputs",
        listOf(
            SummaryEntry("Package Cycles", result.health.cyclesCount),
            SummaryEntry("Packages In Cycles", result.summary.packagesInCycles),
            SummaryEntry("Package Tangle Percent", result.summary.packageTanglePercent),
            SummaryEntry("Unstable Packages", result.health.unstablePackages),
            SummaryEntry("Highly Coupled Packages", result.health.highlyCoupledPackages),
            SummaryEntry("God Classes", result.health.godClasses),
            SummaryEntry("Complex Methods", result.health.complexMethods),
            SummaryEntry("Low Cohesion Classes", result.health.lowCohesionClasses)
        )
    )

    private fun topMethods(result: AnalysisResult.Success) = RankedSection(
        "Top Methods",
        "Method",
        result.report.topMethods.map {
            RankedItem(
                "${it.className}.${it.methodName}${it.descriptor}",
                listOf(
                    SummaryEntry("Cyclomatic Complexity", it.cyclomaticComplexity),
                    SummaryEntry("Instructions", it.instructions)
                )
            )
        }
    )

    private fun largestClasses(result: AnalysisResult.Success) = RankedSection(
        "Largest Classes",
        "Class",
        result.report.largestClasses.map {
            RankedItem(
                it.className,
                listOf(
                    SummaryEntry("Kind", it.kind),
                    SummaryEntry("WMC", it.wmc),
                    SummaryEntry("CBO", it.cbo),
                    SummaryEntry("LCOM4", it.lcom4)
                )
            )
        }
    )

    private fun cycleHubs(result: AnalysisResult.Success) = RankedSection(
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

    private fun zoneOfPain(result: AnalysisResult.Success) = RankedSection(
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

    private fun mostDependent(result: AnalysisResult.Success) = RankedSection(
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
            is ScalarSection -> section.entries.map { listOf(section.title, "", "", it.name, cell(it.value)) }
            is RankedSection -> section.items.flatMapIndexed { index, item ->
                item.entries.map { listOf(section.title, index + 1, item.subject, it.name, cell(it.value)) }
            }
        }
    }

    /** A value as a cell of the long table: numbers stay numbers (ratios as text), lists are joined. */
    private fun cell(value: Any?): Any = when (value) {
        null -> ""
        is Double -> MetricText.format(value)
        is List<*> -> value.joinToString("; ")
        else -> value
    }

    /** The summary as a JSON object: scalar sections as objects, ranked sections as arrays; `schemaVersion` first. */
    fun json(result: AnalysisResult.Success): JsonObject = JsonObject(
        linkedMapOf<String, JsonElement>("schemaVersion" to JsonPrimitive(SCHEMA_VERSION)).apply {
            sections(result).forEach { section ->
                put(camel(section.title), jsonOf(section))
            }
        }
    )

    private fun jsonOf(section: SummarySection): JsonElement = when (section) {
        is ScalarSection -> JsonObject(section.entries.associate { it.key to jsonValue(it.value) })
        is RankedSection -> JsonArray(
            section.items.mapIndexed { index, item ->
                JsonObject(
                    linkedMapOf<String, JsonElement>(
                        "rank" to JsonPrimitive(index + 1),
                        camel(section.subjectName) to JsonPrimitive(item.subject)
                    ).apply { item.entries.forEach { put(it.key, jsonValue(it.value)) } }
                )
            }
        )
    }

    private fun jsonValue(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is Double -> if (value.isNaN()) JsonNull else JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is List<*> -> JsonArray(value.map { JsonPrimitive(it.toString()) })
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
