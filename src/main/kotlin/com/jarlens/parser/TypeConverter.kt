package com.jarlens.parser

import org.objectweb.asm.Type

/**
 * Utilities for converting JVM type descriptors to readable class names.
 */
object TypeConverter {

    /**
     * Converts internal name (java/lang/String) to binary class name (java.lang.String).
     */
    fun internalToClassName(internalName: String): String {
        return internalName.replace('/', '.')
    }

    /**
     * Converts type descriptor to readable class name.
     * Examples:
     * - "Ljava/lang/String;" -> "java.lang.String"
     * - "[I" -> "int[]"
     * - "[[Ljava/lang/Object;" -> "java.lang.Object[][]"
     * - "I" -> "int"
     */
    fun descriptorToClassName(descriptor: String): String {
        val type = Type.getType(descriptor)
        return when (type.sort) {
            Type.ARRAY -> {
                val elementType = getArrayElementType(type)
                "${elementType.className}${"[]".repeat(type.dimensions)}"
            }
            Type.OBJECT -> type.className
            else -> type.className // Primitives: int, long, etc.
        }
    }

    /**
     * Extracts internal names from a Type.
     * Returns:
     * - For OBJECT types: listOf(internalName)
     * - For ARRAY of objects: listOf(element type's internalName)
     * - For primitives or primitive arrays: emptyList()
     */
    fun extractInternalNames(type: Type): List<String> {
        return when (type.sort) {
            Type.OBJECT -> listOf(type.internalName)
            Type.ARRAY -> {
                val elementType = getArrayElementType(type)
                if (elementType.sort == Type.OBJECT) {
                    listOf(elementType.internalName)
                } else {
                    emptyList() // Primitive array
                }
            }
            else -> emptyList() // Primitives (VOID, BOOLEAN, CHAR, BYTE, SHORT, INT, FLOAT, LONG, DOUBLE)
        }
    }

    private fun getArrayElementType(arrayType: Type): Type {
        var current = arrayType
        while (current.sort == Type.ARRAY) {
            current = Type.getType(current.descriptor.substring(1))
        }
        return current
    }
}
