package com.github.chriskn.jarlens.parser

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.run.JarAnalyzer
import com.github.chriskn.jarlens.model.code.Visibility
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File

/**
 * Test that visibility is correctly extracted from bytecode.
 */
class VisibilityParsingTest : FunSpec({

    val analyzer = JarAnalyzer()
    val projectJarPath = "build/libs/jarlens.jar"

    beforeSpec {
        // Ensure JAR exists
        val gradleCmd = if (System.getProperty("os.name").lowercase().contains("win")) {
            arrayOf("cmd", "/c", "gradlew.bat", "jar")
        } else {
            arrayOf("./gradlew", "jar")
        }

        val process = ProcessBuilder(*gradleCmd)
            .directory(File("."))
            .redirectErrorStream(true)
            .start()
        process.waitFor()

        val libsDir = File("build/libs")
        val plainJar = Regex("jarlens-\\d+\\.\\d+\\.\\d+-plain\\.jar")
        val source = libsDir.listFiles()?.firstOrNull { it.name.matches(plainJar) }
        val dest = File("build/libs/jarlens.jar")
        if (source != null && source.exists()) {
            source.copyTo(dest, overwrite = true)
        }
    }

    test("ClassAnalyzer should have 2 public methods and 4 private methods") {
        val result = analyzer.analyze(projectJarPath)
        result.shouldBeInstanceOf<AnalysisResult.Success>()

        val classAnalyzer = result.packages
            .flatMap { it.classes }
            .find { it.name == "com.github.chriskn.jarlens.analysis.graph.ClassAnalyzer" }!!

        // ClassAnalyzer has these methods:
        // - <init> (public - default constructor)
        // - enrichWithMethodCalls (public)
        // - buildMethodKeySet (private)
        // - buildMethodCallGraph (private)
        // - enrichPackage (private)
        // - enrichClass (private)

        val publicMethods = classAnalyzer.methods.filter { it.visibility == Visibility.PUBLIC }
        val privateMethods = classAnalyzer.methods.filter { it.visibility == Visibility.PRIVATE }

        println("Total methods: ${classAnalyzer.methods.size}")
        classAnalyzer.methods.forEach { m ->
            println("  - ${m.name}: ${m.visibility}")
        }

        publicMethods.size shouldBe 2
        privateMethods.size shouldBe 4
    }
})
