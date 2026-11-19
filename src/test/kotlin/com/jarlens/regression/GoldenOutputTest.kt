package com.jarlens.regression

import com.jarlens.FixtureJar
import com.jarlens.tools.FRAMEWORK_SERVICES
import com.jarlens.tools.JAVA_FIXTURE_PACKAGES
import com.jarlens.tools.KOTLIN_ONLY_FIXTURE_PACKAGES
import io.kotest.assertions.fail
import io.kotest.core.spec.style.FunSpec
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Fixtures added after the matrix inputs were frozen; they belong to the golden and unit tests only
 * (`18-REGRESSION.md` section 2).
 */
private val GOLDEN_ONLY_PACKAGES = listOf("fixtures/overload")

private const val RUN_TIMEOUT_MINUTES = 5L

/** Environment variables that make `java` print to stderr; the matrix runs without them. */
private val JVM_OPTION_VARIABLES = listOf("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS")

/** A case of the golden subset, named and run like the matrix case of the same id in `tools/compare_reports.py`. */
private data class GoldenCase(val id: String, val jar: File, val options: List<String>)

/**
 * Where the golden test reads and writes. The Gradle `test` task sets the properties; the fallbacks serve a run from
 * the IDE in the project directory.
 */
private data class GoldenSettings(val goldenDir: File, val workDir: File, val classpath: String, val update: Boolean)

private fun goldenSettings() = GoldenSettings(
    goldenDir = File(System.getProperty("jarlens.golden.dir") ?: "src/test/resources/golden"),
    workDir = File(System.getProperty("jarlens.golden.workDir") ?: "build/golden").absoluteFile,
    classpath = System.getProperty("jarlens.golden.classpath") ?: System.getProperty("java.class.path"),
    update = System.getProperty("jarlens.golden.update").toBoolean()
)

/**
 * Golden output test (18-02 step 1, `18-REGRESSION.md` sections 1 and 3): the small subset of the comparison matrix,
 * checked in every test run. The CLI runs on the Java and the Kotlin fixture JAR, and every output (the file set,
 * each file, stdout, stderr and the exit code) must equal the golden files in `src/test/resources/golden/`, written
 * by 0.7.1, under the rules of [OutputComparison].
 *
 * - The CLI runs in its own JVM on the main runtime classpath, as the release JAR does. Its stdout, stderr and exit
 *   code are real, and the run adds no coverage, so the coverage gates keep measuring the unit tests.
 * - A golden case has the layout of a `compare_reports.py run` case (`stdout.txt`, `stderr.txt`, `exit_code.txt`,
 *   `output/`), so `compare_reports.py diff` reads the golden tree too. The output path is masked as `<OUTDIR>`,
 *   and console line ends are `\n` on every platform.
 * - `./gradlew test -PupdateGolden` writes the golden files that differ. A normal test run never writes them.
 */
class GoldenOutputTest : FunSpec({

    val settings = goldenSettings()
    val inputDir = File(settings.workDir, "inputs").apply { mkdirs() }
    // The JAR name reaches the reports, so the inputs get the names of the matrix's fixture JARs.
    val javaJar = FixtureJar.build(JAVA_FIXTURE_PACKAGES + GOLDEN_ONLY_PACKAGES, FRAMEWORK_SERVICES)
        .copyTo(File(inputDir, "fixture-java.jar"), overwrite = true)
    val kotlinJar = FixtureJar.build(KOTLIN_ONLY_FIXTURE_PACKAGES)
        .copyTo(File(inputDir, "fixture-kotlin.jar"), overwrite = true)

    listOf(
        GoldenCase("fixture-java-for-all", javaJar, listOf("--for-all")),
        GoldenCase("fixture-java-server", javaJar, listOf("--for-all", "--server")),
        GoldenCase("fixture-kotlin-for-all", kotlinJar, listOf("--for-all"))
    ).forEach { case ->
        test("${case.id} matches its golden output") {
            val run = File(settings.workDir, "runs/${case.id}")
            runCli(settings, case, run)
            val golden = File(settings.goldenDir, case.id)
            if (settings.update) updateGolden(golden, run)
            val differences = OutputComparison.compareTrees(golden, run)
            if (differences.isNotEmpty()) {
                fail(
                    "${differences.size} difference(s) to the golden files ${golden.path} (run: ${run.path}):\n" +
                        differences.joinToString("\n")
                )
            }
        }
    }
})

/**
 * Runs the CLI as `compare_reports.py run` does: `stdout.txt`, `stderr.txt`, `exit_code.txt` and `output/` in
 * [caseDir].
 */
private fun runCli(settings: GoldenSettings, case: GoldenCase, caseDir: File) {
    caseDir.deleteRecursively()
    val output = File(caseDir, "output").apply { mkdirs() }
    val stdout = File(settings.workDir, "${case.id}.stdout")
    val stderr = File(settings.workDir, "${case.id}.stderr")
    val java = File(System.getProperty("java.home"), "bin/java").path
    val command = listOf(java, "-cp", settings.classpath, "com.jarlens.MainKt") +
        listOf("--input", case.jar.absolutePath, "--output-dir", output.absolutePath) + case.options
    val process = ProcessBuilder(command)
        .directory(settings.workDir)
        .redirectOutput(stdout)
        .redirectError(stderr)
        .apply { JVM_OPTION_VARIABLES.forEach { environment().remove(it) } }
        .start()
    if (!process.waitFor(RUN_TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
        process.destroyForcibly()
        error("${case.id}: the CLI did not finish within $RUN_TIMEOUT_MINUTES minutes")
    }
    File(caseDir, "stdout.txt").writeText(consoleText(stdout, output))
    File(caseDir, "stderr.txt").writeText(consoleText(stderr, output))
    File(caseDir, "exit_code.txt").writeText(process.exitValue().toString())
}

/** Console output with `\n` line ends and the output path masked, as `compare_reports.py` masks it. */
private fun consoleText(file: File, outputDir: File): String {
    val path = outputDir.absolutePath
    return file.readText()
        .replace("\r\n", "\n")
        .replace(path, "<OUTDIR>")
        .replace(path.replace('\\', '/'), "<OUTDIR>")
}

/**
 * `-PupdateGolden`: writes the run's files that differ from the golden files under the comparison rules, JSON and HTML
 * masked, and deletes golden files the run no longer writes. An unchanged output leaves its golden file untouched.
 */
private fun updateGolden(golden: File, run: File) {
    val runFiles = OutputComparison.relativeFiles(run)
    (OutputComparison.relativeFiles(golden) - runFiles).forEach { path -> File(golden, path).delete() }
    runFiles.forEach { path ->
        val source = File(run, path)
        val target = File(golden, path)
        if (!target.exists() || OutputComparison.compareFile(path, target, source) != null) {
            target.parentFile.mkdirs()
            target.writeBytes(OutputComparison.masked(path, source.readBytes()))
        }
    }
}
