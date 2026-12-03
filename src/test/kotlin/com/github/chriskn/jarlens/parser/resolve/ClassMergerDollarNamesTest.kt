package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.parser.InnerClassInfo
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedMethod
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe

class ClassMergerDollarNamesTest : FunSpec({

    fun cls(name: String, outer: String? = null, anonymous: Boolean = false) = ParsedClass(
        name = name,
        superName = "java/lang/Object",
        interfaces = emptyList(),
        methods = listOf(ParsedMethod(name = "m", descriptor = "()V", dependencies = emptySet())),
        dependencies = emptySet(),
        typedDependencies = emptyMap(),
        innerClassInfo = outer?.let {
            InnerClassInfo(outerName = it, innerName = null, isAnonymous = anonymous, isLocal = false)
        }
    )

    test("the leading dollar of a name is part of the simple name") {
        NestNames.root("pkg/\$Foo") shouldBe "pkg/\$Foo"
        NestNames.root("pkg/\$Foo\$Definition") shouldBe "pkg/\$Foo"
        NestNames.root("pkg/\$Foo\$Definition\$1") shouldBe "pkg/\$Foo"
        NestNames.root("pkg/A\$B\$C") shouldBe "pkg/A"
        NestNames.root("pkg/A") shouldBe "pkg/A"
        NestNames.root("\$Foo\$Bar") shouldBe "\$Foo"
    }

    test("a nested class of a dollar class merges into the dollar class, not into the package") {
        val result = ClassMerger.mergeNestedClasses(
            listOf(cls("pkg/\$Foo"), cls("pkg/\$Foo\$Definition"), cls("pkg/A"), cls("pkg/A\$B"))
        )
        result.map { it.name } shouldContainExactlyInAnyOrder listOf("pkg/\$Foo", "pkg/A")
        result.first { it.name == "pkg/\$Foo" }.methods.size shouldBe 2
    }

    test(
        "a nested dollar class without its outer class in the JAR keeps its name and is never merged into the package"
    ) {
        val result = ClassMerger.mergeNestedClasses(listOf(cls("pkg/\$Foo\$Definition")))
        result.map { it.name } shouldBe listOf("pkg/\$Foo\$Definition")
    }

    test("an anonymous class of a dollar class is merged into it") {
        val result = ClassMerger.mergeAnonymousClasses(
            listOf(cls("pkg/\$Foo"), cls("pkg/\$Foo\$1", outer = "pkg/\$Foo", anonymous = true))
        )
        result.map { it.name } shouldBe listOf("pkg/\$Foo")
    }

    test("an anonymous class without enclosing data falls back to the dollar-aware root") {
        val result = ClassMerger.mergeAnonymousClasses(
            listOf(
                cls("pkg/\$Foo"),
                cls(
                    "pkg/\$Foo\$1",
                    anonymous = true
                ).copy(innerClassInfo = InnerClassInfo(null, null, isAnonymous = true, isLocal = false))
            )
        )
        result.map { it.name } shouldBe listOf("pkg/\$Foo")
    }
})
