package com.github.chriskn.jarlens.parser.asm

import org.objectweb.asm.Opcodes
import org.objectweb.asm.signature.SignatureReader
import org.objectweb.asm.signature.SignatureVisitor

/**
 * Extracts the class types referenced by a generic signature (class, field or method),
 * e.g. `Ljava/util/List<Lcom/example/Order;>;` -> {java/util/List, com/example/Order}.
 */
object SignatureTypes {

    /** Returns the internal names of all class types in [signature], or an empty set if it is null. */
    fun referencedClasses(signature: String?): Set<String> {
        if (signature == null) return emptySet()
        val collector = ClassTypeCollector()
        SignatureReader(signature).accept(collector)
        return collector.names
    }

    private class ClassTypeCollector : SignatureVisitor(Opcodes.ASM9) {
        val names = mutableSetOf<String>()

        // Class types nest through type arguments; each sequence is closed by visitEnd
        private val openTypes = ArrayDeque<String>()

        override fun visitClassType(name: String) {
            openTypes.addLast(name)
            names.add(name)
        }

        override fun visitInnerClassType(name: String) {
            val inner = "${openTypes.removeLast()}\$$name"
            openTypes.addLast(inner)
            names.add(inner)
        }

        override fun visitEnd() {
            openTypes.removeLastOrNull()
        }
    }
}
