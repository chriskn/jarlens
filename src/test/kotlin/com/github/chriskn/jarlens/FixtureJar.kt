package com.github.chriskn.jarlens

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.run.JarAnalyzer
import com.github.chriskn.jarlens.filter.ExclusionFilter
import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.parser.resolve.FrameworkAnnotations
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
    fun build(vararg packageDirs: String): File = build(packageDirs.toList())

    /** As [build], plus text [resources] (entry name to content), e.g. `META-INF/services` files. */
    fun build(packageDirs: List<String>, resources: Map<String, String> = emptyMap()): File {
        val jar = File.createTempFile("fixture", ".jar").apply { deleteOnExit() }
        val entries = packageDirs.flatMap { dir -> classFiles(dir).map { file -> "$dir/${file.name}" to file } }
        JarOutputStream(jar.outputStream()).use { out ->
            entries.forEach { (entryName, file) ->
                out.putNextEntry(JarEntry(entryName))
                file.inputStream().use { it.copyTo(out) }
                out.closeEntry()
            }
            resources.forEach { (entryName, text) ->
                out.putNextEntry(JarEntry(entryName))
                out.write(text.toByteArray())
                out.closeEntry()
            }
        }
        return jar
    }

    /** Builds a fixture JAR and analyzes it. */
    fun analyze(
        vararg packageDirs: String,
        mergeNested: Boolean = false,
        exclusionFilter: ExclusionFilter = ExclusionFilter.NONE,
        resources: Map<String, String> = emptyMap(),
        frameworkAnnotations: FrameworkAnnotations = FrameworkAnnotations.DEFAULT
    ): AnalysisResult.Success {
        val jar = build(packageDirs.toList(), resources)
        val result = JarAnalyzer(
            mergeNested = mergeNested,
            exclusionFilter = exclusionFilter,
            frameworkAnnotations = frameworkAnnotations
        ).analyze(jar.absolutePath)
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
