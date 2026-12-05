package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.accessorRatio
import com.github.chriskn.jarlens.testdata.constructorCount
import com.github.chriskn.jarlens.testdata.delegateCount
import com.github.chriskn.jarlens.testdata.delegationRatio
import com.github.chriskn.jarlens.testdata.factoryCount
import com.github.chriskn.jarlens.testdata.getterCount
import com.github.chriskn.jarlens.testdata.setterCount
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeNaN
import io.kotest.matchers.shouldBe

private fun method(name: String, kind: MethodKind, instructions: Int = 3) =
    Method(name = name, descriptor = "()V", instructionCount = instructions, kind = kind)

private fun classOf(vararg methods: Method) = aClass(
    name = "com.example.Foo",
    methods = methods.toList(),
    incomingDependencies = emptySet(),
    outgoingDependencies = emptySet()
)

class RoleMetricsTest : FunSpec({

    context("Method.isKotlinDataClassGenerated") {
        test("componentN, copy and copy\$default are generated") {
            listOf("component1", "component12", "copy", "copy\$default").forEach {
                method(it, MethodKind.OTHER).isKotlinDataClassGenerated shouldBe true
            }
        }

        test("similar names are not generated") {
            listOf("component", "componentX", "copyOf", "getCopy").forEach {
                method(it, MethodKind.OTHER).isKotlinDataClassGenerated shouldBe false
            }
        }
    }

    context("kind counts") {
        val bean = classOf(
            method("<init>", MethodKind.CONSTRUCTOR),
            method("<init>", MethodKind.CONSTRUCTOR),
            method("getA", MethodKind.GETTER),
            method("getB", MethodKind.GETTER),
            method("setA", MethodKind.SETTER),
            method("create", MethodKind.FACTORY),
            method("run", MethodKind.DELEGATE),
            method("compute", MethodKind.OTHER)
        )

        test("each kind is counted") {
            bean.constructorCount shouldBe 2
            bean.getterCount shouldBe 2
            bean.setterCount shouldBe 1
            bean.factoryCount shouldBe 1
            bean.delegateCount shouldBe 1
        }

        test("data class generated methods are not counted") {
            val data = classOf(
                method("getX", MethodKind.GETTER),
                method("component1", MethodKind.GETTER),
                method("copy", MethodKind.OTHER)
            )

            data.getterCount shouldBe 1
        }
    }

    context("ratios") {
        test("accessor ratio is accessors over behavioural methods") {
            val bean = classOf(
                method("<init>", MethodKind.CONSTRUCTOR),
                method("getA", MethodKind.GETTER),
                method("setA", MethodKind.SETTER),
                method("getB", MethodKind.GETTER),
                method("compute", MethodKind.OTHER)
            )

            bean.accessorRatio shouldBe 0.75
            bean.delegationRatio shouldBe 0.0
        }

        test("delegation ratio is delegates over behavioural methods") {
            val facade = classOf(
                method("a", MethodKind.DELEGATE),
                method("b", MethodKind.DELEGATE),
                method("c", MethodKind.OTHER),
                method("d", MethodKind.OTHER)
            )

            facade.delegationRatio shouldBe 0.5
        }

        test("constructors, static initializers, lambdas and data class methods are not behavioural") {
            val cls = classOf(
                method("<init>", MethodKind.CONSTRUCTOR),
                method("<clinit>", MethodKind.OTHER),
                method("lambda\$run\$0", MethodKind.OTHER),
                method("run\$lambda\$1", MethodKind.OTHER),
                method("copy", MethodKind.OTHER),
                method("component1", MethodKind.GETTER),
                method("getA", MethodKind.GETTER)
            )

            cls.accessorRatio shouldBe 1.0
        }

        test("methods without a body are not behavioural") {
            val cls = classOf(
                method("getA", MethodKind.GETTER),
                method("abstractOne", MethodKind.OTHER, instructions = 0)
            )

            cls.accessorRatio shouldBe 1.0
        }

        test("an interface with only abstract methods has no ratios") {
            val iface = classOf(
                method("a", MethodKind.OTHER, instructions = 0),
                method("b", MethodKind.OTHER, instructions = 0)
            )

            iface.accessorRatio.shouldBeNaN()
            iface.delegationRatio.shouldBeNaN()
        }

        test("a class with only constructors has no ratios") {
            val cls = classOf(method("<init>", MethodKind.CONSTRUCTOR))

            cls.accessorRatio.shouldBeNaN()
            cls.delegationRatio.shouldBeNaN()
            cls.constructorCount shouldBe 1
        }

        test("generated methods are not behavioural") {
            // A data class: equals, hashCode and toString are generated, the getters are its declared members
            val dataClass = classOf(
                method("getX", MethodKind.GETTER),
                method("getLabel", MethodKind.GETTER),
                method("equals", MethodKind.OTHER).copy(isGenerated = true),
                method("hashCode", MethodKind.OTHER).copy(isGenerated = true),
                method("toString", MethodKind.OTHER).copy(isGenerated = true)
            )

            dataClass.accessorRatio shouldBe 1.0
            dataClass.delegationRatio shouldBe 0.0
        }

        test("an enum with only values and valueOf has no ratios") {
            val enum = classOf(
                method("values", MethodKind.OTHER).copy(isGenerated = true),
                method("valueOf", MethodKind.OTHER).copy(isGenerated = true)
            )

            enum.accessorRatio.shouldBeNaN()
        }

        test("the name rule for componentN and copy still applies to every class") {
            // A class without generated methods keeps its ratio
            val cls = classOf(method("copy", MethodKind.OTHER), method("getA", MethodKind.GETTER))

            cls.accessorRatio shouldBe 1.0
        }
    }
})
