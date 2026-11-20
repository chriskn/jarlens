package com.jarlens.export

import com.jarlens.testdata.anAnalysisResult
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
                "packages.csv", "classes.csv", "methods.csv", "metrics-legend.csv", "package-cycles.txt",
                "class-cycles.txt"
            ),
            XlsxReportWriter() to listOf("metrics.xlsx"),
            HtmlReportGenerator() to listOf("report.html"),
            JsonExporter() to listOf("app-data.json"),
            LlmJsonExporter() to listOf("analysis.json"),
            MultiFileReportGenerator() to listOf("index.html", "data/*.json")
        ).forEach { (writer, names) ->
            val (files, dir) = written(writer)
            files shouldBe names
            files.filterNot { it.contains('*') }.forEach { File(dir, it).exists() shouldBe true }
        }
    }
})
