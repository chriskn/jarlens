package com.github.chriskn.jarlens.export.table.row

import com.github.chriskn.jarlens.analysis.AnalysisResult.Success
import com.github.chriskn.jarlens.export.table.SummaryReport
import com.github.chriskn.jarlens.model.structure.CycleComponent
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The cycle components for cycle-components.csv, the Excel sheet `Cycle Components` and cycle-components.json: one row
 * per tangle (strongly connected component of two or more packages or classes), packages first. In the CSV and Excel
 * rows the hubs, back edges and members are short strings joined with `;`; the JSON file has arrays of objects.
 */
internal object CycleComponentRows {
    const val SHEET = "Cycle Components"

    val COLUMNS: List<Pair<String, String>> = listOf(
        "ID" to "Component id: PKGSCC_nnn for a package tangle, CLSSCC_nnn for a class tangle; largest first",
        "Level" to "package or class",
        "Size" to "Number of packages or classes in the tangle",
        "Paths" to "Number of cycles of package-cycles.txt or class-cycles.txt that lie inside the tangle",
        "ParentChildOnly" to "true if the tangle is a package with its direct sub-packages (one hub package, and " +
            "every dependency inside the tangle touches it; a package and one sub-package is the smallest case), or " +
            "an outer class with only its nested classes: the cheapest kind to fix",
        "Hubs" to "The up to 5 members in most cycles, each as name [cycles n, ca n, ce n], joined with ;",
        "BackEdges" to "The up to 10 dependencies to cut first (greedy feedback arc set, those against the " +
            "instability direction first), each as from -> to (class dependencies), joined with ;",
        "BackEdgeTotal" to "Number of all back edges of the tangle; BackEdges lists the first 10 of them",
        "Members" to "Every package or class of the tangle, joined with ;"
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    /** One row per component, in [COLUMNS] order. */
    fun rows(result: Success): List<List<Any>> = result.cycleComponents.all().map { component ->
        listOf(
            component.id,
            component.level.label,
            component.size,
            component.paths,
            component.parentChildOnly,
            component.hubs.joinToString(";") { "${it.name} [cycles ${it.inCycles}, ca ${it.ca}, ce ${it.ce}]" },
            component.backEdges.joinToString(";") { "${it.from} -> ${it.to} (${it.classEdges})" },
            component.backEdgeTotal,
            component.members.joinToString(";")
        )
    }

    /** `{ "schemaVersion": n, "components": [ ... ] }` with hubs, back edges and members as arrays. */
    fun json(result: Success): JsonObject = JsonObject(
        mapOf(
            "schemaVersion" to JsonPrimitive(SummaryReport.SCHEMA_VERSION),
            "components" to JsonArray(result.cycleComponents.all().map(::component))
        )
    )

    private fun component(component: CycleComponent): JsonObject = JsonObject(
        linkedMapOf(
            "id" to JsonPrimitive(component.id),
            "level" to JsonPrimitive(component.level.label),
            "size" to JsonPrimitive(component.size),
            "paths" to JsonPrimitive(component.paths),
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
            "members" to JsonArray(component.members.map { JsonPrimitive(it) })
        )
    )
}

/**
 * The members of the cycle components for cycle-members.csv, the Excel sheet `Cycle Members` and cycle-members.json:
 * one row per package or class of every tangle, in the order of cycle-components.csv. The same data as the packed
 * `Members` cell, one value per row.
 */
internal object CycleMemberRows {
    const val SHEET = "Cycle Members"

    val COLUMNS: List<Pair<String, String>> = listOf(
        "Component" to "Id of the cycle component (cycle-components.csv)",
        "Member" to "Package or class of the tangle"
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    fun rows(result: Success): List<List<Any>> =
        result.cycleComponents.all().flatMap { component -> component.members.map { listOf(component.id, it) } }
}

/**
 * The back edges of the cycle components for cycle-back-edges.csv, the Excel sheet `Cycle Back Edges` and
 * cycle-back-edges.json: one row per dependency to cut first (up to 10 per tangle), in the order of the packed
 * `BackEdges` cell of cycle-components.csv.
 */
internal object CycleBackEdgeRows {
    const val SHEET = "Cycle Back Edges"

    val COLUMNS: List<Pair<String, String>> = listOf(
        "Component" to "Id of the cycle component (cycle-components.csv)",
        "From" to "Package or class that depends on the other",
        "To" to "Package or class it depends on",
        "Count" to "Class dependencies of the back edge (1 for a dependency between two classes)"
    )

    val HEADERS: List<String> = COLUMNS.map { it.first }

    fun rows(result: Success): List<List<Any>> =
        result.cycleComponents.all().flatMap { component ->
            component.backEdges.map { listOf(component.id, it.from, it.to, it.classEdges) }
        }
}

/** The appended column of packages.csv and classes.csv (and their sheets and JSON files). */
internal val COMPONENT_COLUMN: Pair<String, String> =
    "Component" to "Id of the cycle component (cycle-components.csv) the package or class is in; empty if it is in none"
