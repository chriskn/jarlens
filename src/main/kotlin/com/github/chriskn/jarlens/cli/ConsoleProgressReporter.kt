package com.github.chriskn.jarlens.cli

/**
 * Simple console-based progress reporter.
 * Uses println for output, throttles frequent updates to avoid console flooding.
 */
class ConsoleProgressReporter : ProgressReporter {
    private var lastReportTime = 0L

    override fun reportStart(jarName: String) {
        println()
        println("Analyzing JAR: $jarName")
        println("=".repeat(SEPARATOR_LENGTH))
    }

    companion object {
        private const val SEPARATOR_LENGTH = 60
        private const val THROTTLE_MS = 200L // Minimum time between progress updates in milliseconds
    }

    override fun reportParsingProgress(classesProcessed: Int, currentClass: String) {
        val now = System.currentTimeMillis()
        if (now - lastReportTime >= THROTTLE_MS) {
            // Extract short class name for cleaner output
            val shortName = currentClass.substringAfterLast('.')
            println("  Parsing classes... ($classesProcessed processed) - $shortName")
            lastReportTime = now
        }
    }

    override fun reportAnalysisStart(packageCount: Int) {
        println()
        println("Analyzing $packageCount packages...")
    }

    override fun reportPackageProgress(current: Int, packageName: String) {
        val now = System.currentTimeMillis()
        if (now - lastReportTime >= THROTTLE_MS) {
            println("  [$current] $packageName")
            lastReportTime = now
        }
    }

    override fun reportExportStart(format: String) {
        println()
        val label = when (format.lowercase()) {
            "csv" -> "CSV reports"
            "excel" -> "Excel workbook"
            "json" -> "JSON reports"
            "html" -> "HTML report"
            else -> "${format.uppercase()} report"
        }
        println("Generating $label...")
    }

    override fun reportComplete(
        packageCount: Int,
        classCount: Int,
        packageCycleCount: Int,
        classCycleCount: Int,
        outputPath: String
    ) {
        println()
        println("=".repeat(SEPARATOR_LENGTH))
        println("Analysis Summary")
        println("=".repeat(SEPARATOR_LENGTH))
        println()
        println("  Packages analyzed:       $packageCount")
        println("  Classes found:           $classCount")
        println("  Package cycles detected: $packageCycleCount")
        println("  Class cycles detected:   $classCycleCount")

        if (packageCycleCount > 0 || classCycleCount > 0) {
            println()
            println("  WARNING: Circular dependencies detected!")
            println("  Review the report to identify and resolve cycles.")
        }

        println()
        println("=".repeat(SEPARATOR_LENGTH))
        println("Report saved to: $outputPath")
        println()
    }
}
