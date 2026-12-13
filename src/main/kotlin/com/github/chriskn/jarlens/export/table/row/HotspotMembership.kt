package com.github.chriskn.jarlens.export.table.row

import com.github.chriskn.jarlens.analysis.AnalysisResult.Success

/** Header and description of the two hotspot columns that packages and classes carry. */
internal val HOTSPOT_COUNT_COLUMN: Pair<String, String> = "Hotspot Count" to
    "In how many of the hotspot lists of the summary this place is, as the summary lists them. A class can be in " +
    "Complex and widely used, Dominant method and Broad classes, a package in Packages in most cycles, Zone of pain " +
    "and Packages with most dependencies."

internal val HOTSPOT_LISTS_COLUMN: Pair<String, String> = "Hotspot Lists" to
    "The hotspot lists of the summary that hold this place, by their identifier (complexAndWidelyUsed, " +
    "dominantMethod, broadClasses, cycleHubs, zoneOfPain, mostDependent), separated by semicolons."

/**
 * Which hotspot lists of the summary hold a class or a package, so the tables can filter and sort by it without a
 * join on the names. The lists are those of the summary, with the length `--top` gave them.
 */
internal class HotspotMembership private constructor(
    private val byClass: Map<String, List<String>>,
    private val byPackage: Map<String, List<String>>
) {
    fun ofClass(name: String): List<String> = byClass[name].orEmpty()

    fun ofPackage(name: String): List<String> = byPackage[name].orEmpty()

    companion object {
        fun of(result: Success): HotspotMembership {
            val report = result.report
            return HotspotMembership(
                byName(
                    "complexAndWidelyUsed" to report.complexAndWidelyUsed.map { it.className },
                    "dominantMethod" to report.dominantMethod.map { it.className },
                    "broadClasses" to report.broadClasses.map { it.className }
                ),
                byName(
                    "cycleHubs" to report.cycleHubs.map { it.packageName },
                    "zoneOfPain" to report.zoneOfPain.map { it.packageName },
                    "mostDependent" to report.mostDependent.map { it.packageName }
                )
            )
        }

        /** The ids of the lists a name is in, in the order of the lists. */
        private fun byName(vararg lists: Pair<String, List<String>>): Map<String, List<String>> =
            lists.flatMap { (id, names) -> names.distinct().map { it to id } }
                .groupBy({ it.first }, { it.second })
    }
}
