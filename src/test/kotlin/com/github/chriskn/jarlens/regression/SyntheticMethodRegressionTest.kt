package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.classNamed
import com.github.chriskn.jarlens.export.table.row.SyntheticMethodRows
import com.github.chriskn.jarlens.model.code.SyntheticKind
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe

private const val P = "fixtures.synthetics"

/** The compiler-generated methods that methods.csv leaves out: a class lists them in synthetic-methods. */
class SyntheticMethodRegressionTest : FunSpec({

    val result = FixtureJar.analyze("fixtures/synthetics")
    fun synthetics(
        cls: String
    ) = result.classNamed("$P.$cls").syntheticMethods.associate { (it.name + it.descriptor) to it.kind }

    test("a generic compareTo has its bridge compareTo(Object), hand-checked against javap") {
        synthetics("Cmp") shouldBe mapOf("compareTo(Ljava/lang/Object;)I" to SyntheticKind.BRIDGE)
    }

    test("an enum has its synthetic \$values") {
        synthetics("Mode") shouldBe mapOf("\$values()[Lfixtures/synthetics/Mode;" to SyntheticKind.SYNTHETIC)
    }

    test("a Kotlin default-argument stub and an accessor are synthetic") {
        val kotlin = synthetics("KSynthetics")

        kotlin.keys.any { it.startsWith("greet\$default(") } shouldBe true
        kotlin.keys.any { it.startsWith("access\$getSecret\$p(") } shouldBe true
        kotlin.values.all { it == SyntheticKind.SYNTHETIC } shouldBe true
    }

    test("a lambda body is a method of the class, not a synthetic method") {
        val cmp = result.classNamed("$P.Cmp")

        cmp.methods.map { it.name } shouldContain "lambda\$task\$0"
        cmp.syntheticMethods.none { it.name.startsWith("lambda$") } shouldBe true
    }

    test("the methods of methods.csv do not change: no synthetic method is among them") {
        val counted = result.packages.flatMap { it.classes }.flatMap { c -> c.methods.map { it.name + it.descriptor } }

        counted.none { it == "compareTo(Ljava/lang/Object;)I" } shouldBe true
    }

    test("a constructor with the DefaultConstructorMarker is listed, a class without generated methods lists none") {
        result.classNamed("$P.KSynthetics\$Companion").syntheticMethods.map { it.name } shouldBe listOf("<init>")
        result.classNamed("$P.Cmp").syntheticMethods.none { it.name == "task" }.shouldBeTrue()
    }

    test("the rows carry package, class, method, descriptor, kind and declaring class, and two runs agree") {
        val rows = SyntheticMethodRows.rows(result)

        rows shouldContain listOf(P, "$P.Cmp", "compareTo", "(Ljava/lang/Object;)I", "BRIDGE", "$P.Cmp")
        SyntheticMethodRows.HEADERS shouldBe
            listOf("Package", "Class", "Method", "Descriptor", "Kind", "Declaring Class")
        SyntheticMethodRows.rows(FixtureJar.analyze("fixtures/synthetics")) shouldBe rows
    }
})
