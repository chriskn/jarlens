package com.github.chriskn.jarlens.model.code

import com.github.chriskn.jarlens.testdata.fanIn
import com.github.chriskn.jarlens.testdata.fanOut
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class MethodTest : FunSpec({

    context("signature") {
        test("combines name and descriptor") {
            val method = Method("calculate", "(II)I")
            method.signature shouldBe "calculate(II)I"
        }
    }

    context("isLambda") {
        test("is true for javac and Kotlin lambda bodies") {
            Method("lambda\$run\$0", "()V").isLambda shouldBe true
            Method("run\$lambda\$1", "()V").isLambda shouldBe true
            Method("run\$lambda-2", "()V").isLambda shouldBe true
        }

        test("is false for ordinary methods") {
            Method("run", "()V").isLambda shouldBe false
            Method("lambdaFactory", "()V").isLambda shouldBe false
        }
    }

    context("default values") {
        test("method created with just name and descriptor has empty call sets") {
            val method = Method("simple", "()V")
            method.incomingCalls shouldBe emptySet()
            method.outgoingCalls shouldBe emptySet()
            method.fanIn shouldBe 0
            method.fanOut shouldBe 0
        }
    }

    context("visibility") {
        test("method defaults to PUBLIC visibility when not specified") {
            val method = Method("defaultMethod", "()V")
            method.visibility shouldBe Visibility.PUBLIC
        }

        test("method can be created with specific visibility") {
            val privateMethod = Method(
                "privateHelper",
                "()V",
                visibility = Visibility.PRIVATE
            )
            privateMethod.visibility shouldBe Visibility.PRIVATE

            val protectedMethod = Method(
                "protectedHelper",
                "()V",
                visibility = Visibility.PROTECTED
            )
            protectedMethod.visibility shouldBe Visibility.PROTECTED

            val packageMethod = Method(
                "packageHelper",
                "()V",
                visibility = Visibility.PACKAGE_PRIVATE
            )
            packageMethod.visibility shouldBe Visibility.PACKAGE_PRIVATE
        }
    }

    context("maxStack") {
        test("defaults to 0") {
            val method = Method("foo", "()V")
            method.maxStack shouldBe 0
        }

        test("stores provided value") {
            val method = Method("foo", "()V", maxStack = 5)
            method.maxStack shouldBe 5
        }
    }

    context("maxLocals") {
        test("defaults to 0") {
            val method = Method("foo", "()V")
            method.maxLocals shouldBe 0
        }

        test("stores provided value") {
            val method = Method("foo", "()V", maxLocals = 3)
            method.maxLocals shouldBe 3
        }
    }

    context("parameterCount") {
        mapOf(
            "()V" to 0,
            "(I)V" to 1,
            "(IJD)Z" to 3,
            "(Ljava/lang/String;)V" to 1,
            "(Ljava/lang/String;ILjava/util/List;)Ljava/lang/Object;" to 3,
            "([I)V" to 1,
            "([[Ljava/lang/String;J)V" to 2,
            "(B[Ljava/lang/Object;C)[I" to 3
        ).forEach { (descriptor, count) ->
            test("$descriptor has $count") {
                Method("m", descriptor).parameterCount shouldBe count
            }
        }
    }
})
