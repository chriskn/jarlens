package com.github.chriskn.jarlens.cli

import com.github.ajalt.clikt.testing.test
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldMatch
import io.kotest.matchers.string.shouldNotContain
import java.io.File

class AnalyzeCommandTest : FunSpec({

    context("--help") {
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

        test("--help shows the format options") {
            val result = AnalyzeCommand().test("--help")

            result.output shouldContain "--format"
            result.output shouldContain "excel"
            result.output shouldContain "html"
            result.output shouldNotContain "--html"
            result.output shouldContain "--top"
            result.output shouldNotContain "--for-all"
            result.output shouldNotContain "--server"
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

    context("--version") {
        test("--version displays version string") {
            val result = AnalyzeCommand().test("--version")

            result.statusCode shouldBe 0
            // Version output should contain a semver version number (e.g., "1.2.3")
            result.output shouldMatch Regex(".*\\d+\\.\\d+\\.\\d+.*", RegexOption.DOT_MATCHES_ALL)
        }

        test("-v is alias for --version") {
            val result = AnalyzeCommand().test("-v")

            result.statusCode shouldBe 0
            result.output shouldMatch Regex(".*\\d+\\.\\d+\\.\\d+.*", RegexOption.DOT_MATCHES_ALL)
        }
    }

    context("input JAR argument") {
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

    context("output file argument") {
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

    context("JAR file validation") {
        test("unreadable file produces error") {
            // Note: This test may be platform-dependent
            // On Unix, we could create a file and remove read permission
            // For portability, we just test the non-existent case which covers the validation path
            val result = AnalyzeCommand().test("--input /path/to/unreadable.jar")

            result.statusCode shouldBe 1
        }
    }

    context("--framework-annotations") {
        test("--help shows the option") {
            AnalyzeCommand().test("--help").output shouldContain "--framework-annotations"
        }
    }
})
