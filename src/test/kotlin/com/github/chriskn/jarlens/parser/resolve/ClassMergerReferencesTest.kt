package com.github.chriskn.jarlens.parser.resolve

import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.parser.Invocation
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.parser.ParsedMethod
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val P = "com/example/"

private fun cls(name: String, references: String? = null) = ParsedClass(
    name = P + name,
    superName = "java/lang/Object",
    interfaces = emptyList(),
    methods = listOfNotNull(
        references?.let { target ->
            ParsedMethod(
                name = "use",
                descriptor = "()V",
                dependencies = setOf(P + target),
                invokes = listOf(
                    Invocation(P + name, "use()V", P + target, "go()V", DependencyType.DEPENDENCY)
                ),
                foreignDataAccesses = setOf(FieldRef(P + target, "x"))
            )
        }
    ),
    dependencies = setOfNotNull(references?.let { P + it }),
    typedDependencies = references?.let { mapOf(P + it to DependencyType.DEPENDENCY) }.orEmpty(),
    innerClassInfo = null
)

/** `--merge-nested`: a class without nested classes is not merged, but what it references may be. */
class ClassMergerReferencesTest : FunSpec({

    test("references of an unmerged class to a merged nested class point to its top-level class") {
        val merged = ClassMerger.mergeNestedClasses(
            listOf(cls("Reader", references = "Other\$Inner"), cls("Other"), cls("Other\$Inner"))
        )
        val reader = merged.single { it.name == P + "Reader" }
        val use = reader.methods.single()

        reader.dependencies shouldBe setOf(P + "Other")
        reader.typedDependencies shouldBe mapOf(P + "Other" to DependencyType.DEPENDENCY)
        use.invokes.single().toClass shouldBe P + "Other"
        use.invokes.single().fromClass shouldBe P + "Reader"
        use.foreignDataAccesses shouldBe setOf(FieldRef(P + "Other", "x"))
    }

    test("a nested class whose outer class is not in the JAR keeps its name, and so do references to it") {
        val merged = ClassMerger.mergeNestedClasses(
            listOf(cls("Reader", references = "Orphan\$Inner"), cls("Orphan\$Inner"))
        )

        merged.map { it.name }.toSet() shouldBe setOf(P + "Reader", P + "Orphan\$Inner")
        merged.single { it.name == P + "Reader" }.dependencies shouldBe setOf(P + "Orphan\$Inner")
    }
})
