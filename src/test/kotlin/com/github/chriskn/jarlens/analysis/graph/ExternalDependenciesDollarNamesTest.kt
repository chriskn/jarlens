package com.github.chriskn.jarlens.analysis.graph

import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedMethod
import com.github.chriskn.jarlens.parser.resolve.ClassMerger
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ExternalDependenciesDollarNamesTest : FunSpec({

    fun cls(name: String, vararg targets: String) = ParsedClass(
        name = name,
        superName = "java/lang/Object",
        interfaces = emptyList(),
        methods = listOf(ParsedMethod(name = "m", descriptor = "()V", dependencies = emptySet())),
        dependencies = targets.toSet(),
        typedDependencies = targets.associateWith { DependencyType.DEPENDENCY },
        innerClassInfo = null
    )

    test("a merged pseudo class of a dollar class is a class of the result, not an external dependency") {
        val jar = listOf(
            cls("pkg/Foo", "pkg/\$Foo\$Intercepted\$Exec", "java/util/List"),
            cls("pkg/\$Foo\$Intercepted\$Definition", "pkg/Foo"),
            cls("pkg/\$Foo\$Intercepted\$Exec", "pkg/Foo")
        )
        val analysedClasses = ClassMerger.mergeNestedClasses(jar)
        val external = ExternalDependencies.build(DomainModel.build(analysedClasses), analysedClasses, jar)

        analysedClasses.map { it.name }.sorted() shouldBe listOf("pkg/Foo", "pkg/\$Foo").sorted()
        external.map { it.to } shouldBe listOf("java.util.List")
    }
})
