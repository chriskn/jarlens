package com.github.chriskn.jarlens.parser.asm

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
