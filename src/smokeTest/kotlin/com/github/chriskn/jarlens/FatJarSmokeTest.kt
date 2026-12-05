package com.github.chriskn.jarlens

import com.github.ajalt.clikt.testing.test
import com.github.chriskn.jarlens.cli.AnalyzeCommand
import com.github.chriskn.jarlens.regression.OutputComparison
import com.github.chriskn.jarlens.tools.FRAMEWORK_SERVICES
import com.github.chriskn.jarlens.tools.JAVA_FIXTURE_PACKAGES
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory

private const val TIMEOUT_SECONDS = 60L

/** Output of the fat JAR run as a process. */
private class ProcessResult(val exitCode: Int, val stdout: String, val stderr: String)

/**
 * The packaged fat JAR (`build/libs/jarlens-<version>.jar`) started as a process: it fails when `Main-Class`, a service
 * file, a resource or the logging bridge is missing. The JAR comes from the `shadowJar` task through system properties.
 */
class FatJarSmokeTest : FunSpec({

    val fatJar = File(checkNotNull(System.getProperty("jarlens.fatJar")) { "jarlens.fatJar is not set" })
    val version = checkNotNull(System.getProperty("jarlens.version")) { "jarlens.version is not set" }
    val work = createTempDirectory("fat-jar-smoke").toFile().apply { deleteOnExit() }
    var counter = 0

    fun runFatJar(args: List<String>): ProcessResult {
        val java = File(System.getProperty("java.home"), "bin/java").path
        val run = counter++
        val stdout = File(work, "stdout-$run.txt")
        val stderr = File(work, "stderr-$run.txt")
        val process = ProcessBuilder(listOf(java, "-jar", fatJar.path) + args)
            .redirectOutput(stdout)
            .redirectError(stderr)
            .start()
        check(process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            "The fat JAR did not finish in $TIMEOUT_SECONDS s: $args"
        }
        return ProcessResult(process.exitValue(), stdout.readText(), stderr.readText())
    }

    test("the fat JAR exists and --version prints the version of the build") {
        fatJar.isFile shouldBe true

        val result = runFatJar(listOf("--version"))

        result.exitCode shouldBe 0
        result.stdout shouldContain version
    }

    test("the fat JAR writes the same reports as the analysis in the test JVM and prints no logging noise") {
        val jar = FixtureJar.build(JAVA_FIXTURE_PACKAGES, FRAMEWORK_SERVICES)
        val inProcess = File(work, "in-process")
        val packaged = File(work, "packaged")
        val formats = "csv,excel,json,html"
        AnalyzeCommand().test(listOf("--input", jar.path, "--output-dir", inProcess.path, "--format", formats))
            .statusCode shouldBe 0

        val result = runFatJar(listOf("--input", jar.path, "--output-dir", packaged.path, "--format", formats))

        result.exitCode shouldBe 0
        OutputComparison.compareTrees(inProcess, packaged).shouldBeEmpty()
        val noise = result.stderr.lines().filter { line ->
            listOf("SLF4J", "StatusLogger", "WARNING", "Exception").any { line.contains(it) }
        }
        noise.shouldBeEmpty()
    }

    test("a missing input file fails like the analysis in the test JVM and names the file") {
        val missing = File(work, "missing.jar").path
        val args = listOf("--input", missing, "--output-dir", File(work, "none").path)
        val inProcess = AnalyzeCommand().test(args)

        val result = runFatJar(args)

        result.exitCode shouldNotBe 0
        result.exitCode shouldBe inProcess.statusCode
        (result.stdout + result.stderr) shouldContain "missing.jar"
    }
})
