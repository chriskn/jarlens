package com.github.chriskn.jarlens.reader

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.maps.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class JarReaderTest : FunSpec({

    val reader = JarReader()

    test("readClasses successfully reads .class files from project JAR") {
        // Assume JAR was built by gradle task before tests (./gradlew jar && ./gradlew test)
        val jarPath = "build/libs/jarlens.jar"

        // Skip test if JAR doesn't exist
        if (!File(jarPath).exists()) {
            println("Skipping test - JAR not found at $jarPath")
            return@test
        }

        val result = reader.readClasses(jarPath)

        result.shouldBeInstanceOf<JarReadResult.Success>()
        val success = result

        success.classes.shouldNotBeEmpty()

        // Verify all keys end with ".class"
        success.classes.keys.forEach { key ->
            key.endsWith(".class") shouldBe true
        }

        // Verify no directory entries (would have "/" suffix without ".class")
        success.classes.keys.forEach { key ->
            // Directory entries would end with "/" but we filtered them out
            if (key.endsWith("/")) {
                key.endsWith(".class") shouldBe true
            }
        }

        // Verify we got some bytecode
        success.classes.values.forEach { bytes ->
            bytes.shouldNotBe(null)
            bytes.size shouldNotBe 0
        }
    }

    test("readClasses returns Failure for non-existent file") {
        val result = reader.readClasses("C:\\nonexistent\\fake.jar")

        result.shouldBeInstanceOf<JarReadResult.Failure>()
        val failure = result

        failure.error shouldNotBe ""
        failure.error.contains("Failed to read JAR") shouldBe true
    }

    test("readClasses returns Failure for non-JAR file") {
        val result = reader.readClasses("build.gradle.kts")

        result.shouldBeInstanceOf<JarReadResult.Failure>()
        val failure = result

        failure.error shouldNotBe ""
    }

    test("readClasses returns Success for a valid zip with no class entries") {
        val tempFile = File.createTempFile("empty-zip", ".jar")
        try {
            ZipOutputStream(tempFile.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("META-INF/MANIFEST.MF"))
                zip.write("Manifest-Version: 1.0\n".toByteArray())
                zip.closeEntry()
            }

            val result = reader.readClasses(tempFile.absolutePath)

            result.shouldBeInstanceOf<JarReadResult.Success>()
            result.classes.size shouldBe 0
            result.serviceEntries shouldBe emptySet()
        } finally {
            tempFile.delete()
        }
    }

    test("readClasses collects the class names of all META-INF/services files") {
        val tempFile = File.createTempFile("services", ".jar")
        try {
            ZipOutputStream(tempFile.outputStream()).use { zip ->
                fun entry(name: String, text: String) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(text.toByteArray())
                    zip.closeEntry()
                }
                entry("META-INF/services/", "")
                entry(
                    "META-INF/services/com.example.Plugin",
                    "# Plugins\n  com.example.JsonPlugin  \n\ncom.example.Outer\$Inner # nested\n"
                )
                entry("META-INF/services/com.example.Codec", "com.example.JsonCodec")
                entry("META-INF/other/com.example.Ignored", "com.example.NotAService")
            }

            val result = reader.readClasses(tempFile.absolutePath)

            result.shouldBeInstanceOf<JarReadResult.Success>()
            result.serviceEntries shouldBe setOf(
                "com/example/JsonPlugin",
                "com/example/Outer\$Inner",
                "com/example/JsonCodec"
            )
        } finally {
            tempFile.delete()
        }
    }
})
