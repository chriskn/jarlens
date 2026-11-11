package com.jarlens.model

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class ConstructorTest : FunSpec({

    test("Constructor can be created with descriptor and visibility") {
        val constructor = Constructor(
            descriptor = "(Ljava/lang/String;I)V",
            visibility = Visibility.PUBLIC
        )

        constructor.descriptor shouldBe "(Ljava/lang/String;I)V"
        constructor.visibility shouldBe Visibility.PUBLIC
    }

    test("Constructor supports all four visibility values") {
        val publicConstructor = Constructor("()V", Visibility.PUBLIC)
        val protectedConstructor = Constructor("()V", Visibility.PROTECTED)
        val packagePrivateConstructor = Constructor("()V", Visibility.PACKAGE_PRIVATE)
        val privateConstructor = Constructor("()V", Visibility.PRIVATE)

        publicConstructor.visibility shouldBe Visibility.PUBLIC
        protectedConstructor.visibility shouldBe Visibility.PROTECTED
        packagePrivateConstructor.visibility shouldBe Visibility.PACKAGE_PRIVATE
        privateConstructor.visibility shouldBe Visibility.PRIVATE
    }

    test("Constructor data class equals and hashCode work correctly") {
        val c1 = Constructor("(I)V", Visibility.PUBLIC)
        val c2 = Constructor("(I)V", Visibility.PUBLIC)
        val c3 = Constructor("(I)V", Visibility.PRIVATE)

        c1 shouldBe c2
        c1.hashCode() shouldBe c2.hashCode()
        c1 shouldNotBe c3
    }

    test("Constructors with different descriptors are not equal") {
        val c1 = Constructor("()V", Visibility.PUBLIC)
        val c2 = Constructor("(I)V", Visibility.PUBLIC)

        c1 shouldNotBe c2
    }
})
