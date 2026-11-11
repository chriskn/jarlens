package com.jarlens.reader

import java.io.File
import java.io.IOException
import java.util.jar.JarFile

/**
 * Reads .class files from JAR archives.
 */
class JarReader {

    /**
     * Reads all .class files from a JAR and returns their bytecode.
     * @param jarPath Path to the JAR file
     * @return Success with map of class entry names to bytecode, or Failure with error message
     */
    @Suppress("NestedBlockDepth") // JAR reading requires nested iteration
    fun readClasses(jarPath: String): JarReadResult {
        return try {
            val classes = mutableMapOf<String, ByteArray>()

            JarFile(File(jarPath)).use { jar ->
                jar.entries().asSequence()
                    .filter { entry -> !entry.isDirectory && entry.name.endsWith(".class") }
                    .forEach { entry ->
                        jar.getInputStream(entry).use { stream ->
                            classes[entry.name] = stream.readBytes()
                        }
                    }
            }

            JarReadResult.Success(classes)
        } catch (e: IOException) {
            JarReadResult.Failure("Failed to read JAR file: ${e.message}")
        } catch (e: SecurityException) {
            JarReadResult.Failure("JAR signature verification failed: ${e.message}")
        }
    }
}

/**
 * Result of JAR reading operation.
 */
sealed class JarReadResult {
    /**
     * Successfully read classes from JAR.
     * @param classes Map of entry name (e.g., "com/example/Foo.class") to bytecode
     */
    data class Success(val classes: Map<String, ByteArray>) : JarReadResult()

    /**
     * Failed to read JAR file.
     * @param error Human-readable error message
     */
    data class Failure(val error: String) : JarReadResult()
}
