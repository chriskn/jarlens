package com.jarlens.reader

import java.io.File
import java.io.IOException
import java.util.jar.JarFile

/**
 * Reads .class files and service provider files from JAR archives.
 */
class JarReader {

    /**
     * Reads all .class files from a JAR and returns their bytecode, together with the classes listed in
     * its `META-INF/services` files.
     * @param jarPath Path to the JAR file
     * @return Success with map of class entry names to bytecode, or Failure with error message
     */
    // TODO Refactor: extract jar file build
    @Suppress("NestedBlockDepth") // JAR reading requires nested iteration
    fun readClasses(jarPath: String): JarReadResult {
        return try {
            val classes = mutableMapOf<String, ByteArray>()
            val serviceEntries = mutableSetOf<String>()

            JarFile(File(jarPath)).use { jar ->
                jar.entries().asSequence()
                    .filter { entry -> !entry.isDirectory }
                    .forEach { entry ->
                        when {
                            entry.name.endsWith(".class") -> jar.getInputStream(entry).use { stream ->
                                classes[entry.name] = stream.readBytes()
                            }
                            entry.name.startsWith(SERVICES_DIR) -> jar.getInputStream(entry).use { stream ->
                                serviceEntries += serviceClassNames(stream.bufferedReader().readText())
                            }
                        }
                    }
            }

            JarReadResult.Success(classes, serviceEntries)
        } catch (e: IOException) {
            JarReadResult.Failure("Failed to read JAR file: ${e.message}")
        } catch (e: SecurityException) {
            JarReadResult.Failure("JAR signature verification failed: ${e.message}")
        }
    }

    /** Class names of a service provider file (one per line, `#` starts a comment) as internal names. */
    private fun serviceClassNames(text: String): List<String> =
        text.lineSequence()
            .map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
            .map { it.replace('.', '/') }
            .toList()

    private companion object {
        const val SERVICES_DIR = "META-INF/services/"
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
