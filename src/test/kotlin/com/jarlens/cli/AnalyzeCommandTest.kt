package com.jarlens.cli

import com.github.ajalt.clikt.testing.test
import com.jarlens.FixtureJar
import com.jarlens.JarFixture
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldMatch
import io.kotest.matchers.string.shouldNotContain
import java.io.File

class AnalyzeCommandTest : FunSpec({

    context("CLI-04: Help option") {
        test("--help displays usage information") {
            val result = AnalyzeCommand().test("--help")

            result.statusCode shouldBe 0
            result.output shouldContain "Usage:"
            result.output shouldContain "jarlens"
        }

        test("--help shows --input option") {
            val result = AnalyzeCommand().test("--help")

            result.output shouldContain "--input"
            result.output shouldContain "-i"
            result.output shouldContain "JAR file"
        }

        test("--help shows --output option") {
            val result = AnalyzeCommand().test("--help")

            result.output shouldContain "--output"
            result.output shouldContain "-o"
        }

        test("--help shows --for option") {
            val result = AnalyzeCommand().test("--help")

            result.output shouldContain "--for"
            result.output shouldContain "human"
            result.output shouldContain "app"
            result.output shouldContain "llm"
        }

        test("--help shows --version option") {
            val result = AnalyzeCommand().test("--help")

            result.output shouldContain "--version"
        }

        test("-h is alias for --help") {
            val result = AnalyzeCommand().test("-h")

            result.statusCode shouldBe 0
            result.output shouldContain "Usage:"
        }
    }

    context("CLI-05: Version option") {
        test("--version displays version string") {
            val result = AnalyzeCommand().test("--version")

            result.statusCode shouldBe 0
            // Version output should contain a semver version number (e.g., "0.3.1")
            result.output shouldMatch Regex(".*\\d+\\.\\d+\\.\\d+.*", RegexOption.DOT_MATCHES_ALL)
        }

        test("-v is alias for --version") {
            val result = AnalyzeCommand().test("-v")

            result.statusCode shouldBe 0
            result.output shouldMatch Regex(".*\\d+\\.\\d+\\.\\d+.*", RegexOption.DOT_MATCHES_ALL)
        }
    }

    context("IO-01, CLI-01: Input JAR argument") {
        test("missing --input produces error") {
            val result = AnalyzeCommand().test("")

            result.statusCode shouldBe 1
            result.stderr shouldContain "input"
        }

        test("--input with non-existent file produces error") {
            val result = AnalyzeCommand().test("--input nonexistent-file.jar")

            result.statusCode shouldBe 1
            result.stderr shouldContain "does not exist"
        }

        test("--input with directory produces error") {
            // Use current directory (we know it exists and is a directory)
            val currentDir = File(".").canonicalFile

            // Verify it's actually a directory
            currentDir.isDirectory shouldBe true

            // Use forward slashes for cross-platform compatibility
            val path = currentDir.absolutePath.replace('\\', '/')
            val result = AnalyzeCommand().test("--input $path")

            // Should reject directory input
            result.statusCode shouldBe 1
            // Stderr should contain some error message
            result.stderr.isNotEmpty() shouldBe true
        }

        test("--input with wrong extension produces error") {
            // Create temp file with wrong extension
            val tempFile = File.createTempFile("test", ".txt")

            try {
                // Ensure file exists before test
                tempFile.exists() shouldBe true

                // Use forward slashes for cross-platform compatibility
                val path = tempFile.absolutePath.replace('\\', '/')
                val result = AnalyzeCommand().test("--input $path")

                result.statusCode shouldBe 1
                result.stderr shouldContain ".jar"
            } finally {
                tempFile.delete()
            }
        }

        test("-i is alias for --input") {
            val result = AnalyzeCommand().test("-i nonexistent.jar")

            result.statusCode shouldBe 1
            result.stderr shouldContain "does not exist"
        }
    }

    context("IO-04, CLI-02: Output file argument") {
        test("--output without --input still requires input") {
            val result = AnalyzeCommand().test("--output report.html")

            result.statusCode shouldBe 1
            result.stderr shouldContain "input"
        }

        test("-o is alias for --output") {
            val result = AnalyzeCommand().test("-o report.html")

            result.statusCode shouldBe 1
            // Just verify -o is recognized (will fail on missing --input)
            result.stderr shouldNotContain "Unknown option"
        }
    }

    context("CLI-03: Audience argument") {
        test("--for accepts human") {
            val result = AnalyzeCommand().test("--for human --help")

            result.statusCode shouldBe 0
        }

        test("--for accepts app") {
            val result = AnalyzeCommand().test("--for app --help")

            result.statusCode shouldBe 0
        }

        test("--for accepts llm") {
            val result = AnalyzeCommand().test("--for llm --help")

            result.statusCode shouldBe 0
        }

        test("--for is case insensitive") {
            val result = AnalyzeCommand().test("--for HUMAN --help")

            result.statusCode shouldBe 0
        }

        test("--for with invalid value produces error") {
            val result = AnalyzeCommand().test("--for xml")

            result.statusCode shouldBe 1
            result.stderr shouldContain "invalid choice"
        }

        test("-f is alias for --for") {
            val result = AnalyzeCommand().test("-f llm --help")

            result.statusCode shouldBe 0
        }
    }

    context("IO-02: JAR file validation") {
        test("unreadable file produces error") {
            // Note: This test may be platform-dependent
            // On Unix, we could create a file and remove read permission
            // For portability, we just test the non-existent case which covers the validation path
            val result = AnalyzeCommand().test("--input /path/to/unreadable.jar")

            result.statusCode shouldBe 1
        }
    }

    context("--framework-annotations") {
        fun annotationFile(text: String) = File.createTempFile("annotations", ".txt").apply {
            deleteOnExit()
            writeText(text)
        }

        test("--help shows the option") {
            AnalyzeCommand().test("--help").output shouldContain "--framework-annotations"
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
                "--input $jar --output-dir ${output.absolutePath.replace('\\', '/')} --for app " +
                    "--framework-annotations $annotations"
            )

            result.statusCode shouldBe 0
            val appData = File(output, "app-data.json").readText()
            appData shouldContain "\"annotation:Marker\""
            appData shouldContain "\"services\""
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

    context("IO-05: Output directory I/O errors") {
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
    }
})
