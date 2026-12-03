package com.github.chriskn.jarlens.model.code

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class FieldTest : FunSpec({

    test("Field can be created with all required fields") {
        val field = Field(
            name = "userId",
            descriptor = "Ljava/lang/String;",
            visibility = Visibility.PRIVATE
        )

        field.name shouldBe "userId"
        field.descriptor shouldBe "Ljava/lang/String;"
        field.visibility shouldBe Visibility.PRIVATE
    }

    test("default values for isStatic and isFinal should be false") {
        val field = Field(
            name = "count",
            descriptor = "I",
            visibility = Visibility.PUBLIC
        )

        field.isStatic shouldBe false
        field.isFinal shouldBe false
    }

    test("data class equals and hashCode work correctly") {
        val field1 = Field(
            name = "value",
            descriptor = "I",
            visibility = Visibility.PROTECTED,
            isStatic = true,
            isFinal = false
        )

        val field2 = Field(
            name = "value",
            descriptor = "I",
            visibility = Visibility.PROTECTED,
            isStatic = true,
            isFinal = false
        )

        field1 shouldBe field2
        field1.hashCode() shouldBe field2.hashCode()
    }

    test("visibility field accepts all four Visibility values") {
        val publicField = Field("field1", "I", Visibility.PUBLIC)
        publicField.visibility shouldBe Visibility.PUBLIC

        val protectedField = Field("field2", "I", Visibility.PROTECTED)
        protectedField.visibility shouldBe Visibility.PROTECTED

        val packagePrivateField = Field("field3", "I", Visibility.PACKAGE_PRIVATE)
        packagePrivateField.visibility shouldBe Visibility.PACKAGE_PRIVATE

        val privateField = Field("field4", "I", Visibility.PRIVATE)
        privateField.visibility shouldBe Visibility.PRIVATE
    }
})
