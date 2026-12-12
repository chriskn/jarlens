package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.atfd
import com.github.chriskn.jarlens.testdata.atfdClasses
import com.github.chriskn.jarlens.testdata.atfdClassesResolved
import com.github.chriskn.jarlens.testdata.atfdResolved
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private fun method(name: String, vararg fields: FieldRef) =
    Method(name = name, descriptor = "()V", foreignDataAccesses = fields.toSet())

private fun classOf(vararg methods: Method) = aClass(
    name = "com.example.Foo",
    methods = methods.toList(),
    incomingDependencies = emptySet(),
    outgoingDependencies = emptySet()
)

class AtfdMetricsTest : FunSpec({

    val beanName = FieldRef("com.example.Bean", "name")
    val beanAge = FieldRef("com.example.Bean", "age")
    val otherCount = FieldRef("com.example.Other", "count")

    context("Method.atfd") {
        test("is the number of foreign fields") {
            method("a", beanName, beanAge).atfd shouldBe 2
        }

        test("is 0 without foreign data") {
            method("a").atfd shouldBe 0
        }
    }

    context("Class.atfd") {
        test("is the number of distinct foreign fields over all methods") {
            classOf(method("a", beanName), method("b", beanAge, otherCount)).atfd shouldBe 3
        }

        test("a field accessed by two methods counts once") {
            classOf(method("a", beanName), method("b", beanName)).atfd shouldBe 1
        }

        test("is 0 without foreign data") {
            classOf(method("a"), method("b")).atfd shouldBe 0
        }
    }

    context("Class.atfdClasses") {
        test("is the number of distinct classes declaring the foreign fields") {
            classOf(method("a", beanName, beanAge), method("b", otherCount)).atfdClasses shouldBe 2
        }

        test("is 0 without foreign data") {
            classOf(method("a")).atfdClasses shouldBe 0
        }
    }

    context("ATFD Resolved") {
        val implType = FieldRef("com.example.Impl", "type")

        test("per method: ATFD plus the fields behind resolved accessors") {
            val m = method("a", beanName).copy(resolvedAccessorData = setOf(implType))
            m.atfd shouldBe 1
            m.atfdResolved shouldBe 2
        }

        test("per class: the union over all methods, each field once") {
            val cls = classOf(
                method("a", beanName).copy(resolvedAccessorData = setOf(implType)),
                method("b").copy(resolvedAccessorData = setOf(implType, beanName))
            )

            cls.atfd shouldBe 1
            cls.atfdResolved shouldBe 2
            cls.atfdClassesResolved shouldBe 2
        }

        test("equals ATFD without resolved accessors") {
            val cls = classOf(method("a", beanName, otherCount))

            cls.atfdResolved shouldBe cls.atfd
            cls.atfdClassesResolved shouldBe cls.atfdClasses
        }
    }
})
