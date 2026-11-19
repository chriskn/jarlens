package com.jarlens.export

import com.github.doyaaaaaken.kotlincsv.dsl.csvWriter
import com.jarlens.model.AnalysisResult
import com.jarlens.model.MetricMetadata
import com.jarlens.model.ValueDescriptor
import com.jarlens.model.Visibility
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * Exports analysis results to CSV and TXT formats.
 * Creates four CSV files (packages, classes, summary, health) and one TXT file (cycles).
 * NaN values are formatted as "N/A" for spreadsheet compatibility.
 */
class CsvExporter {
    companion object {
        private const val SEPARATOR_LENGTH = 60
        const val LEGEND_FILE = "metrics-legend.csv"

        // Column header -> description. Descriptions go to metrics-legend.csv, not into the data files,
        // so packages.csv and classes.csv stay machine-readable (header row + data rows only).
        private val PACKAGE_COLUMNS: List<Pair<String, String>> = listOf(
            "Package" to "Fully qualified package name",
            MetricMetadata.CLASS_COUNT.column(),
            MetricMetadata.PUBLIC_CLASS_COUNT.column(),
            "Protected Classes" to "Number of protected classes",
            "Package-Private Classes" to "Number of package-private classes",
            "Private Classes" to "Number of private classes",
            MetricMetadata.INTERNAL_DEPENDENCIES.column(),
            MetricMetadata.RELATIONAL_COHESION.column(),
            MetricMetadata.AVG_CLASS_WMC.column(),
            MetricMetadata.MAX_CLASS_WMC.column(),
            MetricMetadata.AVG_LCOM4.column(),
            MetricMetadata.MAX_METHOD_CC_PKG.column(),
            MetricMetadata.TOTAL_INSTRUCTION_COUNT_PKG.column(),
            MetricMetadata.AVG_INSTRUCTION_COUNT_PKG.column(),
            MetricMetadata.MAX_INSTRUCTION_COUNT_PKG.column(),
            MetricMetadata.AFFERENT_COUPLING_PKG.column(),
            MetricMetadata.EFFERENT_COUPLING_PKG.column(),
            MetricMetadata.TOTAL_COUPLING_PKG.column(),
            MetricMetadata.INSTABILITY_PKG.column(),
            MetricMetadata.ABSTRACTNESS.column(),
            MetricMetadata.DISTANCE.column(),
            MetricMetadata.PKG_CYCLE_COUNT.csvHeader to
                "Number of package-level dependency cycles this package participates in " +
                "(listed in package-cycles.txt). Zero is ideal.",
            MetricMetadata.DATA_CLASS_SHARE.column()
        )

        private val CLASS_COLUMNS: List<Pair<String, String>> = listOf(
            "Class" to "Fully qualified class name",
            "Package" to "Package of the class",
            MetricMetadata.INSTABILITY_CLASS.column(),
            MetricMetadata.AFFERENT_COUPLING_CLASS.column(),
            MetricMetadata.EFFERENT_COUPLING_CLASS.column(),
            MetricMetadata.METHOD_COUNT.column(),
            MetricMetadata.PUBLIC_METHOD_COUNT.column(),
            "Protected Methods" to "Number of protected methods",
            "Package-Private Methods" to "Number of package-private methods",
            "Private Methods" to "Number of private methods",
            MetricMetadata.WEIGHTED_METHODS_PER_CLASS.column(),
            MetricMetadata.AVG_METHOD_COMPLEXITY.column(),
            MetricMetadata.MAX_METHOD_COMPLEXITY.column(),
            MetricMetadata.LCOM4.column(),
            MetricMetadata.AVG_METHOD_PARAMETER_COUNT.column(),
            MetricMetadata.MAX_METHOD_PARAMETER_COUNT.column(),
            MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS.column(),
            MetricMetadata.MAX_STACK_CLASS.column(),
            MetricMetadata.MAX_LOCALS_CLASS.column(),
            MetricMetadata.RESPONSE_FOR_CLASS.column(),
            MetricMetadata.COUPLING_BETWEEN_OBJECTS.column(),
            MetricMetadata.TIGHT_CLASS_COHESION.column(),
            MetricMetadata.INTERNAL_COUPLING.column(),
            ValueDescriptor.CLASS_VISIBILITY.column(),
            ValueDescriptor.CLASS_TYPE.column(),
            MetricMetadata.DEPTH_OF_INHERITANCE.column(),
            MetricMetadata.NUMBER_OF_CHILDREN.column(),
            MetricMetadata.CONSTRUCTOR_COUNT.column(),
            MetricMetadata.GETTER_COUNT.column(),
            MetricMetadata.SETTER_COUNT.column(),
            MetricMetadata.FACTORY_COUNT.column(),
            MetricMetadata.DELEGATE_COUNT.column(),
            MetricMetadata.ACCESSOR_RATIO.column(),
            MetricMetadata.DELEGATION_RATIO.column(),
            MetricMetadata.ATFD_CLASS.column(),
            MetricMetadata.ATFD_CLASSES.column(),
            MetricMetadata.CLASS_CYCLE_COUNT.csvHeader to
                "Number of class-level dependency cycles this class participates in " +
                "(listed in class-cycles.txt). Zero is ideal.",
            ValueDescriptor.FRAMEWORK_INSTANTIATED.column(),
            ValueDescriptor.CLASS_KIND.column(),
            MetricMetadata.GENERATED_METHOD_COUNT.column(),
            MetricMetadata.ATFD_RESOLVED_CLASS.column(),
            MetricMetadata.ATFD_CLASSES_RESOLVED.column()
        )
    }

