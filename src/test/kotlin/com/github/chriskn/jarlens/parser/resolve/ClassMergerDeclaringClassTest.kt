package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.parser.InnerClassInfo
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedMethod
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/** Merged methods keep the class they were compiled into (18-01 step 3, bug 4). */
class ClassMergerDeclaringClassTest : FunSpec({

    test("merged methods keep the class they were compiled into (bug 4)") {
        fun cls(name: String, inner: InnerClassInfo?) = ParsedClass(
            name = name,
            superName = "java/lang/Object",
            interfaces = emptyList(),
            methods = listOf(
                ParsedMethod(name = "run", descriptor = "()V", dependencies = emptySet(), declaringClass = name)
            ),
            dependencies = emptySet(),
            typedDependencies = emptyMap(),
            innerClassInfo = inner
        )
        val host = cls("com/example/Foo", null)
        val anonymous = cls(
            "com/example/Foo\$1",
            InnerClassInfo("com/example/Foo", null, isAnonymous = true, isLocal = false)
        )
        val nested = cls(
            "com/example/Foo\$Inner",
            InnerClassInfo("com/example/Foo", "Inner", isAnonymous = false, isLocal = false)
        )

        val anonymousMerged = ClassMerger.mergeAnonymousClasses(listOf(host, anonymous, nested))
        val allMerged = ClassMerger.mergeNestedClasses(anonymousMerged)

        anonymousMerged.single { it.name == "com/example/Foo" }.methods.map { it.declaringClass } shouldBe
            listOf("com/example/Foo", "com/example/Foo\$1")
        allMerged.single().methods.map { it.declaringClass } shouldBe
            listOf("com/example/Foo", "com/example/Foo\$1", "com/example/Foo\$Inner")
    }
})
