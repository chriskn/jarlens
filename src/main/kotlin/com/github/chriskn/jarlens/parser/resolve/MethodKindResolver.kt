package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.parser.BodyShape
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedMethod

/**
 * Sets the kind of every method, then drops the body shapes.
 *
 * Runs right after parsing and before any class is merged: only then is the true declaring class of
 * each method known, together with all class names of the JAR, the synthetic accessors of other
 * classes and the outer class of each Kotlin companion.
 */
object MethodKindResolver {

    fun resolve(classes: List<ParsedClass>): List<ParsedClass> {
        val byName = classes.associateBy { it.name }
        val accessors = syntheticAccessors(classes)

        return classes.map { cls ->
            val context = object : KindContext {
                override val ownTypes = ownTypesOf(cls, byName)
                override fun isInJar(owner: String) = owner in byName
                override fun syntheticFieldAccessor(owner: String, method: String) = accessors["$owner.$method"]
            }
            cls.copy(methods = cls.methods.map { classify(it, context) })
        }
    }

    private fun classify(method: ParsedMethod, context: KindContext): ParsedMethod {
        val result = MethodKindClassifier.classify(
            name = method.name,
            descriptor = method.descriptor,
            isStatic = method.isStatic,
            isSynthetic = method.isSynthetic,
            shape = method.shape ?: BodyShape.EMPTY,
            context = context
        )
        return method.copy(kind = result.kind, accessedField = result.accessedField, shape = null)
    }

    /** Synthetic static accessors of all classes, keyed by `owner.name+descriptor`. */
    private fun syntheticAccessors(classes: List<ParsedClass>): Map<String, FieldRef> =
        buildMap {
            classes.forEach { cls ->
                cls.methods.filter { it.isSynthetic }.forEach { method ->
                    val field = MethodKindClassifier.syntheticAccessorField(
                        method.descriptor,
                        method.isStatic,
                        method.shape ?: BodyShape.EMPTY
                    )
                    if (field != null) put("${cls.name}.${method.name}${method.descriptor}", field)
                }
            }
        }

    /**
     * The class itself and, for a Kotlin companion, its outer class. A companion is recognised
     * without names: the outer class holds a static final field of the nested class's type.
     */
    private fun ownTypesOf(cls: ParsedClass, byName: Map<String, ParsedClass>): Set<String> {
        val outerName = cls.innerClassInfo?.outerName ?: cls.name.substringBeforeLast('$', "")
        val outer = byName[outerName]
        val isCompanion = outer != null && outer.fields.any {
            it.isStatic && it.isFinal && it.descriptor == "L${cls.name};"
        }
        return if (isCompanion) setOf(cls.name, outerName) else setOf(cls.name)
    }
}
