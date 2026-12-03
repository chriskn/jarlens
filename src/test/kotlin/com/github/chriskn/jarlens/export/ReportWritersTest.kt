package com.github.chriskn.jarlens.export

import com.github.chriskn.jarlens.export.html.HtmlReportGenerator
import com.github.chriskn.jarlens.export.json.JsonReportWriter
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.export.table.excel.XlsxReportWriter
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.File
import java.nio.file.Files

class ReportWritersTest : FunSpec({

    val result = anAnalysisResult()

    fun written(writer: ReportWriter): Pair<List<String>, File> {
        val dir = Files.createTempDirectory("writer").toFile().apply { deleteOnExit() }
        return writer.write(result, dir) to dir
    }

    test("each writer reports the files it wrote, and they exist") {
        mapOf(
            CsvExporter() to listOf(
                "packages.csv", "classes.csv", "methods.csv", "violations.csv", "package-dependencies.csv",
                "class-dependencies.csv", "cycle-components.csv", "cycle-members.csv",
                "cycle-back-edges.csv", "external-dependencies.csv", "nodes.csv", "synthetic-methods.csv",
                "summary.csv",
                "metrics-legend.csv",
                "package-cycles.txt",
                "class-cycles.txt"
            ),
            XlsxReportWriter() to listOf("metrics.xlsx"),
            HtmlReportGenerator() to listOf("report.html"),
            JsonReportWriter() to listOf(
                "summary.json", "violations.json", "packages.json", "classes.json", "methods.json",
                "package-dependencies.json", "class-dependencies.json", "cycle-components.json", "cycle-members.json",
                "cycle-back-edges.json", "external-dependencies.json", "nodes.json",
                "synthetic-methods.json"
            )
        ).forEach { (writer, names) ->
            val (files, dir) = written(writer)
            files shouldBe names
            files.forEach { File(dir, it).exists() shouldBe true }
        }
    }
})
