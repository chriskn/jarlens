package com.github.chriskn.jarlens.parser

import com.github.chriskn.jarlens.model.jar.JarContents
import com.github.chriskn.jarlens.parser.asm.ClassInfoVisitor
import com.github.chriskn.jarlens.pipeline.ResultKey
import com.github.chriskn.jarlens.pipeline.Results
import com.github.chriskn.jarlens.pipeline.Step
import org.objectweb.asm.ClassReader

/** The parsed classes in JAR entry order, and a warning for every class file that could not be parsed. */
data class ParsedJar(val classes: List<ParsedClass>, val warnings: List<String>)

/**
 * Parse stage: reads every class file of the JAR contents (produced under [contents]) with ASM. A class file that
 * cannot be parsed is skipped with a warning; the warnings stay part of the result.
 */
class ParseClassesStep(private val contents: ResultKey<JarContents>) : Step<ParsedJar> {
    override val name = "ParseClasses"
    override val produces = PARSED_JAR
    override val needs: Set<ResultKey<*>> = setOf(contents)

    override fun run(results: Results): ParsedJar = parse(results[contents].classes)

    companion object {
        val PARSED_JAR = ResultKey<ParsedJar>("parsedJar")

        // ASM throws AIOOBE for class files that are truncated (too few bytes to read the structure).
        // This is a known, specific ASM behaviour — not a generic bounds check mistake. An unsupported class
        // version is an IllegalArgumentException. (ASM never throws ClassFormatError; 0.7.1 caught it in vain.)
        /** Parses [classes] (entry name to bytes) in their order. */
        @Suppress("TooGenericExceptionCaught")
        fun parse(classes: Map<String, ByteArray>): ParsedJar {
            val warnings = mutableListOf<String>()
            val parsed = classes.mapNotNull { (entryName, bytes) ->
                try {
                    val reader = ClassReader(bytes)
                    val visitor = ClassInfoVisitor()
                    // Debug info is read for the first line of each method (LineNumberTable)
                    reader.accept(visitor, ClassReader.SKIP_FRAMES)
                    visitor.toParseResult()
                } catch (e: IllegalArgumentException) {
                    warnings += "skipping '$entryName': ${e.message}"
                    null
                } catch (e: ArrayIndexOutOfBoundsException) {
                    warnings += "skipping '$entryName': truncated class file (${e.message})"
                    null
                }
            }
            return ParsedJar(parsed, warnings)
        }
    }
}
