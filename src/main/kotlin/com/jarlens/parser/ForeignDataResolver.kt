package com.jarlens.parser

import com.jarlens.analyzer.TypeHierarchy
import com.jarlens.model.FieldRef
import com.jarlens.model.MethodKind

/**
 * Sets the foreign data each method accesses (ATFD): fields of unrelated classes of the JAR, read or
 * written directly or through a getter or setter, which stands for the field behind it. Then drops
 * the recorded field accesses.
 *
 * Runs after [MethodKindResolver], as it needs the kind of every method, and before any class is
 * merged: only then are the true declaring class and the supertypes of every class known.
 */
object ForeignDataResolver {

    /**
     * @param isExcluded classes removed by `--exclude`; their fields are not counted, as for Ce
     */
    fun resolve(classes: List<ParsedClass>, isExcluded: (String) -> Boolean): List<ParsedClass> {
        val jar = Jar(classes, isExcluded)
        return classes.map { cls ->
            val related = jar.relatedTo(cls.name)
            cls.copy(
                methods = cls.methods.map { method ->
                    method.copy(foreignDataAccesses = jar.foreignData(method, related), fieldAccesses = emptySet())
                }
            )
        }
    }

    private class Jar(classes: List<ParsedClass>, private val isExcluded: (String) -> Boolean) {
        private val fieldsByClass = classes.associate { cls -> cls.name to cls.fields.associateBy { it.name } }
        private val methodKeys = buildSet {
            classes.forEach { cls -> cls.methods.forEach { add("${cls.name}#${it.signature}") } }
        }
        private val accessedFields = buildMap {
            classes.forEach { cls ->
                cls.methods
                    .filter { it.kind == MethodKind.GETTER || it.kind == MethodKind.SETTER }
                    .forEach { method -> method.accessedField?.let { put("${cls.name}#${method.signature}", it) } }
            }
        }
        private val hierarchy = TypeHierarchy(
            superclassOf = classes.mapNotNull { c -> c.superName?.let { c.name to it } }.toMap(),
            interfacesOf = classes.associate { it.name to it.interfaces }
        )
        private val nestMembers = classes.groupBy({ nestOf(it.name) }, { it.name })
        private val relatedByNest = HashMap<String, Set<String>>()

        /**
         * The classes of the nest of [className] (its top-level class with all nested, anonymous and local
         * classes, the rule of [ClassMerger]) and all their supertypes. Their fields are never foreign.
         */
        fun relatedTo(className: String): Set<String> = relatedByNest.getOrPut(nestOf(className)) {
            nestMembers[nestOf(className)].orEmpty().flatMapTo(HashSet()) { member ->
                listOf(member) + hierarchy.supertypesInResolutionOrder(member)
            }
        }

        fun foreignData(method: ParsedMethod, related: Set<String>): Set<FieldRef> {
            // A related or outside owner resolves to a related class or to none: skip before resolving
            fun isCandidate(owner: String) = owner in fieldsByClass && owner !in related

            val direct = method.fieldAccesses.filter { isCandidate(it.owner) }
            val throughAccessors = method.methodCalls
                .filter { isCandidate(it.toClass) }
                .mapNotNull { accessedField(it.toClass, it.toMethod) }
            if (direct.isEmpty() && throughAccessors.isEmpty()) return emptySet()

            return (direct + throughAccessors)
                .mapNotNull { declaredField(it) }
                .filterTo(HashSet()) { it.owner !in related && !isExcluded(it.owner) }
        }

        /** The field behind the getter or setter a call resolves to, null for any other callee. */
        private fun accessedField(owner: String, signature: String): FieldRef? =
            hierarchy.firstDeclaring(owner) { "$it#$signature" in methodKeys }
                ?.let { accessedFields["$it#$signature"] }

        /**
         * The field with its declaring class. The owner of a field instruction is the receiver's static
         * type, and a getter names its own class even for an inherited field. Null for fields declared
         * outside the JAR, synthetic fields (not parsed) and `static final` fields (constants, enum
         * constants, Kotlin `object` and companion `val`s).
         */
        private fun declaredField(field: FieldRef): FieldRef? {
            val declaringClass = hierarchy.firstDeclaring(field.owner) {
                fieldsByClass[it]?.containsKey(field.name) == true
            } ?: return null
            val declared = fieldsByClass.getValue(declaringClass).getValue(field.name)
            return if (declared.isStatic && declared.isFinal) null else FieldRef(declaringClass, field.name)
        }

        private fun nestOf(className: String) = className.substringBefore('$')
    }

    private val ParsedMethod.signature: String get() = name + descriptor
}
