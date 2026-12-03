package com.github.chriskn.jarlens.model.code

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class TypeHierarchyTest : FunSpec({

    // Sub extends Base implements Named; Base extends Root implements Marker
    val hierarchy = TypeHierarchy(
        superclassOf = mapOf("Sub" to "Base", "Base" to "Root"),
        interfacesOf = mapOf("Sub" to listOf("Named"), "Base" to listOf("Marker"))
    )

    context("firstDeclaring") {
        test("is the type itself if it declares the member") {
            hierarchy.firstDeclaring("Sub") { it in setOf("Sub", "Base") } shouldBe "Sub"
        }

        test("is the nearest superclass that declares the member") {
            hierarchy.firstDeclaring("Sub") { it in setOf("Base", "Root") } shouldBe "Base"
        }

        test("searches superclasses before interfaces, as JVM method resolution does") {
            hierarchy.firstDeclaring("Sub") { it in setOf("Named", "Root") } shouldBe "Root"
        }

        test("finds a member declared only in an interface") {
            hierarchy.firstDeclaring("Sub") { it == "Marker" } shouldBe "Marker"
        }

        test("is null if no type declares the member") {
            hierarchy.firstDeclaring("Sub") { false } shouldBe null
        }

        test("is null for a type outside the hierarchy that does not declare the member") {
            hierarchy.firstDeclaring("java/lang/String") { it == "Base" } shouldBe null
        }
    }
})
