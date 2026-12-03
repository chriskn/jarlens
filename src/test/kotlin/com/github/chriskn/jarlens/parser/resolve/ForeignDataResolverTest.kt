package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.parser.Invocation
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedField
import com.github.chriskn.jarlens.parser.ParsedMethod
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val P = "com/example/"

private fun ref(owner: String, name: String) = FieldRef(P + owner, name)

private fun cls(
    name: String,
    superName: String = "java/lang/Object",
    fields: List<ParsedField> = emptyList(),
    methods: List<ParsedMethod> = emptyList()
) = ParsedClass(
    name = P + name,
    superName = if (superName.contains('/')) superName else P + superName,
    interfaces = emptyList(),
    methods = methods,
    dependencies = emptySet(),
    typedDependencies = emptyMap(),
    innerClassInfo = null,
    fields = fields
)

private fun field(name: String, isStatic: Boolean = false, isFinal: Boolean = false) =
    ParsedField(name = name, descriptor = "I", isStatic = isStatic, isFinal = isFinal)

private fun accessor(name: String, kind: MethodKind, owner: String, field: String) = ParsedMethod(
    name = name,
    descriptor = if (kind == MethodKind.SETTER) "(I)V" else "()I",
    dependencies = emptySet(),
    kind = kind,
    accessedField = ref(owner, field)
)

private fun getter(name: String, owner: String, field: String) = accessor(name, MethodKind.GETTER, owner, field)

private fun other(name: String) = ParsedMethod(name = name, descriptor = "()I", dependencies = emptySet())

/** The method `use()V` of [owner], reading [fields] directly and calling `owner.signature` for each of [calls]. */
private fun use(owner: String, fields: List<FieldRef> = emptyList(), calls: List<Pair<String, String>> = emptyList()) =
    ParsedMethod(
        name = "use",
        descriptor = "()V",
        dependencies = emptySet(),
        accesses = fields.toSet(),
        invokes = calls.map { (callee, signature) ->
            val calleeClass = if (callee.contains('/')) callee else P + callee
            Invocation(P + owner, "use()V", calleeClass, signature, DependencyType.DEPENDENCY)
        }
    )

private fun foreignData(
    classes: List<ParsedClass>,
    reader: String = "Reader",
    isExcluded: (String) -> Boolean = { false }
): Set<FieldRef> =
    ForeignDataResolver.resolve(classes, isExcluded)
        .single { it.name == P + reader }
        .methods.single { it.name == "use" }
        .foreignDataAccesses

