package com.github.chriskn.jarlens.reader

import java.io.File
import java.io.IOException
import java.util.jar.JarFile

/**
 * Reads .class files and service provider files from JAR archives.
 */
class JarReader {

    /**
     * Reads the .class files of a JAR and returns their bytecode, together with the classes listed in
     * its `META-INF/services` files. Left out are the multi-release variants under `META-INF/versions`
     * and `module-info` and `package-info`, which are no classes of the design.
     * @param jarPath Path to the JAR file
     * @return Success with map of class entry names to bytecode, or Failure with error message
     */
    fun readClasses(jarPath: String): JarReadResult {
        return try {
            val classes = mutableMapOf<String, ByteArray>()
            val serviceEntries = mutableSetOf<String>()
            JarFile(File(jarPath)).use { jar -> readEntries(jar, classes, serviceEntries) }
            JarReadResult.Success(classes, serviceEntries)
        } catch (e: IOException) {
            JarReadResult.Failure("Failed to read JAR file: ${e.message}")
        } catch (e: SecurityException) {
            JarReadResult.Failure("JAR signature verification failed: ${e.message}")
        }
    }

    /** Collects the bytes of the class entries of [jar] into [classes] and the provider names into [services]. */
    private fun readEntries(jar: JarFile, classes: MutableMap<String, ByteArray>, services: MutableSet<String>) {
        jar.entries().asSequence().filter { !it.isDirectory }.forEach { entry ->
            when {
                isClassEntry(entry.name) -> jar.getInputStream(entry).use { classes[entry.name] = it.readBytes() }
                entry.name.startsWith(SERVICES_DIR) ->
                    jar.getInputStream(entry).use { services += serviceClassNames(it.bufferedReader().readText()) }
            }
        }
    }

    private fun isClassEntry(name: String): Boolean =
        name.endsWith(".class") && !name.startsWith(VERSIONS_DIR) && name.substringAfterLast('/') !in NO_CLASSES

    /** Class names of a service provider file (one per line, `#` starts a comment) as internal names. */
    private fun serviceClassNames(text: String): List<String> =
        text.lineSequence()
            .map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
            .map { it.replace('.', '/') }
            .toList()

    private companion object {
        const val SERVICES_DIR = "META-INF/services/"
        const val VERSIONS_DIR = "META-INF/versions/"
        val NO_CLASSES = setOf("module-info.class", "package-info.class")
    }
}

/**
 * Result of JAR reading operation.
 */
sealed class JarReadResult {
    /**
     * Successfully read classes from JAR.
     * @param classes Map of entry name (e.g., "com/example/Foo.class") to bytecode
     * @param serviceEntries Internal names listed in `META-INF/services` files (e.g., "com/example/Outer$Inner")
     */
    data class Success(
        val classes: Map<String, ByteArray>,
        val serviceEntries: Set<String> = emptySet()
    ) : JarReadResult()

    /**
     * Failed to read JAR file.
     * @param error Human-readable error message
     */
    data class Failure(val error: String) : JarReadResult()
}
