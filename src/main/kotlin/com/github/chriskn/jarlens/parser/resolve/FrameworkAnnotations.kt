package com.github.chriskn.jarlens.parser.resolve

import java.io.File

/**
 * Annotation prefixes that mark a class as created by a framework, per level (class, method, field) and
 * the bean-factory annotations whose methods return framework-created classes.
 *
 * The bundled list is the resource `framework-annotations.txt`; `--framework-annotations` adds a user file
 * in the same format.
 */
class FrameworkAnnotations private constructor(private val prefixes: Map<Level, List<String>>) {

    enum class Level { CLASS, METHOD, FIELD, BEAN }

    /** The annotation's simple name if its descriptor (`Lcom/example/Foo;`) matches a prefix of [level]. */
    fun match(level: Level, descriptor: String): String? {
        val internalName = descriptor.removePrefix("L").removeSuffix(";")
        return if (prefixes[level].orEmpty().any { internalName.startsWith(it) }) {
            internalName.substringAfterLast('/')
        } else {
            null
        }
    }

    operator fun plus(other: FrameworkAnnotations) =
        FrameworkAnnotations(Level.entries.associateWith { prefixes[it].orEmpty() + other.prefixes[it].orEmpty() })

    companion object {
        private const val RESOURCE = "framework-annotations.txt"

        val DEFAULT: FrameworkAnnotations by lazy {
            val text = checkNotNull(FrameworkAnnotations::class.java.classLoader.getResource(RESOURCE)) {
                "$RESOURCE not found on the classpath"
            }.readText()
            parse(text, RESOURCE)
        }

        /** The bundled list plus the prefixes of [file], if given. */
        fun load(file: File?): FrameworkAnnotations =
            if (file == null) DEFAULT else DEFAULT + parse(file.readText(), file.name)

        /**
         * Parses `<level> <prefix>` lines; `#` starts a comment.
         * @throws IllegalArgumentException for a line with an unknown level or without prefix, naming [source] and line
         */
        fun parse(text: String, source: String): FrameworkAnnotations {
            val prefixes = Level.entries.associateWith { mutableListOf<String>() }
            text.lineSequence().forEachIndexed { index, rawLine ->
                val line = rawLine.substringBefore('#').trim()
                if (line.isEmpty()) return@forEachIndexed
                val parts = line.split(Regex("\\s+"))
                val level = Level.entries.find { it.name.equals(parts[0], ignoreCase = true) }
                require(level != null && parts.size == 2) {
                    "$source:${index + 1}: expected '<class|method|field|bean> <prefix>', found '$line'"
                }
                prefixes.getValue(level).add(parts[1])
            }
            return FrameworkAnnotations(prefixes)
        }
    }
}
