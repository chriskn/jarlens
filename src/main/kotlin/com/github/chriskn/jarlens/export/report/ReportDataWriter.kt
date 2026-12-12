package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.export.ReportWriter
import com.github.chriskn.jarlens.export.json.JsonTable
import com.github.chriskn.jarlens.export.table.row.ClassDependencyRows
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.IOException

/**
 * The data of the folder report: `report/data/<name>.js`, one script per JSON document, each setting
 * `window.JARLENS["<name>"]` to the content of the JSON file of the same name (written by [JsonDocuments], so a
 * row has one mapping), plus `scoring.js` from [ScoringDocument] and `legend.js` from [LegendDocument]. The methods and
 * the class dependencies are written per
 * package (`methods/<n>.js`, `class-dependencies/<n>.js`, listed in `shards.js`) by [ShardWriter]. The pages and
 * assets of the frontend are copied out of the jar by [ReportAssets]. The report
 * pages load the scripts with `<script src>`, so they need no server.
 */
class ReportDataWriter internal constructor(private val maxShardChars: Int) : ReportWriter {
    constructor() : this(ShardWriter.MAX_CHARS)

    override fun write(result: AnalysisResult.Success, outputDir: File): List<String> {
        clearReportDir(File(outputDir, REPORT_DIR))
        val dataDir = File(outputDir, DATA_DIR).also(ScriptFile::createDirectory)
        val documents = SeverityColumns.documents(result).filter { it.name !in NOT_WRITTEN && it.name !in SHARDED }
        val written = documents.map { document ->
            "$DATA_DIR/" + ScriptFile.write(dataDir, document.name, document.write)
        }
        val scoring = ScriptFile.write(dataDir, SCORING) { it.write(encode(ScoringDocument.json(result))) }
        val shards = writeShards(result, dataDir)
        val legendFiles = documents.map { it.name } + SHARDED
        val legend = ScriptFile.write(dataDir, LEGEND) { it.write(encode(LegendDocument.json(result, legendFiles))) }
        return written + "$DATA_DIR/$scoring" + "$DATA_DIR/$GRAPH.js" + "$DATA_DIR/$legend" +
            "$DATA_DIR/${ShardWriter.MANIFEST}.js" +
            shards.map { (folder, count) -> "$DATA_DIR/$folder/ ($count files)" } +
            "report/ (${ReportAssets.copyTo(File(outputDir, REPORT_DIR))} pages and assets)"
    }

    /** An earlier report must not leave pages or data scripts of another version or JAR next to the new ones. */
    private fun clearReportDir(reportDir: File) {
        if (reportDir.isDirectory && !reportDir.deleteRecursively()) {
            throw IOException("Cannot clear the report folder: ${reportDir.path}")
        }
    }

    /** The methods, class dependencies and graph by package, and the manifest; the scripts written per folder. */
    private fun writeShards(result: AnalysisResult.Success, dataDir: File): Map<String, Int> {
        val writer = ShardWriter(dataDir, maxShardChars)
        val packages = result.packages.map { it.name }
        val index = packages.withIndex().associate { (i, name) -> name to i }
        val packageOfClass = result.packages
            .flatMap { pkg -> pkg.classes.map { it.name to index.getValue(pkg.name) } }
            .toMap()
        val methods = writer.write(
            "methods",
            "methods",
            SeverityColumns.METHOD_HEADERS,
            packages,
            SeverityColumns.methods(result).groupBy { index.getValue(it[0] as String) }
        )
        val dependencies = writer.write(
            "class-dependencies",
            "dependencies",
            ClassDependencyRows.HEADERS,
            packages,
            ClassDependencyRows.rows(result).groupBy { packageOfClass.getValue(it[0] as String) }
        )
        val graph = writeGraph(result, dataDir, writer, packages)
        writer.writeManifest(mapOf("methods" to methods, "classDependencies" to dependencies, "graph" to graph))
        return mapOf(
            "methods" to methods.sumOf { it.keys.size },
            "class-dependencies" to dependencies.sumOf { it.keys.size },
            "graph" to graph.size
        )
    }

    /** graph.js (the package tree and its sibling edges) and graph/<n>.js (the classes of a package). */
    private fun writeGraph(
        result: AnalysisResult.Success,
        dataDir: File,
        writer: ShardWriter,
        packages: List<String>
    ): List<ShardWriter.Shards> {
        val graph = GraphRows.of(result)
        ScriptFile.write(dataDir, GRAPH) {
            JsonTable.writeAll(
                it,
                listOf(
                    JsonTable.Table("nodes", GraphRows.NODE_HEADERS, graph.nodes),
                    JsonTable.Table("edges", GraphRows.EDGE_HEADERS, graph.edges),
                    JsonTable.Table("pairs", PackagePairs.HEADERS, PackagePairs.of(result))
                )
            )
        }
        return graph.shards.entries.sortedBy { it.key }.map { (index, shard) ->
            writer.writeTables(
                "graph",
                index,
                packages[index],
                listOf(
                    JsonTable.Table("classes", GraphRows.CLASS_HEADERS, shard.classes),
                    JsonTable.Table("edges", GraphRows.CLASS_EDGE_HEADERS, shard.edges),
                    JsonTable.Table("external", GraphRows.EXTERNAL_HEADERS, shard.external)
                ),
                shard.classes.size
            )
        }
    }

    private fun encode(content: JsonObject): String = Json.encodeToString(JsonObject.serializer(), content)

    companion object {
        const val DATA_DIR = "report/data"
        private const val REPORT_DIR = "report"
        private const val LEGEND = "legend"
        private const val GRAPH = "graph"
        private const val SCORING = "scoring"

        // Too big for one script on a large JAR and used by no page as a whole; the pages read shards instead (D6).
        private val NOT_WRITTEN = setOf("external-dependencies", "synthetic-methods")

        // One script per package instead of one for the JAR, see ShardWriter
        private val SHARDED = listOf("methods", "class-dependencies")
    }
}
