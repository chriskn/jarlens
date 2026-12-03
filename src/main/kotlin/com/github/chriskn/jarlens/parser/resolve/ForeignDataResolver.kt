package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.model.code.TypeHierarchy
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedMethod

/**
 * Sets the foreign data each method accesses (ATFD): fields of unrelated classes of the JAR, read or
 * written directly or through a getter or setter, which stands for the field behind it. Then drops
 * the recorded field accesses.
 *
 * Also sets the fields a method reaches through resolved accessors (ATFD Resolved): an abstract or interface
 * method whose implementations in the JAR are all plain getters or setters stands for their fields.
 *
 * Runs after [MethodKindResolver], as it needs the kind of every method, and before any class is
 * merged: only then are the true declaring class and the supertypes of every class known.
 */
object ForeignDataResolver {

    /**
     * @param isExcluded classes removed by `--exclude`; their fields are not counted, as for Ce, and they
     *   are no implementations of abstract accessors
     */
    fun resolve(classes: List<ParsedClass>, isExcluded: (String) -> Boolean): List<ParsedClass> {
        val jar = Jar(classes, isExcluded)
        return classes.map { cls ->
            val related = jar.relatedTo(cls.name)
            cls.copy(
                methods = cls.methods.map { method ->
                    val foreignData = jar.foreignData(method, related)
                    method.copy(
                        foreignDataAccesses = foreignData,
                        resolvedAccessorData = jar.resolvedAccessorData(method, related) - foreignData,
                        accesses = method.accesses.filterTo(LinkedHashSet()) { it.owner == method.declaringClass }
                    )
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

        // Methods without a body (abstract, interface), keyed like methodKeys, and their signatures for a cheap check
        private val abstractMethods = buildSet {
            classes.forEach { cls -> cls.methods.filter { !it.hasBody }.forEach { add("${cls.name}#${it.signature}") } }
        }
        private val abstractSignatures = abstractMethods.mapTo(HashSet()) { it.substringAfter('#') }

        // Non-excluded classes per supertype (transitive): the candidates for implementations
        private val subtypes: Map<String, List<String>> by lazy {
            HashMap<String, MutableList<String>>().also { subtypes ->
                classes.filterNot { isExcluded(it.name) }.forEach { cls ->
                    hierarchy.supertypesInResolutionOrder(cls.name).forEach { supertype ->
                        subtypes.getOrPut(supertype, ::mutableListOf).add(cls.name)
                    }
                }
            }
        }
        private val abstractAccessors = HashMap<String, AbstractAccessor?>()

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
            val throughAccessors = method.invokes
                .filter { isCandidate(it.toClass) }
                .mapNotNull { accessedField(it.toClass, it.toMethod) }
            if (direct.isEmpty() && throughAccessors.isEmpty()) return emptySet()

            return (direct + throughAccessors)
                .mapNotNull { declaredField(it) }
                .filterTo(HashSet()) { it.owner !in related && !isExcluded(it.owner) }
        }

        /**
         * The data the method reaches through abstract accessors. The fields behind an accessor's implementations
         * go through the ATFD rules for fields: declaring class, constants, related classes and exclusions. The
         * related rule applies to the fields, not to the called type: a class implementing the type itself still
         * counts the fields of other implementations.
         *
         * If one field remains, the call stands for that field. If several remain, the call reads one datum at run
         * time, which one is unknown: it counts once, as a datum of the type declaring the abstract accessor, named
         * by the fields behind it. So the getter and setter of one abstract property are one datum, like the getter
         * and setter of a field.
         */
        fun resolvedAccessorData(method: ParsedMethod, related: Set<String>): Set<FieldRef> {
            val accessors = method.invokes
                .filter { it.toMethod in abstractSignatures && it.toClass in fieldsByClass }
                .mapNotNull { abstractAccessor(it.toClass, it.toMethod) }
            if (accessors.isEmpty()) return emptySet()

            return accessors.mapNotNullTo(HashSet()) { accessor ->
                val fields = accessor.fields
                    .mapNotNull { declaredField(it) }
                    .filterTo(sortedSetOf(compareBy({ it.owner }, { it.name }))) {
                        it.owner !in related && !isExcluded(it.owner)
                    }
                when {
                    fields.size == 1 -> fields.single()
                    fields.isEmpty() || isExcluded(accessor.declaringType) -> null
                    else -> FieldRef(accessor.declaringType, fields.joinToString("|") { "${it.owner}.${it.name}" })
                }
            }
        }

        /**
         * For a call of [signature] on [owner] that resolves to a method without a body: the type declaring it and
         * the fields behind its implementations, the non-excluded classes with [owner] among their supertypes that
         * declare it with a body, if there is one and all are getters or setters. Null otherwise. Cached per owner
         * and signature.
         */
        private fun abstractAccessor(owner: String, signature: String): AbstractAccessor? {
            val key = "$owner#$signature"
            // getOrPut does not keep null: most candidates are not abstract accessors, so cache them explicitly
            if (key in abstractAccessors) return abstractAccessors[key]
            return findAbstractAccessor(owner, signature).also { abstractAccessors[key] = it }
        }

        private fun findAbstractAccessor(owner: String, signature: String): AbstractAccessor? {
            val declaring = hierarchy.firstDeclaring(owner) { "$it#$signature" in methodKeys }
                ?.takeIf { "$it#$signature" in abstractMethods }
                ?: return null
            val implementations = subtypes[owner].orEmpty()
                .map { "$it#$signature" }
                .filter { it in methodKeys && it !in abstractMethods }
            val fields = implementations.map { accessedFields[it] }
            return if (implementations.isEmpty() || fields.any { it == null }) {
                null
            } else {
                AbstractAccessor(declaring, fields.filterNotNull())
            }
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

        private fun nestOf(className: String) = NestNames.root(className)
    }

    private val ParsedMethod.signature: String get() = name + descriptor

    /** An abstract accessor: the type declaring it and the fields behind its plain implementations. */
    private class AbstractAccessor(val declaringType: String, val fields: List<FieldRef>)
}
