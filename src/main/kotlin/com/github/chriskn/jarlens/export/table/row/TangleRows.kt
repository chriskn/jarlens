package com.github.chriskn.jarlens.export.table.row

import com.github.chriskn.jarlens.analysis.AnalysisResult.Success
import com.github.chriskn.jarlens.export.table.SummaryReport
import com.github.chriskn.jarlens.model.structure.Tangle
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The cycle components for tangles.csv, the Excel sheet `Tangles` and tangles.json: one row
 * per tangle (strongly connected component of two or more packages or classes), packages first. In the CSV and Excel
 * rows the hubs, back edges and members are short strings joined with `;`; the JSON file has arrays of objects.
 */
internal object TangleRows {
    const val SHEET = "Tangles"

    val COLUMNS: List<Pair<String, String>> = listOf(
        "ID" to "Id of the tangle: PKGSCC_nnn for a package tangle, CLSSCC_nnn for a class tangle. Largest first",
        "Level" to "package or class",
        "Size" to "Number of packages or classes in the tangle",
        "Cycles" to "Number of cycles that lie inside the tangle",
        "Parent Child Only" to "true if the tangle is a package with its direct sub-packages (one hub package, and " +
            "every dependency inside the tangle touches it. A package and one sub-package is the smallest case), or " +
            "an outer class with only its nested classes: the cheapest kind to fix",
        "Hubs" to "The up to 5 members in most cycles, each as name [cycles n, ca n, ce n], joined with semicolons",
        "Back Edges" to "The up to 10 dependencies to cut first (greedy feedback arc set, those against the " +
            "instability direction first), each as from -> to (class dependencies), joined with semicolons",
        "Back Edge Total" to "Number of all back edges of the tangle, of which Back Edges lists the first 10",
        "Back Edge Class Dependencies" to "Number of class dependencies behind all back edges of the tangle. " +
            "Equals Back Edge Total for a class tangle",
        "Members" to "Every package or class of the tangle, joined with semicolons"
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    /** One row per component, in [COLUMNS] order. */
    fun rows(result: Success): List<List<Any>> = result.tangles.all().map { component ->
        listOf(
            component.id,
            component.level.label,
            component.size,
            component.cycles,
            component.parentChildOnly,
            component.hubs.joinToString(";") { "${it.name} [cycles ${it.inCycles}, ca ${it.ca}, ce ${it.ce}]" },
            component.backEdges.joinToString(";") { "${it.from} -> ${it.to} (${it.classEdges})" },
            component.backEdgeTotal,
            component.backEdgeClassDependencies,
            component.members.joinToString(";")
        )
    }

    /** `{ "schemaVersion": n, "tangles": [ ... ] }` with hubs, back edges and members as arrays. */
    fun json(result: Success): JsonObject = JsonObject(
        mapOf(
            "schemaVersion" to JsonPrimitive(SummaryReport.SCHEMA_VERSION),
            "tangles" to JsonArray(result.tangles.all().map(::component))
        )
    )

    private fun component(component: Tangle): JsonObject = JsonObject(
        linkedMapOf(
            "id" to JsonPrimitive(component.id),
            "level" to JsonPrimitive(component.level.label),
            "size" to JsonPrimitive(component.size),
            "cycles" to JsonPrimitive(component.cycles),
            "parentChildOnly" to JsonPrimitive(component.parentChildOnly),
            "hubs" to JsonArray(
                component.hubs.map {
                    JsonObject(
                        linkedMapOf(
                            "name" to JsonPrimitive(it.name),
                            "inCycles" to JsonPrimitive(it.inCycles),
                            "ca" to JsonPrimitive(it.ca),
                            "ce" to JsonPrimitive(it.ce)
                        )
                    )
                }
            ),
            "backEdges" to JsonArray(
                component.backEdges.map {
                    JsonObject(
                        linkedMapOf(
                            "from" to JsonPrimitive(it.from),
                            "to" to JsonPrimitive(it.to),
                            "classEdges" to JsonPrimitive(it.classEdges)
                        )
                    )
                }
            ),
            "backEdgeTotal" to JsonPrimitive(component.backEdgeTotal),
            "backEdgeClassDependencies" to JsonPrimitive(component.backEdgeClassDependencies),
            "members" to JsonArray(component.members.map { JsonPrimitive(it) })
        )
    )
}

/**
 * The members of the tangles for tangle-members.csv, the Excel sheet `Tangle Members` and tangle-members.json:
 * one row per package or class of every tangle, in the order of tangles.csv. The same data as the packed
 * `Members` cell, one value per row.
 */
internal object TangleMemberRows {
    const val SHEET = "Tangle Members"

    val COLUMNS: List<Pair<String, String>> = listOf(
        "Tangle" to "Id of the tangle",
        "Member" to "Package or class of the tangle"
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    fun rows(result: Success): List<List<Any>> =
        result.tangles.all().flatMap { component -> component.members.map { listOf(component.id, it) } }
}

/**
 * The back edges of the tangles for tangle-back-edges.csv, the Excel sheet `Tangle Back Edges` and
 * tangle-back-edges.json: one row per dependency to cut first (up to 10 per tangle), in the order of the packed
 * `Back Edges` cell of tangles.csv.
 */
internal object TangleBackEdgeRows {
    const val SHEET = "Tangle Back Edges"

    val COLUMNS: List<Pair<String, String>> = listOf(
        "Tangle" to "Id of the tangle",
        "From" to "Package or class that depends on the other",
        "To" to "Package or class it depends on",
        "Count" to "Class dependencies of the back edge (1 for a dependency between two classes)"
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    fun rows(result: Success): List<List<Any>> =
        result.tangles.all().flatMap { component ->
            component.backEdges.map { listOf(component.id, it.from, it.to, it.classEdges) }
        }
}

/** The appended column of packages.csv and classes.csv (and their sheets and JSON files). */
internal val TANGLE_COLUMN: Pair<String, String> =
    "Tangle" to "Id of the tangle the package or class is in. Empty if it is in none"
