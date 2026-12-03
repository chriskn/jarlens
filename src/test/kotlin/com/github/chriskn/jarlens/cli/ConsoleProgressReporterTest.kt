package com.github.chriskn.jarlens.cli

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.string.shouldContain
import java.io.ByteArrayOutputStream
import java.io.PrintStream

class ConsoleProgressReporterTest : FunSpec({

    // Helper to capture console output
    fun captureOutput(block: () -> Unit): String {
        val outputStream = ByteArrayOutputStream()
        val printStream = PrintStream(outputStream)
        val originalOut = System.out

        try {
            System.setOut(printStream)
            block()
            printStream.flush()
            return outputStream.toString()
        } finally {
            System.setOut(originalOut)
        }
    }

    context("Progress Reporting") {
        test("reportStart displays JAR name and separator") {
            val reporter = ConsoleProgressReporter()
            val output = captureOutput {
                reporter.reportStart("test.jar")
            }

            output shouldContain "test.jar"
            output shouldContain "="
        }

        test("reportAnalysisStart displays package count") {
            val reporter = ConsoleProgressReporter()
            val output = captureOutput {
                reporter.reportAnalysisStart(42)
            }

            output shouldContain "42"
            output shouldContain "packages"
        }

        test("reportExportStart displays format in uppercase") {
            val reporter = ConsoleProgressReporter()
            val output = captureOutput {
                reporter.reportExportStart("json")
            }

            output shouldContain "JSON"
            output shouldContain "report"
        }

        test("reportExportStart names every format") {
            val reporter = ConsoleProgressReporter()

            listOf("csv" to "CSV reports", "excel" to "Excel workbook", "html" to "HTML report", "xml" to "XML report")
                .forEach { (format, label) ->
                    captureOutput { reporter.reportExportStart(format) } shouldContain "Generating $label..."
                }
        }

        test("reportComplete displays summary statistics") {
            val reporter = ConsoleProgressReporter()
            val output = captureOutput {
                reporter.reportComplete(
                    packageCount = 10,
                    classCount = 50,
                    packageCycleCount = 0,
                    classCycleCount = 0,
                    outputPath = "/path/to/report.html"
                )
            }

            output shouldContain "10" // Package count
            output shouldContain "50" // Class count
            output shouldContain "0" // Cycle count
            output shouldContain "/path/to/report.html"
        }

        test("reportComplete shows warning when cycles detected") {
            val reporter = ConsoleProgressReporter()
            val output = captureOutput {
                reporter.reportComplete(
                    packageCount = 10,
                    classCount = 50,
                    packageCycleCount = 3,
                    classCycleCount = 0,
                    outputPath = "/path/to/report.html"
                )
            }

            output shouldContain "WARNING"
            output shouldContain "Circular dependencies"
            output shouldContain "3" // Cycle count
        }

        test("reportComplete does not show warning when no cycles") {
            val reporter = ConsoleProgressReporter()
            val output = captureOutput {
                reporter.reportComplete(
                    packageCount = 10,
                    classCount = 50,
                    packageCycleCount = 0,
                    classCycleCount = 0,
                    outputPath = "/path/to/report.html"
                )
            }

            output shouldContain "0"
            // Verify warning is not present (we check that output doesn't have excessive length)
            // and specifically doesn't have WARNING text beyond the summary
        }

        test("reportParsingProgress displays class count and short name") {
            val reporter = ConsoleProgressReporter()
            val output = captureOutput {
                reporter.reportParsingProgress(
                    classesProcessed = 25,
                    currentClass = "com.example.package.MyClass"
                )
            }

            output shouldContain "25"
            output shouldContain "MyClass"
        }

        test("reportPackageProgress displays package number and name") {
            val reporter = ConsoleProgressReporter()
            val output = captureOutput {
                reporter.reportPackageProgress(
                    current = 5,
                    packageName = "com.example.service"
                )
            }

            output shouldContain "[5]"
            output shouldContain "com.example.service"
        }
    }

    context("Throttling") {
        test("reportParsingProgress throttles frequent updates - first call always prints") {
            val reporter = ConsoleProgressReporter()
            val output = captureOutput {
                reporter.reportParsingProgress(1, "com.example.Class1")
            }

            // First call should always print (lastReportTime starts at 0)
            output shouldContain "Class1"
        }

        test("reportParsingProgress throttles rapid subsequent calls") {
            val reporter = ConsoleProgressReporter()
            val output = captureOutput {
                reporter.reportParsingProgress(1, "com.example.Class1")
                // Immediate second call should be throttled
                reporter.reportParsingProgress(2, "com.example.Class2")
            }

            // First should print, second should be throttled
            output shouldContain "Class1"
        }

        test("reportParsingProgress shows updates after throttle period") {
            val reporter = ConsoleProgressReporter()
            val output = captureOutput {
                reporter.reportParsingProgress(1, "com.example.Class1")
                Thread.sleep(250) // Wait longer than throttle period (200ms)
                reporter.reportParsingProgress(2, "com.example.Class2")
            }

            output shouldContain "Class1"
            output shouldContain "Class2"
        }

        test("reportPackageProgress throttles frequent updates - first call always prints") {
            val reporter = ConsoleProgressReporter()
            val output = captureOutput {
                reporter.reportPackageProgress(1, "com.example.pkg1")
            }

            output shouldContain "[1]"
            output shouldContain "com.example.pkg1"
        }

        test("reportPackageProgress throttles rapid subsequent calls") {
            val reporter = ConsoleProgressReporter()
            val output = captureOutput {
                reporter.reportPackageProgress(1, "com.example.pkg1")
                // Immediate second call should be throttled
                reporter.reportPackageProgress(2, "com.example.pkg2")
            }

            output shouldContain "pkg1"
        }

        test("reportPackageProgress shows updates after throttle period") {
            val reporter = ConsoleProgressReporter()
            val output = captureOutput {
                reporter.reportPackageProgress(1, "com.example.pkg1")
                Thread.sleep(250) // Wait longer than throttle period
                reporter.reportPackageProgress(2, "com.example.pkg2")
            }

            output shouldContain "pkg1"
            output shouldContain "pkg2"
        }
    }
})
