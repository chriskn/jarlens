package com.github.chriskn.jarlens.parser

import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.parser.resolve.ForeignDataResolver
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val P = "com/example/"

private fun ref(owner: String, name: String) = FieldRef(P + owner, name)

private fun type(
    name: String,
    superName: String = "java/lang/Object",
    interfaces: List<String> = emptyList(),
    fields: List<String> = emptyList(),
    methods: List<ParsedMethod> = emptyList()
) = ParsedClass(
    name = P + name,
    superName = if (superName.contains('/')) superName else P + superName,
    interfaces = interfaces.map { P + it },
    methods = methods,
    dependencies = emptySet(),
    typedDependencies = emptyMap(),
    innerClassInfo = null,
    fields = fields.map { ParsedField(name = it, descriptor = "I") }
)

private fun abstractGetter(name: String) = ParsedMethod(name, "()I", emptySet(), hasBody = false)

private fun getter(name: String, owner: String, field: String) =
    ParsedMethod(name, "()I", emptySet(), kind = MethodKind.GETTER, accessedField = ref(owner, field))

private fun withLogic(name: String) = ParsedMethod(name, "()I", emptySet())

/** The method `use()V` of [owner], calling `callee.signature` for each of [calls] and reading [fields]. */
private fun use(owner: String, calls: List<Pair<String, String>>, fields: List<FieldRef> = emptyList()) = ParsedMethod(
    name = "use",
    descriptor = "()V",
    dependencies = emptySet(),
    accesses = fields.toSet(),
    invokes = calls.map { (callee, signature) ->
        Invocation(P + owner, "use()V", P + callee, signature, DependencyType.DEPENDENCY)
    }
)

/** The `use` method of [reader] after resolving: its ATFD fields and the extra fields through resolved accessors. */
private fun accesses(
    classes: List<ParsedClass>,
    reader: String = "Reader",
    isExcluded: (String) -> Boolean = { false }
): Pair<Set<FieldRef>, Set<FieldRef>> {
    val use = ForeignDataResolver.resolve(classes, isExcluded)
        .single { it.name == P + reader }
        .methods.single { it.name == "use" }
    return use.foreignDataAccesses to use.resolvedAccessorData
}

private fun resolved(classes: List<ParsedClass>, isExcluded: (String) -> Boolean = { false }) =
    accesses(classes, isExcluded = isExcluded).second