class ForeignDataResolverTest : FunSpec({

    val bean = cls(
        "Bean",
        fields = listOf(field("name"), field("count")),
        methods = listOf(
            getter("getName", "Bean", "name"),
            accessor("setName", MethodKind.SETTER, "Bean", "name"),
            other("compute")
        )
    )

    context("candidates: direct field access and accessor calls") {
        test("a direct access to a field of another class is foreign data") {
            val reader = cls("Reader", methods = listOf(use("Reader", fields = listOf(ref("Bean", "count")))))

            foreignData(listOf(bean, reader)) shouldBe setOf(ref("Bean", "count"))
        }

        test("a getter call stands for the field behind it") {
            val reader = cls("Reader", methods = listOf(use("Reader", calls = listOf("Bean" to "getName()I"))))

            foreignData(listOf(bean, reader)) shouldBe setOf(ref("Bean", "name"))
        }

        test("the getter and the setter of one field count once") {
            val reader = cls(
                "Reader",
                methods = listOf(use("Reader", calls = listOf("Bean" to "getName()I", "Bean" to "setName(I)V")))
            )

            foreignData(listOf(bean, reader)) shouldBe setOf(ref("Bean", "name"))
        }

        test("a call to a foreign method that is not an accessor is not foreign data") {
            val reader = cls("Reader", methods = listOf(use("Reader", calls = listOf("Bean" to "compute()I"))))

            foreignData(listOf(bean, reader)) shouldBe emptySet()
        }

        test("a getter inherited by the called class is found in its superclass") {
            val base = cls("Base", fields = listOf(field("x")), methods = listOf(getter("getX", "Base", "x")))
            val sub = cls("Sub", superName = "Base")
            val reader = cls("Reader", methods = listOf(use("Reader", calls = listOf("Sub" to "getX()I"))))

            foreignData(listOf(base, sub, reader)) shouldBe setOf(ref("Base", "x"))
        }

        test("an override with logic hides the getter of the superclass") {
            val base = cls("Base", fields = listOf(field("x")), methods = listOf(getter("getX", "Base", "x")))
            val sub = cls("Sub", superName = "Base", methods = listOf(other("getX")))
            val reader = cls("Reader", methods = listOf(use("Reader", calls = listOf("Sub" to "getX()I"))))

            foreignData(listOf(base, sub, reader)) shouldBe emptySet()
        }

        test("a getter reading an inherited field stands for the field of the superclass") {
            val base = cls("Base", fields = listOf(field("x")))
            val sub = cls("Sub", superName = "Base", methods = listOf(getter("getX", "Sub", "x")))
            val reader = cls("Reader", methods = listOf(use("Reader", calls = listOf("Sub" to "getX()I"))))

            foreignData(listOf(base, sub, reader)) shouldBe setOf(ref("Base", "x"))
        }
    }

    context("only classes of the JAR") {
        test("a field of a class outside the JAR is not foreign data") {
            val reader = cls(
                "Reader",
                methods = listOf(use("Reader", fields = listOf(FieldRef("java/awt/Point", "x"))))
            )

            foreignData(listOf(reader)) shouldBe emptySet()
        }

        test("a call into the JDK is not foreign data") {
            val reader = cls("Reader", methods = listOf(use("Reader", calls = listOf("java/util/List" to "size()I"))))

            foreignData(listOf(reader)) shouldBe emptySet()
        }

        test("a field inherited from a class outside the JAR is not foreign data") {
            val list = cls("MyList", superName = "java/util/AbstractList")
            val reader = cls("Reader", methods = listOf(use("Reader", fields = listOf(ref("MyList", "modCount")))))

            foreignData(listOf(list, reader)) shouldBe emptySet()
        }
    }

    context("the declaring class") {
        test("an access naming a subclass resolves to the superclass that declares the field") {
            val base = cls("Base", fields = listOf(field("x")))
            val sub = cls("Sub", superName = "Base")
            val reader = cls("Reader", methods = listOf(use("Reader", fields = listOf(ref("Sub", "x")))))

            foreignData(listOf(base, sub, reader)) shouldBe setOf(ref("Base", "x"))
        }

        test("a synthetic field, which is not among the parsed fields, is not foreign data") {
            val reader = cls("Reader", methods = listOf(use("Reader", fields = listOf(ref("Bean", "this\$0")))))

            foreignData(listOf(bean, reader)) shouldBe emptySet()
        }
    }

    context("constants") {
        val holder = cls(
            "Holder",
            fields = listOf(
                field("CONSTANT", isStatic = true, isFinal = true),
                field("shared", isStatic = true),
                field("id", isFinal = true)
            )
        )

        test("a static final field is not foreign data") {
            val reader = cls("Reader", methods = listOf(use("Reader", fields = listOf(ref("Holder", "CONSTANT")))))

            foreignData(listOf(holder, reader)) shouldBe emptySet()
        }

        test("a static field that is not final is foreign data") {
            val reader = cls("Reader", methods = listOf(use("Reader", fields = listOf(ref("Holder", "shared")))))

            foreignData(listOf(holder, reader)) shouldBe setOf(ref("Holder", "shared"))
        }

        test("a final instance field is foreign data") {
            val reader = cls("Reader", methods = listOf(use("Reader", fields = listOf(ref("Holder", "id")))))

            foreignData(listOf(holder, reader)) shouldBe setOf(ref("Holder", "id"))
        }
    }

    context("related classes") {
        test("a call to an own getter is not foreign data") {
            val reader = cls(
                "Reader",
                fields = listOf(field("y")),
                methods = listOf(getter("getY", "Reader", "y"), use("Reader", calls = listOf("Reader" to "getY()I")))
            )

            foreignData(listOf(reader)) shouldBe emptySet()
        }

        test("a field inherited by the reader is not foreign data") {
            val base = cls("Base", fields = listOf(field("x")), methods = listOf(getter("getX", "Base", "x")))
            val reader = cls(
                "Reader",
                superName = "Base",
                methods = listOf(use("Reader", calls = listOf("Base" to "getX()I")))
            )

            foreignData(listOf(base, reader)) shouldBe emptySet()
        }

        test("an anonymous class reading a field of its host is not foreign data") {
            val host = cls("Reader", fields = listOf(field("secret")))
            val anonymous = cls(
                "Reader\$1",
                methods = listOf(use("Reader\$1", fields = listOf(ref("Reader", "secret"))))
            )

            foreignData(listOf(host, anonymous), reader = "Reader\$1") shouldBe emptySet()
        }

        test("a nested class reading a field of its outer class is not foreign data") {
            val outer = cls("Reader", fields = listOf(field("x")))
            val inner = cls(
                "Reader\$Inner",
                methods = listOf(use("Reader\$Inner", fields = listOf(ref("Reader", "x"))))
            )

            foreignData(listOf(outer, inner), reader = "Reader\$Inner") shouldBe emptySet()
        }

        test("a field of a supertype of a nested class is not foreign data") {
            val base = cls("Base", fields = listOf(field("x")))
            val inner = cls("Reader\$Inner", superName = "Base")
            val reader = cls("Reader", methods = listOf(use("Reader", fields = listOf(ref("Base", "x")))))

            foreignData(listOf(base, inner, reader)) shouldBe emptySet()
        }

        test("a field of a nested class of another class is foreign data") {
            val other = cls("Other")
            val otherInner = cls("Other\$Inner", fields = listOf(field("y")))
            val reader = cls("Reader", methods = listOf(use("Reader", fields = listOf(ref("Other\$Inner", "y")))))

            foreignData(listOf(other, otherInner, reader)) shouldBe setOf(ref("Other\$Inner", "y"))
        }
    }

    context("exclusions") {
        test("a field declared in an excluded class is not foreign data") {
            val holder = cls("Holder", fields = listOf(field("x")))
            val reader = cls(
                "Reader",
                methods = listOf(use("Reader", fields = listOf(ref("Bean", "count"), ref("Holder", "x"))))
            )

            foreignData(listOf(bean, holder, reader), isExcluded = { it == P + "Bean" }) shouldBe
                setOf(ref("Holder", "x"))
        }
    }

    test("the recorded field accesses are dropped once resolved") {
        val reader = cls("Reader", methods = listOf(use("Reader", fields = listOf(ref("Bean", "count")))))

        val resolved = ForeignDataResolver.resolve(listOf(bean, reader)) { false }

        resolved.flatMap { it.methods }.all { it.fieldAccesses.isEmpty() } shouldBe true
    }
})
