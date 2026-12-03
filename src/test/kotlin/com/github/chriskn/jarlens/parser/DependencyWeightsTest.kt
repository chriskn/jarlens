package com.github.chriskn.jarlens.parser

import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.parser.asm.ClassInfoVisitor
import com.github.chriskn.jarlens.parser.resolve.ClassMerger
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.objectweb.asm.ClassReader

class DependencyWeightsTest : FunSpec({

    fun parse(name: String): ParsedClass {
        val bytes = DependencyWeightsTest::class.java.classLoader.getResourceAsStream("$name.class")!!.readBytes()
        val visitor = ClassInfoVisitor()
        ClassReader(bytes).accept(visitor, ClassReader.SKIP_FRAMES)
        return visitor.toParseResult()
    }

    val source = parse("fixtures/weights/Source")

    test("a field counts once, however often it names the target") {
        // first, second, call (descriptor, two calls and the return), twice (two creations), lambda body
        source.dependencyWeights["fixtures/weights/Target"] shouldBe 5
    }

    test("the class header is one member; the constructor is another") {
        // header: superclass and interface; the constructor calls Base.<init>
        source.dependencyWeights["fixtures/weights/Base"] shouldBe 2
        source.dependencyWeights["fixtures/weights/Marker"] shouldBe 1
    }

    test("every dependency has a weight of at least one and no weight is without a dependency") {
        source.dependencyWeights.keys shouldBe source.typedDependencies.keys
        source.dependencyWeights.values.all { it >= 1 } shouldBe true
    }

    test("a Kotlin class counts fields, getters, the constructor and the method") {
        parse("fixtures/weights/KSource").dependencyWeights["fixtures/weights/Target"] shouldBe 6
    }

    fun aClass(name: String, weights: Map<String, Int>) = ParsedClass(
        name = name,
        superName = null,
        interfaces = emptyList(),
        methods = emptyList(),
        dependencies = weights.keys,
        typedDependencies = weights.mapValues { DependencyType.DEPENDENCY },
        innerClassInfo = null,
        dependencyWeights = weights
    )

    test("merging nested classes sums the weights under the rewritten names and drops the self reference") {
        val merged = ClassMerger.mergeNestedClasses(
            listOf(
                aClass("p/A", mapOf("p/X\$Y" to 2, "p/A\$B" to 1)),
                aClass("p/A\$B", mapOf("p/X" to 3, "p/A" to 4, "p/Z" to 1)),
                aClass("p/X", emptyMap()),
                aClass("p/X\$Y", emptyMap())
            )
        ).associateBy { it.name }
        merged.getValue("p/A").dependencyWeights shouldBe mapOf("p/X" to 5, "p/Z" to 1)
    }

    test("a class that is not merged follows the rename of the classes it names") {
        val merged = ClassMerger.mergeNestedClasses(
            listOf(
                aClass("p/C", mapOf("p/X\$Y" to 2, "p/X" to 1)),
                aClass("p/X", emptyMap()),
                aClass("p/X\$Y", emptyMap())
            )
        ).associateBy { it.name }
        merged.getValue("p/C").dependencyWeights shouldBe mapOf("p/X" to 3)
    }

    test("merging an anonymous class adds its weights to the host") {
        val host = aClass("p/H", mapOf("p/T" to 1))
        val anonymous = aClass("p/H\$1", mapOf("p/T" to 2, "p/H" to 1))
            .copy(innerClassInfo = InnerClassInfo("p/H", null, isAnonymous = true, isLocal = false))
        ClassMerger.mergeAnonymousClasses(listOf(host, anonymous)).single().dependencyWeights shouldBe mapOf("p/T" to 3)
    }

    test("a class never weighs itself") {
        source.dependencyWeights.containsKey("fixtures/weights/Source") shouldBe false
    }
})
