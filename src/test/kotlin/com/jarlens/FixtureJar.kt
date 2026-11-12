package com.jarlens

import com.jarlens.analyzer.PackageAnalyzer
import com.jarlens.filter.ExclusionFilter
import com.jarlens.model.AnalysisResult
import com.jarlens.model.Class
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream

/**
 * Builds JARs from the compiled Java fixtures in src/test/java/fixtures.
 *
 * Java fixtures give exact javac bytecode shapes (anonymous classes, bridge methods,
 * finally handlers, tableswitch, invokedynamic), which the regression tests depend on.
 */
object FixtureJar {

    /**
     * Packs the classes of each package (classpath path, e.g. "fixtures/cycles/zeta") into a temporary JAR.
     * Entries are written in argument order, so tests can control the JAR entry order.
     */
    fun build(vararg packageDirs: String): File {
        val jar = File.createTempFile("fixture", ".jar").apply { deleteOnExit() }
        val entries = packageDirs.flatMap { dir -> classFiles(dir).map { file -> "$dir/${file.name}" to file } }
        JarOutputStream(jar.outputStream()).use { out ->
            entries.forEach { (entryName, file) ->
                out.putNextEntry(JarEntry(entryName))
                file.inputStream().use { it.copyTo(out) }
                out.closeEntry()
            }
        }
        return jar
    }

    /** Builds a fixture JAR and analyzes it. */
    fun analyze(
        vararg packageDirs: String,
        mergeNested: Boolean = false,
        exclusionFilter: ExclusionFilter = ExclusionFilter.NONE
    ): AnalysisResult.Success {
        val jar = build(*packageDirs)
        val result = PackageAnalyzer(mergeNested = mergeNested, exclusionFilter = exclusionFilter)
            .analyze(jar.absolutePath)
        result.shouldBeInstanceOf<AnalysisResult.Success>()
        return result
    }

    private fun classFiles(dir: String): List<File> {
        // Java and Kotlin fixtures of one package live in different class output directories
        val roots = FixtureJar::class.java.classLoader.getResources(dir).toList()
        check(roots.isNotEmpty()) { "Fixture package $dir not found on the test classpath" }
        return roots
            .flatMap { url ->
                File(url.toURI()).listFiles { file -> file.isFile && file.extension == "class" }.orEmpty().toList()
            }
            .sortedBy { it.name }
    }
}

/** Finds a class by fully qualified name in an analysis result. */
fun AnalysisResult.Success.classNamed(name: String): Class =
    checkNotNull(packages.flatMap { it.classes }.find { it.name == name }) {
        "Class $name not found; available: ${packages.flatMap { it.classes }.map { it.name }}"
    }
