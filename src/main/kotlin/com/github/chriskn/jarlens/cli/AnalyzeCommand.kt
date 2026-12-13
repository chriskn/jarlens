package com.github.chriskn.jarlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.multiple
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.options.split
import com.github.ajalt.clikt.parameters.options.versionOption
import com.github.ajalt.clikt.parameters.types.file
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.restrictTo
import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.RunInfo
import com.github.chriskn.jarlens.analysis.run.JarAnalyzer
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdConfigException
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.export.ReportWriter
import com.github.chriskn.jarlens.export.json.JsonReportWriter
import com.github.chriskn.jarlens.export.report.ReportDataWriter
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.export.table.excel.XlsxReportWriter
import com.github.chriskn.jarlens.filter.ExclusionFilter
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig
import com.github.chriskn.jarlens.parser.resolve.FrameworkAnnotations
import java.io.File
import java.io.IOException

/**
 * Main CLI command for jarlens.
 *
 * Analyzes a JAR file for package-level coupling metrics and circular dependencies,
 * exporting results in HTML, JSON, CSV or Excel (xlsx) format.
 */
@Suppress("TooManyFunctions") // one small helper per step of the run
class AnalyzeCommand : CliktCommand(name = "jarlens") {

    override fun help(context: com.github.ajalt.clikt.core.Context) =
        "jarlens - Analyze JAR files for coupling metrics and circular dependencies"

    private val progress: ProgressReporter = ConsoleProgressReporter()

    private val inputJar by option(
        "--input",
        "-i",
        help = "Path to JAR file to analyze"
    )
        .file(mustExist = true, canBeDir = false, mustBeReadable = true)
        .required()

    private val outputDir by option(
        "--output-dir",
        "-o",
        help = "Output directory for reports (default: current directory)"
    )
        .file(mustExist = false, canBeFile = false)
        .default(File("."))

    private val formats by option(
        "--format",
        "-f",
        help = "Report formats, separated by commas: csv, xlsx, json, html (default: csv,html). csv, json and html " +
            "are written into a folder of the same name, xlsx as metrics.xlsx into the output directory"
    )
        .split(",")
        .default(listOf(FORMAT_CSV, FORMAT_HTML))

    private val top by option(
        "--top",
        help = "Entries in each top list of the summary (top methods, worst packages), " +
            "from ${RunInfo.MIN_TOP} to ${RunInfo.MAX_TOP} (default: ${RunInfo.DEFAULT_TOP})"
    )
        .int()
        .restrictTo(RunInfo.MIN_TOP..RunInfo.MAX_TOP)
        .default(RunInfo.DEFAULT_TOP)

    private val mergeNested by option(
        "--merge-nested",
        help = "Merge nested/inner classes with parent (Companion, data classes, compiler-generated)"
    ).flag(default = false)

    private val excludePackages by option(
        "--exclude-package",
        "-ep",
        help = "Package prefix to exclude from analysis (can specify multiple). " +
            "Example: --exclude-package com.generated"
    ).multiple()

    private val excludeClasses by option(
        "--exclude-class",
        "-ec",
        help = "Class name pattern to exclude (supports * wildcard). " +
            "Example: --exclude-class '*\$Builder'"
    ).multiple()

    private val frameworkAnnotationsFile by option(
        "--framework-annotations",
        help = "File with more framework annotations for the Framework Instantiated column, one " +
            "'<class|method|field|bean> <prefix>' per line, e.g. 'class com/acme/Wired'. " +
            "Added to the bundled list"
    ).file(mustExist = true, canBeDir = false, mustBeReadable = true)

    private val thresholdsFile by option(
        "--thresholds",
        help = "YAML file that overrides thresholds of the default config, per metric id and per part " +
            "(colors, acceptable, severity, healthPoints, classification). A part given replaces the default " +
            "part as a whole. Metrics the file does not name keep their defaults"
    ).file(mustExist = true, canBeDir = false, mustBeReadable = true)

    private val version: String = javaClass.classLoader
        .getResourceAsStream("version.properties")
        ?.bufferedReader()
        ?.use { it.readText() }
        ?.substringAfter("version=")
        ?.trim()
        ?: "0.1.0"

    init {
        versionOption(version, names = setOf("-v", "--version"))
    }

