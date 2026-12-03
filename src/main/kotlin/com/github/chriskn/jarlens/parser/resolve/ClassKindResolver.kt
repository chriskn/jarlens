package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedMethod

/**
 * Sets the kind of every class and flags its generated methods. The first matching kind rule wins:
 * Annotation, Interface, Enum, Record, then the Kotlin kinds FileFacade, Synthetic, Companion, Object and
 * DataClass, then Abstract and Class. A synthetic class flag makes a class Synthetic as well.
 *
 * The Kotlin kinds require `kotlin.Metadata`, so Java singletons with `INSTANCE` stay classes. Runs before any
 * class is merged, because a companion is recognised through its outer class.
 */
object ClassKindResolver {
    // The `k` values of kotlin.Metadata
    private const val CLASS = 1
    private const val FILE_FACADE = 2
    private const val SYNTHETIC_CLASS = 3
    private const val MULTI_FILE_FACADE = 4
    private const val MULTI_FILE_PART = 5
    private val FILE_FACADES = setOf(FILE_FACADE, MULTI_FILE_FACADE, MULTI_FILE_PART)

    private val COMPONENT = Regex("component[1-9][0-9]*")
    private val OBJECT_METHODS = setOf("equals(Ljava/lang/Object;)Z", "hashCode()I", "toString()Ljava/lang/String;")

    /** Sets the kind of every class and flags the methods the compiler generated for it. */
    fun resolve(classes: List<ParsedClass>): List<ParsedClass> {
        val byName = classes.associateBy { it.name }
        return classes.map { cls ->
            val kind = kindOf(cls, byName)
            cls.copy(
                kind = kind,
                methods = cls.methods.map { if (isGenerated(it, cls.name, kind)) it.copy(isGenerated = true) else it }
            )
        }
    }

    /**
     * Generated methods (Generated Methods): synthetic and bridge methods, including `$default` stubs, except
     * lambda bodies, which are code of the class; for a data class `componentN()`, `copy` and `copy$default`;
     * for a data class or record `equals`, `hashCode` and `toString` (a user-written one is counted too); for an
     * enum the static `values()` and `valueOf(String)`.
     */
    private fun isGenerated(method: ParsedMethod, owner: String, kind: ClassKind): Boolean {
        val signature = method.name + method.descriptor
        return when {
            method.isSynthetic -> !Method.isLambdaName(method.name)
            kind == ClassKind.DATA_CLASS && isDataClassMember(method, owner) -> true
            kind == ClassKind.DATA_CLASS || kind == ClassKind.RECORD -> signature in OBJECT_METHODS
            kind == ClassKind.ENUM ->
                method.isStatic &&
                    (signature == "values()[L$owner;" || signature == "valueOf(Ljava/lang/String;)L$owner;")
            else -> false
        }
    }

    private fun isDataClassMember(method: ParsedMethod, owner: String): Boolean = when {
        COMPONENT.matches(method.name) -> method.descriptor.startsWith("()")
        method.name == "copy" -> method.descriptor.endsWith(")L$owner;")
        else -> method.name == "copy\$default"
    }

    private fun kindOf(cls: ParsedClass, byName: Map<String, ParsedClass>): ClassKind = when {
        cls.isAnnotation -> ClassKind.ANNOTATION
        cls.isInterface -> ClassKind.INTERFACE
        cls.isEnum -> ClassKind.ENUM
        cls.superName == "java/lang/Record" -> ClassKind.RECORD
        cls.kotlinKind in FILE_FACADES -> ClassKind.FILE_FACADE
        cls.kotlinKind == SYNTHETIC_CLASS || cls.isSynthetic -> ClassKind.SYNTHETIC
        else -> kotlinClassKind(cls, byName) ?: if (cls.isAbstract) ClassKind.ABSTRACT else ClassKind.CLASS
    }

    /** Companion, Object or DataClass for a Kotlin class (k = 1); null for any other class. */
    private fun kotlinClassKind(cls: ParsedClass, byName: Map<String, ParsedClass>): ClassKind? = when {
        cls.kotlinKind != CLASS -> null
        isCompanion(cls, byName) -> ClassKind.COMPANION
        isObject(cls) -> ClassKind.OBJECT
        isDataClass(cls) -> ClassKind.DATA_CLASS
        else -> null
    }

    /**
     * The outer class holds the companion in a static final field named like it (`Companion`, or the name of a
     * named companion). A companion has no `INSTANCE` field. The field name keeps out nested classes that a
     * companion `val` stores in the outer class (`val DEFAULT = Config()`).
     */
    private fun isCompanion(cls: ParsedClass, byName: Map<String, ParsedClass>): Boolean {
        val outerName = cls.innerClassInfo?.outerName ?: cls.name.substringBeforeLast('$', "")
        val simpleName = cls.innerClassInfo?.innerName ?: cls.name.substringAfterLast('$')
        val outer = byName[outerName] ?: return false
        return outer.fields.any {
            it.isStatic && it.isFinal && it.name == simpleName && it.descriptor == "L${cls.name};"
        }
    }

    /** A `public static final INSTANCE` of its own type (Kotlin `object` and `data object`). */
    private fun isObject(cls: ParsedClass): Boolean = cls.fields.any {
        it.name == "INSTANCE" && it.isStatic && it.isFinal && it.visibility == Visibility.PUBLIC &&
            it.descriptor == "L${cls.name};"
    }

    /** `component1()` and a `copy` returning its own type. */
    private fun isDataClass(cls: ParsedClass): Boolean =
        cls.methods.any { it.name == "component1" && it.descriptor.startsWith("()") } &&
            cls.methods.any { it.name == "copy" && it.descriptor.endsWith(")L${cls.name};") }
}
