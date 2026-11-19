package com.jarlens.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.multiple
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.options.unique
import com.github.ajalt.clikt.parameters.options.versionOption
import com.github.ajalt.clikt.parameters.types.choice
import com.github.ajalt.clikt.parameters.types.file
import com.jarlens.analyzer.PackageAnalyzer
import com.jarlens.analyzer.ThresholdConfigException
import com.jarlens.analyzer.ThresholdLoader
import com.jarlens.export.CsvExporter
import com.jarlens.export.HtmlReportGenerator
import com.jarlens.export.JsonExporter
import com.jarlens.export.LlmJsonExporter
import com.jarlens.export.MultiFileReportGenerator
import com.jarlens.filter.ExclusionFilter
import com.jarlens.model.AnalysisResult
import com.jarlens.model.thresholds.ThresholdConfig
import com.jarlens.parser.FrameworkAnnotations
import java.io.File
import java.io.IOException

/**
 * Main CLI command for jarlens.
 *
 * Analyzes a JAR file for package-level coupling metrics and circular dependencies,
 * exporting results in HTML, JSON, or CSV format.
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

    private val audiences by option(
        "--for",
        "-f",
        help = "Target audiences (can specify multiple): human, app, or llm"
    )
        .choice("human", "app", "llm", ignoreCase = true)
        .multiple()
        .unique()

    private val forAll by option(
        "--for-all",
        help = "Generate outputs for all audiences (human, app, llm)"
    )
        .flag(default = false)

    private val serverMode by option(
        "--server",
        help = "Generate server-optimized report (index.html + data/*.json). Requires HTTP server to view."
    ).flag(default = false)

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
            "part as a whole; metrics the file does not name keep their defaults"
    ).file(mustExist = true, canBeDir = false, mustBeReadable = true)

    init {
        val version = javaClass.classLoader
            .getResourceAsStream("version.properties")
            ?.bufferedReader()
            ?.use { it.readText() }
            ?.substringAfter("version=")
            ?.trim()
            ?: "0.1.0"
        versionOption(version, names = setOf("-v", "--version"))
    }

    override fun run() {
        // Validate JAR file extension
        if (!inputJar.extension.equals("jar", ignoreCase = true)) {
            throw CliktError("File must have .jar extension")
        }

        // Read the thresholds first: a wrong file stops the run before anything is analyzed or written
        val thresholds = loadThresholds()

        // Validate output configuration
        validateOutputConfiguration()

        // Ensure output directory exists and is writable
        if (!outputDir.exists() && !outputDir.mkdirs()) {
            throw CliktError("Cannot create output directory: ${outputDir.absolutePath}")
        }
        if (!outputDir.canWrite()) {
            throw CliktError("Output directory is not writable: ${outputDir.absolutePath}")
        }

        progress.reportStart(inputJar.name)

        // Build exclusion filter
        val exclusionFilter = ExclusionFilter(
            packagePrefixes = excludePackages,
            classPatterns = excludeClasses
        )

        // Analyze JAR
        val analyzer = PackageAnalyzer(
            mergeNested = mergeNested,
            exclusionFilter = exclusionFilter,
            frameworkAnnotations = loadFrameworkAnnotations(),
            thresholds = thresholds
        )
        val result = analyzer.analyze(inputJar.path)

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

                // Export for all selected audiences
                val actualAudiences = when {
                    forAll -> listOf("human", "app", "llm")
                    audiences.isEmpty() -> listOf("human")
                    else -> audiences.toList()
                }
                try {
                    val exportedFiles = exportResults(result, outputDir, actualAudiences, serverMode)
                    // Report completion with statistics
                    reportCompletion(
                        packageCount,
                        classCount,
                        packageCycleCount,
                        classCycleCount,
                        outputDir.absolutePath,
                        actualAudiences,
                        exportedFiles
                    )
                } catch (e: IOException) {
                    throw CliktError("Failed to write report to '${outputDir.absolutePath}': ${e.message}", cause = e)
                }
            }
        }
    }

    /** The default thresholds, with the overrides of --thresholds. */
    private fun loadThresholds(): ThresholdConfig = try {
        thresholdsFile?.let { ThresholdLoader.withOverrides(it.path) } ?: ThresholdLoader.defaults()
    } catch (e: ThresholdConfigException) {
        throw CliktError("Invalid --thresholds file: ${e.message}", cause = e)
    }

    /** The bundled framework annotations plus those of --framework-annotations. */
    private fun loadFrameworkAnnotations(): FrameworkAnnotations = try {
        FrameworkAnnotations.load(frameworkAnnotationsFile)
    } catch (e: IllegalArgumentException) {
        throw CliktError("Invalid --framework-annotations file: ${e.message}", cause = e)
    }

    /**
     * Validate that the output configuration is valid.
     * Shows warnings if --multi-file is used with non-human audiences.
     */
    private fun validateOutputConfiguration() {
        val actualAudiences = when {
            forAll -> listOf("human", "app", "llm")
            audiences.isEmpty() -> listOf("human")
            else -> audiences.toList()
        }

        // Warn if --server is used with non-human audiences
        if (serverMode && !actualAudiences.contains("human")) {
            System.err.println("Warning: --server only applies to human reports (--for human).")
            System.err.println("         The flag will be ignored for app/llm outputs.")
            System.err.println()
        } else if (serverMode && actualAudiences.size > 1) {
            val nonHumanAudiences = actualAudiences.filter { it != "human" }
            if (nonHumanAudiences.isNotEmpty()) {
                System.err.println("Warning: --server only applies to human reports.")
                val audienceList = nonHumanAudiences.joinToString(", ")
                System.err.println("         Standard outputs will be generated for: $audienceList")
                System.err.println()
            }
        }
    }

    /**
     * Export analysis results for all selected audiences.
     * @return Map of audience to list of generated filenames
     */
    private fun exportResults(
        result: AnalysisResult.Success,
        output: File,
        audiences: List<String>,
        isMultiFile: Boolean
    ): Map<String, List<String>> {
        val exportedFiles = mutableMapOf<String, List<String>>()

        audiences.forEach { audience ->
            progress.reportExportStart(audience)

            val files = when (audience) {
                "human" -> {
                    if (isMultiFile && audience == "human") {
                        // Server-optimized report for human audience
                        output.mkdirs()
                        MultiFileReportGenerator().generate(result, output.path)
                        listOf("index.html", "data/*.json")
                    } else {
                        // Generate both HTML and data files (CSV + TXT + Excel)
                        HtmlReportGenerator().generate(result, output.path)
                        CsvExporter().export(result, output.path, inputJar.name)
                        listOf(
                            "report.html",
                            "metrics.xlsx",
                            "packages.csv",
                            "classes.csv",
                            "methods.csv",
                            "metrics-legend.csv",
                            "package-cycles.txt",
                            "class-cycles.txt"
                        )
                    }
                }
                "app" -> {
                    JsonExporter().export(result, output.path)
                    listOf("app-data.json")
                }
                "llm" -> {
                    LlmJsonExporter().export(result, output.path, inputJar.name)
                    listOf("analysis.json")
                }
                else -> emptyList()
            }

            exportedFiles[audience] = files
        }

        return exportedFiles
    }

    /**
     * Report completion with statistics and generated files.
     */
    @Suppress("LongParameterList")
    private fun reportCompletion(
        packageCount: Int,
        classCount: Int,
        packageCycleCount: Int,
        classCycleCount: Int,
        outputDir: String,
        audiences: List<String>,
        exportedFiles: Map<String, List<String>>
    ) {
        printStatistics(packageCount, classCount, packageCycleCount, classCycleCount)

        if (audiences.size == 1 && !serverMode) {
            reportSingleAudience(audiences.first(), outputDir, exportedFiles)
        } else {
            reportMultipleAudiences(audiences, outputDir, exportedFiles)
        }
    }

    private fun printStatistics(packageCount: Int, classCount: Int, packageCycleCount: Int, classCycleCount: Int) {
        println("Analysis complete!")
        println("  Packages: $packageCount")
        println("  Classes: $classCount")
        println("  Package Cycles: $packageCycleCount")
        println("  Class Cycles: $classCycleCount")
        println()
    }

    private fun reportSingleAudience(audience: String, outputDir: String, exportedFiles: Map<String, List<String>>) {
        when (audience) {
            "human" -> {
                println("Reports generated in: $outputDir")
                exportedFiles["human"]?.forEach { println("  $it") }
            }
            "app" -> {
                println("Report generated: ${File(outputDir, "app-data.json").absolutePath}")
            }
            "llm" -> {
                println("Report generated: ${File(outputDir, "analysis.json").absolutePath}")
            }
        }
    }

    private fun reportMultipleAudiences(
        audiences: List<String>,
        outputDir: String,
        exportedFiles: Map<String, List<String>>
    ) {
        println("Reports generated in: $outputDir")

        audiences.forEach { audience ->
            val audienceLabel = getAudienceLabel(audience)
            println("\n$audienceLabel")
            exportedFiles[audience]?.forEach { file ->
                println("  $file")
            }

            if (audience == "human" && serverMode) {
                println("  Note: Serve via HTTP to view (e.g., python -m http.server)")
            }
        }
    }

    private fun getAudienceLabel(audience: String): String = when (audience) {
        "human" -> if (serverMode) "[human - multi-file]" else "[human]"
        "app" -> "[app]"
        "llm" -> "[llm]"
        else -> "[$audience]"
    }
}
