package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.export.table.row.NodeRows
import com.github.chriskn.jarlens.filter.ExclusionFilter
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.ExternalDependency
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

class ExternalDependencyRegressionTest : FunSpec({

    fun externals(mergeNested: Boolean = false, exclusionFilter: ExclusionFilter = ExclusionFilter.NONE) =
        FixtureJar.analyze("fixtures/externals", mergeNested = mergeNested, exclusionFilter = exclusionFilter)
            .externalDependencies

    fun List<ExternalDependency>.of(from: String, to: String) = singleOrNull { it.from == from && it.to == to }

    test("a JDK class is listed with its package, weight and the JDK flag") {
        val list = externals().of("fixtures.externals.Uses", "java.util.List")!!

        list.toPackage shouldBe "java.util"
        list.jdk shouldBe true
        list.weight shouldBe 2 // the field and the method; an array field names its element type
        list.type shouldBe DependencyType.COMPOSITION
    }

    test("a class of another library is listed and not marked as JDK") {
        val type = externals().of("fixtures.externals.Uses", "org.objectweb.asm.Type")!!

        type.toPackage shouldBe "org.objectweb.asm"
        type.jdk shouldBe false
        type.weight shouldBe 1
    }

    test("a class of the JAR is never external, with or without the exclusion") {
        externals().none { it.to.startsWith("fixtures.externals") } shouldBe true
        externals(exclusionFilter = ExclusionFilter(classPatterns = listOf("*.Excluded")))
            .none { it.to.startsWith("fixtures.externals") } shouldBe true
    }

    test("an array type names its element type") {
        externals().none { it.to.contains('[') || it.to.endsWith(";") } shouldBe true
    }

    test("a nested external class keeps its binary name, also when the nested classes are merged") {
        val merged = externals(mergeNested = true)

        merged.of("fixtures.externals.Outer", "java.util.Map\$Entry")!!.jdk shouldBe true
        merged.none { it.from.contains('$') } shouldBe true
        externals().of("fixtures.externals.Outer\$Inner", "java.util.Map\$Entry")!!.weight shouldBe 1
    }

    test("every pair is listed once and every weight is at least one") {
        val list = externals()

        list.map { it.from to it.to }.distinct().size shouldBe list.size
        list.all { it.weight >= 1 } shouldBe true
        list.none { it.to == it.from } shouldBe true
    }

    test("a class without any dependency is a node of nodes.csv") {
        val result = FixtureJar.analyze("fixtures/externals")

        NodeRows.rows(result).any { it[0] == "fixtures.externals.Lonely" && it[1] == "class" } shouldBe true
        result.graph.dependenciesOf("fixtures.externals.Lonely").isEmpty() shouldBe true
    }

    test("a JAR without external classes has none") {
        FixtureJar.analyze("fixtures/mergenested").externalDependencies
            .filterNot { it.jdk }.shouldBeEmpty()
    }
})
