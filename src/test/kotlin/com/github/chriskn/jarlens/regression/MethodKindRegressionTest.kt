package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.model.code.MethodKind.CONSTRUCTOR
import com.github.chriskn.jarlens.model.code.MethodKind.DELEGATE
import com.github.chriskn.jarlens.model.code.MethodKind.FACTORY
import com.github.chriskn.jarlens.model.code.MethodKind.GETTER
import com.github.chriskn.jarlens.model.code.MethodKind.OTHER
import com.github.chriskn.jarlens.model.code.MethodKind.SETTER
import com.github.chriskn.jarlens.testdata.accessorRatio
import com.github.chriskn.jarlens.testdata.constructorCount
import com.github.chriskn.jarlens.testdata.delegateCount
import com.github.chriskn.jarlens.testdata.delegationRatio
import com.github.chriskn.jarlens.testdata.factoryCount
import com.github.chriskn.jarlens.testdata.getterCount
import com.github.chriskn.jarlens.testdata.setterCount
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val P = "fixtures.kinds"

/** Expected kind per `Class.method`, hand-checked against javap output of the Java and Kotlin fixtures. */
private val expected: Map<String, MethodKind> = buildMap {
    fun kinds(cls: String, kind: MethodKind, vararg methods: String) = methods.forEach { put("$P.$cls.$it", kind) }

    // Java: bean
    kinds("Bean", GETTER, "getName", "getAge", "isActive", "getCounter")
    kinds("Bean", SETTER, "setName", "setAge", "setActive", "setCounter")
    kinds("Bean", OTHER, "getX", "setX", "withAge", "trimmedName", "getItems", "getAgeLogged")
    kinds("Bean", CONSTRUCTOR, "<init>")
    // Java: record
    kinds("Point", GETTER, "x", "label")
    kinds("Point", OTHER, "toString", "hashCode", "equals")
    // Java: factory and delegate
    kinds("Shapes", FACTORY, "circle")
    kinds("Shapes", OTHER, "of")
    kinds("Forwarder", DELEGATE, "run")
    kinds("Forwarder", OTHER, "next")
    kinds("Forwarder", CONSTRUCTOR, "<init>")

    // Kotlin: properties
    kinds("KBean", GETTER, "getName", "getNick", "getAge", "getTitle")
    kinds("KBean", SETTER, "setName", "setNick", "setAge", "setTitle")
    kinds("KBean", OTHER, "getX", "setX", "getLazyName", "copyOfItems")
    // Kotlin: object, companion, top-level
    kinds("Registry", GETTER, "getCount", "getLabel")
    kinds("Registry", SETTER, "setCount", "setLabel")
    kinds("WithCompanion", GETTER, "getShared")
    kinds("WithCompanion", SETTER, "setShared")
    kinds("WithCompanion", OTHER, "create")
    kinds("KTopKt", GETTER, "getTopLevel", "getTopLate")
    kinds("KTopKt", SETTER, "setTopLevel", "setTopLate")
    kinds("KTopKt", FACTORY, "circle")
    // Kotlin: data class, delegates
    kinds("KPoint", GETTER, "getX", "getLabel", "component1", "component2")
    kinds("KPoint", OTHER, "copy")
    kinds("KForwarder", DELEGATE, "run")
    kinds("KWrapper", DELEGATE, "run")
}

class MethodKindRegressionTest : FunSpec({

    listOf(false, true).forEach { mergeNested ->
        context("method kinds with mergeNested=$mergeNested") {
            val result = FixtureJar.analyze("fixtures/kinds", mergeNested = mergeNested)
            val actual = result.packages.flatMap { it.classes }.flatMap { cls ->
                cls.methods.map { "${cls.name.substringBefore('$')}.${it.name}" to it.kind }
            }.toMap()

            expected.forEach { (key, kind) ->
                test(key) { actual[key] shouldBe kind }
            }
        }
    }

    context("a Kotlin data class and a Java record with the same properties") {
        val classes = FixtureJar.analyze("fixtures/kinds").packages.flatMap { it.classes }.associateBy { it.name }
        val record = classes.getValue("$P.Point")
        val data = classes.getValue("$P.KPoint")

        test("have the same kind counts") {
            data.getterCount shouldBe record.getterCount
            data.setterCount shouldBe record.setterCount
            data.constructorCount shouldBe record.constructorCount
            data.factoryCount shouldBe record.factoryCount
            data.delegateCount shouldBe record.delegateCount
        }

        test("have the same ratios") {
            data.accessorRatio shouldBe record.accessorRatio
            data.delegationRatio shouldBe record.delegationRatio
        }
    }

    context("accessed field") {
        val result = FixtureJar.analyze("fixtures/kinds")
        val classes = result.packages.flatMap { it.classes }.associateBy { it.name }

        test("a getter and a setter name their field") {
            val bean = classes.getValue("$P.Bean")
            bean.methods.first { it.name == "getAge" }.accessedField?.name shouldBe "age"
            bean.methods.first { it.name == "setAge" }.accessedField?.owner shouldBe "$P.Bean"
        }

        test("a Kotlin companion property resolves to the field of the outer class") {
            val companion = classes.getValue("$P.WithCompanion\$Companion")
            val field = companion.methods.first { it.name == "getShared" }.accessedField
            field?.owner shouldBe "$P.WithCompanion"
            field?.name shouldBe "shared"
        }

        test("other kinds carry no accessed field") {
            classes.getValue("$P.Shapes").methods.all { it.accessedField == null } shouldBe true
        }
    }
})