    /**
     * Result object containing paths to all generated files.
     */
    data class CsvExportResult(
        val packagesPath: String,
        val classesPath: String,
        val methodsPath: String,
        val packageCyclesPath: String,
        val classCyclesPath: String,
        val excelPath: String,
        val legendPath: String
    )

    /**
     * Export analysis result to CSV, TXT, and Excel files in a directory.
     * Generates files in the output directory:
     * - packages.csv: package-level metrics
     * - classes.csv: class-level metrics
     * - methods.csv: one row per method
     * - package-cycles.txt: package-level circular dependencies
     * - class-cycles.txt: class-level circular dependencies
     * - metrics.xlsx: Excel workbook with all data in separate sheets
     * - metrics-legend.csv: description of every column of packages.csv, classes.csv and methods.csv
     * @param result The successful analysis result to export
     * @param outputDir Directory to write files to
     * @return CsvExportResult containing paths to all generated files
     */
    fun export(result: AnalysisResult.Success, outputDir: String, jarName: String): CsvExportResult {
        val dir = File(outputDir)
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("Cannot create output directory: ${dir.absolutePath}")
        }

        val packagesPath = File(dir, "packages.csv").absolutePath
        val classesPath = File(dir, "classes.csv").absolutePath
        val methodsPath = File(dir, "methods.csv").absolutePath
        val packageCyclesPath = File(dir, "package-cycles.txt").absolutePath
        val classCyclesPath = File(dir, "class-cycles.txt").absolutePath

        // Write packages CSV
        csvWriter().open(packagesPath) {
            this@CsvExporter.writePackageMetrics(this, result)
        }

        // Write classes CSV
        csvWriter().open(classesPath) {
            this@CsvExporter.writeClassMetrics(this, result)
        }

        // Write methods CSV
        csvWriter().open(methodsPath) {
            this@CsvExporter.writeMethodMetrics(this, result)
        }

        // Write column descriptions
        val legendPath = File(dir, LEGEND_FILE).absolutePath
        csvWriter().open(legendPath) {
            writeRow("File", "Column", "Description")
            PACKAGE_COLUMNS.forEach { (column, description) -> writeRow("packages.csv", column, description) }
            CLASS_COLUMNS.forEach { (column, description) -> writeRow("classes.csv", column, description) }
            MethodRows.COLUMNS.forEach { (column, description) -> writeRow("methods.csv", column, description) }
        }

        // Write package cycles TXT
        writePackageCyclesToFile(result, packageCyclesPath)

        // Write class cycles TXT
        writeClassCyclesToFile(result, classCyclesPath)

