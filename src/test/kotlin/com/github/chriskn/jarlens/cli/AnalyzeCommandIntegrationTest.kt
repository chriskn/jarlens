package com.github.chriskn.jarlens.cli

import com.github.ajalt.clikt.testing.test
import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.JarFixture
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import io.kotest.matchers.collections.shouldNotContain as shouldNotContainElement

/** The command on a fixture JAR and the old JAR: what it writes and prints, and the errors of a run. */
class AnalyzeCommandIntegrationTest : FunSpec({

    context("format options") {
        val jarPath = JarFixture.JAR_PATH.replace('\\', '/')

        fun outputDir(): File = File.createTempFile("out", "").apply { delete() }

        fun run(args: String, out: File) =
            AnalyzeCommand().test("--input $jarPath --output-dir ${out.absolutePath.replace('\\', '/')} $args")

        fun files(out: File): Set<String> = out.listFiles().orEmpty().map { it.name }.toSet()

        test("--format takes csv, excel and json, also several") {
            AnalyzeCommand().test("--format csv --help").statusCode shouldBe 0
            AnalyzeCommand().test("--format csv,excel,json --help").statusCode shouldBe 0
            AnalyzeCommand().test("-f JSON --help").statusCode shouldBe 0
        }

        test("without options the CSV files and the HTML report are written, with the cycles and the legend") {
            val out = outputDir()

            val result = run("", out)

            result.statusCode shouldBe 0
            files(out) shouldBe setOf(
                "packages.csv", "classes.csv", "methods.csv", "violations.csv", "summary.csv", "metrics-legend.csv",
                "package-dependencies.csv", "class-dependencies.csv", "cycle-components.csv", "cycle-members.csv",
                "cycle-back-edges.csv", "external-dependencies.csv", "nodes.csv", "synthetic-methods.csv",
                "package-cycles.txt",
                "class-cycles.txt", "report"
            )
            out.deleteRecursively()
        }

        test("the statistics and the list of files go to stdout") {
            val out = outputDir()
            val captured = java.io.ByteArrayOutputStream()
            val original = System.out
            System.setOut(java.io.PrintStream(captured, true, Charsets.UTF_8))
            try {
                run("--format csv", out).statusCode shouldBe 0
            } finally {
                System.setOut(original)
            }

            val text = captured.toString(Charsets.UTF_8)
            text shouldContain "Analysis complete!"
            text shouldContain "Reports generated in: ${out.absolutePath}"
            text shouldContain "  summary.csv"
            text shouldNotContain "summary.json"
            out.deleteRecursively()
        }

        test("excel, json and html are chosen with --format") {
            val out = outputDir()

            val result = run("--format excel,html", out)

            result.statusCode shouldBe 0
            files(out) shouldBe setOf("metrics.xlsx", "report")
            out.deleteRecursively()
        }

        test("--html is not an option") {
            val out = outputDir()

            run("--html", out).statusCode shouldNotBe 0

            files(out) shouldBe emptySet()
            out.deleteRecursively()
        }

        test("json is a format of its own, not a default") {
            val out = outputDir()

            run("--format json", out).statusCode shouldBe 0

            files(out) shouldContain "summary.json"
            files(out) shouldNotContainElement "packages.csv"
            files(out) shouldNotContainElement "report"
            out.deleteRecursively()
        }

        test("html writes the folder report with its pages and data, and report is no format") {
            val out = outputDir()

            run("--format html", out).statusCode shouldBe 0

            File(out, "report/index.html").exists() shouldBe true
            File(out, "report/data/summary.js").exists() shouldBe true
            File(out, "report/data/legend.js").exists() shouldBe true
            files(out) shouldBe setOf("report")
            run("--format report", outputDir()).statusCode shouldNotBe 0
            out.deleteRecursively()
        }

        test("an unknown format is a usage error and nothing is written") {
            val out = outputDir()

            val result = run("--format csv,xml", out)

            result.statusCode shouldBe 1
            result.stderr shouldContain "Invalid value for --format: 'xml'"
            out.exists() shouldBe false
        }

        test("--top sets the length of the top lists, from 1 to 100") {
            val out = outputDir()

            run("--top 2 --format json", out).statusCode shouldBe 0

            val summary = Json.parseToJsonElement(File(out, "summary.json").readText()).jsonObject
            summary.getValue("provenance").jsonObject.getValue("top").jsonPrimitive.int shouldBe 2
            summary.getValue("topMethods").jsonArray.size shouldBe 2
            listOf("cycleHubs", "zoneOfPain", "mostDependent").forEach { key ->
                (summary.getValue(key).jsonArray.size <= 2) shouldBe true
            }
            out.deleteRecursively()
        }

        test("--top outside 1 to 100 is a usage error") {
            listOf("0", "101", "-3", "many").forEach { value ->
                val result = AnalyzeCommand().test("--input $jarPath --top $value")

                result.statusCode shouldBe 1
                result.stderr shouldContain "--top"
            }
            AnalyzeCommand().test("--top 1 --help").statusCode shouldBe 0
            AnalyzeCommand().test("--top 100 --help").statusCode shouldBe 0
        }

        test("--for, --for-all and --server are not options") {
            listOf("--for human", "-f human --for app", "--for-all", "--server").forEach { args ->
                val result = AnalyzeCommand().test("--input $jarPath $args")

                result.statusCode shouldBe 1
            }
        }
    }

    context("--framework-annotations") {
        fun annotationFile(text: String) = File.createTempFile("annotations", ".txt").apply {
            deleteOnExit()
            writeText(text)
        }

        test("adds the prefixes of the file to the bundled list") {
            val jar = FixtureJar.build(
                listOf("fixtures/framework"),
                resources = mapOf("META-INF/services/fixtures.framework.Plugin" to "fixtures.framework.JsonPlugin")
            ).absolutePath.replace('\\', '/')
            val output = File.createTempFile("out", "").apply { delete() }
            val annotations = annotationFile("# project wiring\nclass fixtures/framework/Marker\n")
                .absolutePath.replace('\\', '/')

            val result = AnalyzeCommand().test(
                "--input $jar --output-dir ${output.absolutePath.replace('\\', '/')} --format csv " +
                    "--framework-annotations $annotations"
            )

            withClue(result.stderr + result.output) { result.statusCode shouldBe 0 }
            val classes = File(output, "classes.csv").readText()
            classes shouldContain "annotation:Marker"
            classes shouldContain "services"
            output.deleteRecursively()
        }

        test("a bad line is an error naming the file and line") {
            val annotations = annotationFile("class com/acme/Wired\nkind com/acme/Other\n")
            val jarPath = JarFixture.JAR_PATH.replace('\\', '/')

            val result = AnalyzeCommand().test(
                "--input $jarPath --framework-annotations ${annotations.absolutePath.replace('\\', '/')}"
            )

            result.statusCode shouldBe 1
            result.stderr shouldContain "${annotations.name}:2"
        }
    }

    context("output directory I/O errors") {
        test("output path under existing file cannot be created and produces actionable error") {
            // A path like /tmp/abc.tmp/subdir cannot be mkdir'd because abc.tmp is a file
            val existingFile = File.createTempFile("output", ".tmp")
            try {
                val jarPath = JarFixture.JAR_PATH.replace('\\', '/')
                val invalidOutputPath = "${existingFile.absolutePath}/subdir".replace('\\', '/')
                val result = AnalyzeCommand().test("--input $jarPath --output-dir $invalidOutputPath")
                result.statusCode shouldBe 1
                result.stderr shouldContain "Cannot create output directory"
            } finally {
                existingFile.delete()
            }
        }

        test("a file named report in the output directory is a failed write, not a stack trace") {
            val out = Files.createTempDirectory("blocked-report").toFile().apply { deleteOnExit() }
            File(out, "report").writeText("in the way")
            val jarPath = JarFixture.JAR_PATH.replace('\\', '/')
            val outPath = out.absolutePath.replace(File.separatorChar, '/')

            val result = AnalyzeCommand().test("--input $jarPath --output-dir $outPath --format html")

            result.statusCode shouldBe 1
            result.stderr shouldContain "Failed to write report to"
            result.stderr shouldContain "Cannot create output directory"
            out.deleteRecursively()
        }
    }

    context("a --thresholds file with an old name") {
        test("is read, and the run says on stderr that the name is out of date") {
            val thresholds = File.createTempFile("thresholds", ".yaml").apply {
                deleteOnExit()
                writeText("reviewCandidates:\n  hotspotMethodCc: \">= 30\"\n")
            }
            val out = File.createTempFile("out", "").apply { delete() }
            val jarPath = JarFixture.JAR_PATH.replace('\\', '/')

            val result = AnalyzeCommand().test(
                "--input $jarPath --output-dir ${out.absolutePath.replace('\\', '/')} --format json " +
                    "--thresholds ${thresholds.absolutePath.replace('\\', '/')}"
            )

            result.statusCode shouldBe 0
            result.stderr shouldContain "reviewCandidates.hotspotMethodCc is now reviewCandidates.topMethodCc"
            out.deleteRecursively()
        }
    }
})