class ResolvedAccessorTest : FunSpec({

    val node = type("Node", methods = listOf(abstractGetter("getType")))
    val leaf = type(
        "Leaf",
        interfaces = listOf("Node"),
        fields = listOf("type"),
        methods = listOf(getter("getType", "Leaf", "type"))
    )

    context("an interface or abstract accessor whose JAR implementations are all plain accessors") {
        test("stands for the field of its implementation; ATFD itself is unchanged") {
            val reader = type("Reader", methods = listOf(use("Reader", listOf("Node" to "getType()I"))))

            accesses(listOf(node, leaf, reader)) shouldBe (emptySet<FieldRef>() to setOf(ref("Leaf", "type")))
        }

        test("an abstract method of an abstract class") {
            val base = type("Base", methods = listOf(abstractGetter("getId")))
            val entity = type(
                "Entity",
                superName = "Base",
                fields = listOf("id"),
                methods = listOf(getter("getId", "Entity", "id"))
            )
            val reader = type("Reader", methods = listOf(use("Reader", listOf("Base" to "getId()I"))))

            resolved(listOf(base, entity, reader)) shouldBe setOf(ref("Entity", "id"))
        }

        test("implementations are found through all supertypes, transitively") {
            val abstractNode = type("AbstractNode", interfaces = listOf("Node"))
            val deep = type(
                "Deep",
                superName = "AbstractNode",
                fields = listOf("t"),
                methods = listOf(getter("getType", "Deep", "t"))
            )
            val reader = type("Reader", methods = listOf(use("Reader", listOf("Node" to "getType()I"))))

            resolved(listOf(node, abstractNode, deep, reader)) shouldBe setOf(ref("Deep", "t"))
        }

        test("only implementations of the called type count") {
            // Called through SubNode: an implementation of Node alone is never the receiver
            val subNode = type("SubNode", interfaces = listOf("Node"))
            val subLeaf = type(
                "SubLeaf",
                interfaces = listOf("SubNode"),
                fields = listOf("s"),
                methods = listOf(getter("getType", "SubLeaf", "s"))
            )
            val other = type("Other", interfaces = listOf("Node"), methods = listOf(withLogic("getType")))
            val reader = type("Reader", methods = listOf(use("Reader", listOf("SubNode" to "getType()I"))))

            resolved(listOf(node, subNode, subLeaf, other, reader)) shouldBe setOf(ref("SubLeaf", "s"))
        }
    }

    context("several plain implementations") {
        fun abstractSetter(name: String) = ParsedMethod(name, "(I)V", emptySet(), hasBody = false)
        fun setter(name: String, owner: String, field: String) =
            ParsedMethod(name, "(I)V", emptySet(), kind = MethodKind.SETTER, accessedField = ref(owner, field))

        val property = type("Node", methods = listOf(abstractGetter("getType"), abstractSetter("setType")))
        val first = type(
            "Leaf",
            interfaces = listOf("Node"),
            fields = listOf("type"),
            methods = listOf(getter("getType", "Leaf", "type"), setter("setType", "Leaf", "type"))
        )
        val second = type(
            "Branch",
            interfaces = listOf("Node"),
            fields = listOf("kind"),
            methods = listOf(getter("getType", "Branch", "kind"), setter("setType", "Branch", "kind"))
        )

        test("the abstract accessor counts once, owned by the type that declares it") {
            val reader = type("Reader", methods = listOf(use("Reader", listOf("Node" to "getType()I"))))

            resolved(listOf(property, first, second, reader)).map { it.owner } shouldBe listOf(P + "Node")
        }

        test("the getter and the setter of one abstract property count once, like those of a field") {
            val reader = type(
                "Reader",
                methods = listOf(use("Reader", listOf("Node" to "getType()I", "Node" to "setType(I)V")))
            )

            resolved(listOf(property, first, second, reader)).size shouldBe 1
        }

        test("abstract accessors of different data count once each") {
            val sized = property.copy(methods = property.methods + abstractGetter("getSize"))
            val sizedFirst = type(
                "Leaf",
                interfaces = listOf("Node"),
                fields = listOf("type", "size"),
                methods = first.methods + getter("getSize", "Leaf", "size")
            )
            val sizedSecond = type(
                "Branch",
                interfaces = listOf("Node"),
                fields = listOf("kind", "count"),
                methods = second.methods + getter("getSize", "Branch", "count")
            )
            val reader = type(
                "Reader",
                methods = listOf(use("Reader", listOf("Node" to "getType()I", "Node" to "getSize()I")))
            )

            resolved(listOf(sized, sizedFirst, sizedSecond, reader)).size shouldBe 2
        }

        test("an excluded declaring type is not counted") {
            val reader = type("Reader", methods = listOf(use("Reader", listOf("Node" to "getType()I"))))

            resolved(listOf(property, first, second, reader), isExcluded = { it == P + "Node" }) shouldBe emptySet()
        }
    }

    context("not resolved") {
        test("one implementation with logic leaves the call uncounted") {
            val other = type("Other", interfaces = listOf("Node"), methods = listOf(withLogic("getType")))
            val reader = type("Reader", methods = listOf(use("Reader", listOf("Node" to "getType()I"))))

            resolved(listOf(node, leaf, other, reader)) shouldBe emptySet()
        }

        test("an abstract method without implementations in the JAR") {
            val reader = type("Reader", methods = listOf(use("Reader", listOf("Node" to "getType()I"))))

            resolved(listOf(node, reader)) shouldBe emptySet()
        }

        test("a default method has a body and is not abstract") {
            val withDefault = type("Node", methods = listOf(withLogic("getType")))
            val reader = type("Reader", methods = listOf(use("Reader", listOf("Node" to "getType()I"))))

            resolved(listOf(withDefault, leaf, reader)) shouldBe emptySet()
        }

        test("a call to a concrete accessor is plain ATFD, not resolved") {
            val reader = type("Reader", methods = listOf(use("Reader", listOf("Leaf" to "getType()I"))))

            accesses(listOf(node, leaf, reader)) shouldBe (setOf(ref("Leaf", "type")) to emptySet())
        }
    }

    context("the ATFD rules apply to the fields behind the implementations") {
        test("a field the method already accesses directly is not counted again") {
            val reader = type(
                "Reader",
                methods = listOf(use("Reader", listOf("Node" to "getType()I"), fields = listOf(ref("Leaf", "type"))))
            )

            accesses(listOf(node, leaf, reader)) shouldBe (setOf(ref("Leaf", "type")) to emptySet())
        }

        test("the field of an implementation in the caller's nest is related; the others count") {
            // The reader implements Node itself; the related rule applies to the field, not to Node
            val reader = type(
                "Reader",
                interfaces = listOf("Node"),
                fields = listOf("own"),
                methods = listOf(getter("getType", "Reader", "own"), use("Reader", listOf("Node" to "getType()I")))
            )

            resolved(listOf(node, leaf, reader)) shouldBe setOf(ref("Leaf", "type"))
        }

        test("excluded classes are no implementations, and their fields do not count") {
            val excludedWithLogic = type(
                "Excluded",
                interfaces = listOf("Node"),
                methods = listOf(withLogic("getType"))
            )
            val reader = type("Reader", methods = listOf(use("Reader", listOf("Node" to "getType()I"))))

            resolved(listOf(node, leaf, excludedWithLogic, reader), isExcluded = { it == P + "Excluded" }) shouldBe
                setOf(ref("Leaf", "type"))
            resolved(listOf(node, leaf, reader), isExcluded = { it == P + "Leaf" }) shouldBe emptySet()
        }

        test("a static final field behind an implementation is a constant") {
            val constantLeaf = leaf.copy(
                fields = listOf(ParsedField(name = "type", descriptor = "I", isStatic = true, isFinal = true))
            )
            val reader = type("Reader", methods = listOf(use("Reader", listOf("Node" to "getType()I"))))

            resolved(listOf(node, constantLeaf, reader)) shouldBe emptySet()
        }
    }
})