        // Generate Excel workbook
        val excelPath = File(dir, "metrics.xlsx").absolutePath
        val summary = JarSummaryCalculator.calculate(result, jarName)
        val health = HealthScoreCalculator.calculate(summary, result)
        ExcelExporter().export(result, summary, health, excelPath)

        return CsvExportResult(
            packagesPath,
            classesPath,
            methodsPath,
            packageCyclesPath,
            classCyclesPath,
            excelPath,
            legendPath
        )
    }

    private fun writeMethodMetrics(
        writer: com.github.doyaaaaaken.kotlincsv.client.ICsvFileWriter,
        result: AnalysisResult.Success
    ) = writer.run {
        writeRow(MethodRows.HEADERS)
        MethodRows.rows(result).forEach { row ->
            writeRow(row.map { value -> if (value is Double) formatMetric(value) else value })
        }
    }

    @Suppress("LongMethod")
    private fun writePackageMetrics(
        writer: com.github.doyaaaaaken.kotlincsv.client.ICsvFileWriter,
        result: AnalysisResult.Success
    ) = writer.run {
        writeRow(PACKAGE_COLUMNS.map { it.first })
        result.packages.forEach { pkg ->
            val values = result.valuesOf(pkg)
            writeRow(
                pkg.name,
                values.int(MetricMetadata.CLASS_COUNT),
                values.int(MetricMetadata.PUBLIC_CLASS_COUNT),
                values.int(MetricMetadata.PROTECTED_CLASS_COUNT),
                values.int(MetricMetadata.PACKAGE_PRIVATE_CLASS_COUNT),
                values.int(MetricMetadata.PRIVATE_CLASS_COUNT),
                values.int(MetricMetadata.INTERNAL_DEPENDENCIES),
                formatMetric(values[MetricMetadata.RELATIONAL_COHESION]),
                formatMetric(values[MetricMetadata.AVG_CLASS_WMC]),
                values.int(MetricMetadata.MAX_CLASS_WMC),
                formatMetric(values[MetricMetadata.AVG_LCOM4]),
                values.int(MetricMetadata.MAX_METHOD_CC_PKG),
                values.int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_PKG),
                formatMetric(values[MetricMetadata.AVG_INSTRUCTION_COUNT_PKG]),
                values.int(MetricMetadata.MAX_INSTRUCTION_COUNT_PKG),
                values.int(MetricMetadata.AFFERENT_COUPLING_PKG),
                values.int(MetricMetadata.EFFERENT_COUPLING_PKG),
                values.int(MetricMetadata.TOTAL_COUPLING_PKG),
                formatMetric(values[MetricMetadata.INSTABILITY_PKG]),
                formatMetric(values[MetricMetadata.ABSTRACTNESS]),
                formatMetric(values[MetricMetadata.DISTANCE]),
                values.int(MetricMetadata.PKG_CYCLE_COUNT),
                formatMetric(values[MetricMetadata.DATA_CLASS_SHARE])
            )
        }
    }

    @Suppress("LongMethod")
    private fun writeClassMetrics(
        writer: com.github.doyaaaaaken.kotlincsv.client.ICsvFileWriter,
        result: AnalysisResult.Success
    ) = writer.run {
        writeRow(CLASS_COLUMNS.map { it.first })
        val cycleCounts = result.classCycleCounts
        result.packages.forEach { pkg ->
            pkg.classes.forEach { cls ->
                writeRow(
                    cls.name,
                    pkg.name,
                    formatMetric(result.valuesOf(cls)[MetricMetadata.INSTABILITY_CLASS]),
                    result.valuesOf(cls).int(MetricMetadata.AFFERENT_COUPLING_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.EFFERENT_COUPLING_CLASS),
                    cls.methods.size,
                    result.valuesOf(cls).int(MetricMetadata.PUBLIC_METHOD_COUNT),
                    cls.methods.count { it.visibility == Visibility.PROTECTED },
                    cls.methods.count { it.visibility == Visibility.PACKAGE_PRIVATE },
                    cls.methods.count { it.visibility == Visibility.PRIVATE },
                    result.valuesOf(cls).int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS),
                    formatMetric(result.valuesOf(cls)[MetricMetadata.AVG_METHOD_COMPLEXITY]),
                    result.valuesOf(cls).int(MetricMetadata.MAX_METHOD_COMPLEXITY),
                    result.valuesOf(cls).int(MetricMetadata.LCOM4),
                    formatMetric(result.valuesOf(cls)[MetricMetadata.AVG_METHOD_PARAMETER_COUNT]),
                    result.valuesOf(cls).int(MetricMetadata.MAX_METHOD_PARAMETER_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.MAX_STACK_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.MAX_LOCALS_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.RESPONSE_FOR_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.COUPLING_BETWEEN_OBJECTS),
                    formatMetric(result.valuesOf(cls)[MetricMetadata.TIGHT_CLASS_COHESION]),
                    result.valuesOf(cls).int(MetricMetadata.INTERNAL_COUPLING),
                    cls.visibility.name,
                    cls.coarseType.label,
                    cls.depthOfInheritance,
                    cls.numberOfChildren,
                    result.valuesOf(cls).int(MetricMetadata.CONSTRUCTOR_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.GETTER_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.SETTER_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.FACTORY_COUNT),
                    result.valuesOf(cls).int(MetricMetadata.DELEGATE_COUNT),
                    formatMetric(result.valuesOf(cls)[MetricMetadata.ACCESSOR_RATIO]),
                    formatMetric(result.valuesOf(cls)[MetricMetadata.DELEGATION_RATIO]),
                    result.valuesOf(cls).int(MetricMetadata.ATFD_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.ATFD_CLASSES),
                    cycleCounts.getOrDefault(cls.name, 0),
                    cls.frameworkInstantiated.joinToString(";"),
                    cls.kind.label,
                    cls.generatedMethodCount,
                    result.valuesOf(cls).int(MetricMetadata.ATFD_RESOLVED_CLASS),
                    result.valuesOf(cls).int(MetricMetadata.ATFD_CLASSES_RESOLVED)
                )
            }
        }
    }

    /**
     * Write package-level cycles to a plain text file.
     * Format: One cycle per line with arrow notation.
     */
    private fun writePackageCyclesToFile(result: AnalysisResult.Success, path: String) {
        File(path).bufferedWriter().use { writer ->
            writer.write("Package-Level Circular Dependencies\n")
            writer.write("=".repeat(SEPARATOR_LENGTH))
            writer.write("\n\n")

            if (result.cycles.isEmpty()) {
                writer.write("No package-level circular dependencies detected.\n")
            } else {
                writer.write("Total package cycles detected: ${result.cycles.size}\n\n")
                result.cycles.forEach { cycle ->
                    writer.write("${cycle.joinToString(" -> ")}\n")
                }
            }
        }
    }

    /**
     * Write class-level cycles to a plain text file.
     * Format: One cycle per line with arrow notation.
     */
    private fun writeClassCyclesToFile(result: AnalysisResult.Success, path: String) {
        File(path).bufferedWriter().use { writer ->
            writer.write("Class-Level Circular Dependencies\n")
            writer.write("=".repeat(SEPARATOR_LENGTH))
            writer.write("\n\n")

            if (result.classCycles.isEmpty()) {
                writer.write("No class-level circular dependencies detected.\n")
            } else {
                writer.write("Total class cycles detected: ${result.classCycles.size}\n\n")
                result.classCycles.forEach { cycle ->
                    writer.write("${cycle.joinToString(" -> ")}\n")
                }
            }
        }
    }

    /**
     * Format a metric value for CSV output.
     * NaN is formatted as "N/A" for spreadsheet compatibility.
     * Other values are formatted with 3 decimal places using US locale (dot as decimal separator).
     */
    private fun formatMetric(value: Double): String =
        if (value.isNaN()) "N/A" else "%.3f".format(Locale.US, value)
}

/** CSV column (header to description) for a metric. */
private fun MetricMetadata.column(): Pair<String, String> = csvHeader to description

private fun ValueDescriptor.column(): Pair<String, String> = csvHeader to description
