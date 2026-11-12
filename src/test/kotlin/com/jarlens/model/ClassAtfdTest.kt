package com.jarlens.model

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private fun method(name: String, vararg fields: FieldRef) =
    Method(name = name, descriptor = "()V", foreignDataAccesses = fields.toSet())

private fun classOf(vararg methods: Method) = Class(
    name = "com.example.Foo",
    methods = methods.toList(),
    incomingDependencies = emptySet(),
    outgoingDependencies = emptySet()
)

class ClassAtfdTest : FunSpec({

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
})