    override fun run() {
        // Validate JAR file extension
        if (!inputJar.extension.equals("jar", ignoreCase = true)) {
            throw CliktError("File must have .jar extension")
        }

        // Read the thresholds first: a wrong file stops the run before anything is analyzed or written
        val thresholds = loadThresholds()

        // The formats come first, like the thresholds: a wrong value stops the run before anything is analyzed
        val selected = selectedFormats()

        // Ensure output directory exists and is writable
        if (!outputDir.exists() && !outputDir.mkdirs()) {
            throw CliktError("Cannot create output directory: ${outputDir.absolutePath}")
        }
        if (!outputDir.canWrite()) {
            throw CliktError("Output directory is not writable: ${outputDir.absolutePath}")
        }

        progress.reportStart(inputJar.name)

        val result = analyzer(thresholds).analyze(inputJar.path)

        when (result) {
            is AnalysisResult.Failure -> {
                throw CliktError("Analysis failed: ${result.error}")
            }
            is AnalysisResult.Success -> {
                // Report any parse warnings (skipped unparseable classes) to stderr
                result.warnings.forEach { System.err.println("Warning: $it") }

                // Report analysis summary before export
                val packageCount = result.packages.size
                val classCount = result.packages.sumOf { it.classes.size }
                val packageCycleCount = result.cycles.size
                val classCycleCount = result.classCycles.size

                progress.reportAnalysisStart(packageCount)

                try {
                    val files = export(result, selected)
                    printStatistics(packageCount, classCount, packageCycleCount, classCycleCount)
                    println("Reports generated in: ${outputDir.absolutePath}")
                    files.forEach { println("  $it") }
                } catch (e: IOException) {
                    throw CliktError("Failed to write report to '${outputDir.absolutePath}': ${e.message}", cause = e)
                }
            }
        }
    }

    /** The analyzer for the options of the command line. */
    private fun analyzer(thresholds: ThresholdConfig) = JarAnalyzer(
        mergeNested = mergeNested,
        exclusionFilter = ExclusionFilter(packagePrefixes = excludePackages, classPatterns = excludeClasses),
        frameworkAnnotations = loadFrameworkAnnotations(),
        thresholds = thresholds,
        info = RunInfo(
            jarlensVersion = version,
            frameworkAnnotationsFile = frameworkAnnotationsFile?.path,
            thresholdsFile = thresholdsFile?.path,
            top = top
        )
    )

    /** The default thresholds, with the overrides of --thresholds. */
    private fun loadThresholds(): ThresholdConfig = try {
        thresholdsFile?.let { file ->
            ThresholdLoader.withOverrides(file.path) { echo("Warning: $it", err = true) }
        } ?: ThresholdLoader.defaults()
    } catch (e: ThresholdConfigException) {
        throw CliktError("Invalid --thresholds file: ${e.message}", cause = e)
    }

    /** The bundled framework annotations plus those of --framework-annotations. */
    private fun loadFrameworkAnnotations(): FrameworkAnnotations = try {
        FrameworkAnnotations.load(frameworkAnnotationsFile)
    } catch (e: IllegalArgumentException) {
        throw CliktError("Invalid --framework-annotations file: ${e.message}", cause = e)
    }

    /** The formats of --format, in the order they are written; a name that is none of them is a usage error. */
    private fun selectedFormats(): List<String> {
        val requested = formats.map { it.trim().lowercase() }
        val unknown = requested.firstOrNull { it !in ALL_FORMATS }
        if (unknown != null) {
            throw UsageError("Invalid value for --format: '$unknown' (use csv, xlsx, json or html)")
        }
        return ALL_FORMATS.filter { it in requested }
    }

    /**
     * Writes the reports of the selected formats.
     * @return the names of the files written
     */
    private fun export(result: AnalysisResult.Success, selected: List<String>): List<String> {
        outputDir.mkdirs()
        return selected.flatMap { format ->
            progress.reportExportStart(format)
            val writer = writerOf(format)
            val folder = writer.folder
            val target = if (folder == null) outputDir else File(outputDir, folder)
            if (!target.isDirectory && !target.mkdirs()) {
                throw IOException("Cannot create output directory: ${target.path}")
            }
            writer.write(result, target).map { if (folder == null) it else "$folder/$it" }
        }
    }

    private fun writerOf(format: String): ReportWriter = when (format) {
        FORMAT_CSV -> CsvExporter()
        FORMAT_XLSX -> XlsxReportWriter()
        FORMAT_HTML -> ReportDataWriter()
        else -> JsonReportWriter()
    }

    private fun printStatistics(packageCount: Int, classCount: Int, packageCycleCount: Int, classCycleCount: Int) {
        println("Analysis complete!")
        println("  Packages: $packageCount")
        println("  Classes: $classCount")
        println("  Package Cycles: $packageCycleCount")
        println("  Class Cycles: $classCycleCount")
        println()
    }

    private companion object {
        const val FORMAT_CSV = "csv"
        const val FORMAT_XLSX = "xlsx"
        const val FORMAT_JSON = "json"
        const val FORMAT_HTML = "html"
        val ALL_FORMATS = listOf(FORMAT_CSV, FORMAT_XLSX, FORMAT_JSON, FORMAT_HTML)
    }
}
