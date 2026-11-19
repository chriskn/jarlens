package com.jarlens.model

import com.jarlens.testdata.couplingFactor
import com.jarlens.testdata.distinctCalledClasses
import com.jarlens.testdata.fanIn
import com.jarlens.testdata.fanOut
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class MethodTest : FunSpec({

    // Helper to create MethodCall for testing
    fun methodCall(
        fromClass: String = "com.example.Caller",
        fromMethod: String = "caller()V",
        toClass: String = "com.example.Callee",
        toMethod: String = "callee()V"
    ) = MethodCall(fromClass, fromMethod, toClass, toMethod, DependencyType.DEPENDENCY)

    context("signature") {
        test("combines name and descriptor") {
            val method = Method("calculate", "(II)I")
            method.signature shouldBe "calculate(II)I"
        }
    }

    context("distinctCalledClasses") {
        test("is 0 without outgoing calls") {
            Method("m", "()V").distinctCalledClasses shouldBe 0
        }

        test("counts each called class once however many of its methods are called") {
            val method = Method(
                "m",
                "()V",
                outgoingCalls = setOf(
                    methodCall(toClass = "com.example.A", toMethod = "x()V"),
                    methodCall(toClass = "com.example.A", toMethod = "y()V"),
                    methodCall(toClass = "com.example.B", toMethod = "z()V")
                )
            )
            method.distinctCalledClasses shouldBe 2
        }

        test("does not count calls into the own class") {
            val method = Method(
                "m",
                "()V",
                outgoingCalls = setOf(
                    methodCall(fromClass = "com.example.Self", toClass = "com.example.Self", toMethod = "x()V"),
                    methodCall(fromClass = "com.example.Self", toClass = "com.example.Other", toMethod = "y()V")
                )
            )
            method.distinctCalledClasses shouldBe 1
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

    context("fanIn") {
        test("method with no incoming calls has fanIn 0") {
            val method = Method("isolated", "()V", emptySet(), emptySet())
            method.fanIn shouldBe 0
        }

        test("method with one caller has fanIn 1") {
            val method = Method(
                "target",
                "()V",
                incomingCalls = setOf(methodCall(toMethod = "target()V")),
                outgoingCalls = emptySet()
            )
            method.fanIn shouldBe 1
        }

        test("method with multiple callers counts each") {
            val method = Method(
                "popular",
                "()V",
                incomingCalls = setOf(
                    methodCall(fromMethod = "caller1()V", toMethod = "popular()V"),
                    methodCall(fromMethod = "caller2()V", toMethod = "popular()V"),
                    methodCall(fromMethod = "caller3()V", toMethod = "popular()V")
                ),
                outgoingCalls = emptySet()
            )
            method.fanIn shouldBe 3
        }
    }

    context("fanOut") {
        test("method with no outgoing calls has fanOut 0") {
            val method = Method("leaf", "()V", emptySet(), emptySet())
            method.fanOut shouldBe 0
        }

        test("method with one callee has fanOut 1") {
            val method = Method(
                "caller",
                "()V",
                incomingCalls = emptySet(),
                outgoingCalls = setOf(methodCall(fromMethod = "caller()V"))
            )
            method.fanOut shouldBe 1
        }

        test("method with multiple callees counts each") {
            val method = Method(
                "orchestrator",
                "()V",
                incomingCalls = emptySet(),
                outgoingCalls = setOf(
                    methodCall(fromMethod = "orchestrator()V", toMethod = "step1()V"),
                    methodCall(fromMethod = "orchestrator()V", toMethod = "step2()V"),
                    methodCall(fromMethod = "orchestrator()V", toMethod = "step3()V")
                )
            )
            method.fanOut shouldBe 3
        }
    }

    context("couplingFactor") {
        test("method with no calls has NaN couplingFactor") {
            val method = Method("isolated", "()V", emptySet(), emptySet())
            method.couplingFactor.isNaN() shouldBe true
        }

        test("method with only incoming calls has couplingFactor 0.0") {
            val method = Method(
                "sink",
                "()V",
                incomingCalls = setOf(methodCall(toMethod = "sink()V")),
                outgoingCalls = emptySet()
            )
            method.couplingFactor shouldBe 0.0
        }

        test("method with only outgoing calls has couplingFactor 1.0") {
            val method = Method(
                "source",
                "()V",
                incomingCalls = emptySet(),
                outgoingCalls = setOf(methodCall(fromMethod = "source()V"))
            )
            method.couplingFactor shouldBe 1.0
        }

        test("method with equal fanIn and fanOut has couplingFactor 0.5") {
            val method = Method(
                "balanced",
                "()V",
                incomingCalls = setOf(
                    methodCall(fromMethod = "caller1()V", toMethod = "balanced()V"),
                    methodCall(fromMethod = "caller2()V", toMethod = "balanced()V")
                ),
                outgoingCalls = setOf(
                    methodCall(fromMethod = "balanced()V", toMethod = "callee1()V"),
                    methodCall(fromMethod = "balanced()V", toMethod = "callee2()V")
                )
            )
            method.couplingFactor shouldBe 0.5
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

    context("isPublic") {
        test("returns true for PUBLIC visibility") {
            val method = Method("publicMethod", "()V", visibility = Visibility.PUBLIC)
            method.isPublic shouldBe true
        }

        test("returns false for non-PUBLIC visibility") {
            val privateMethod = Method("privateMethod", "()V", visibility = Visibility.PRIVATE)
            privateMethod.isPublic shouldBe false

            val protectedMethod = Method("protectedMethod", "()V", visibility = Visibility.PROTECTED)
            protectedMethod.isPublic shouldBe false

            val packageMethod = Method("packageMethod", "()V", visibility = Visibility.PACKAGE_PRIVATE)
            packageMethod.isPublic shouldBe false
        }
    }

    context("isPrivate") {
        test("returns true for PRIVATE visibility") {
            val method = Method("privateMethod", "()V", visibility = Visibility.PRIVATE)
            method.isPrivate shouldBe true
        }

        test("returns false for non-PRIVATE visibility") {
            val publicMethod = Method("publicMethod", "()V", visibility = Visibility.PUBLIC)
            publicMethod.isPrivate shouldBe false

            val protectedMethod = Method("protectedMethod", "()V", visibility = Visibility.PROTECTED)
            protectedMethod.isPrivate shouldBe false

            val packageMethod = Method("packageMethod", "()V", visibility = Visibility.PACKAGE_PRIVATE)
            packageMethod.isPrivate shouldBe false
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
