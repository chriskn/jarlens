package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.classNamed
import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.testdata.fanIn
import com.github.chriskn.jarlens.testdata.fanOut
import com.github.chriskn.jarlens.testdata.publicMethodCount
import com.github.chriskn.jarlens.testdata.responseForClass
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

/**
 * Regression tests for method-level metrics, based on Java fixtures in src/test/java/fixtures/metrics.
 * Expected values are hand-counted from javac bytecode (javap -c).
 */
class MethodMetricsRegressionTest : FunSpec({

    val result = FixtureJar.analyze("fixtures/metrics")

    context("B6: instruction count includes every instruction kind") {
        val probe = result.classNamed("fixtures.metrics.InstructionProbe")

        test("method invocations") {
            probe.method("threeCalls").instructionCount shouldBe 7
        }

        test("object creation (new + invokespecial)") {
            probe.method("create").instructionCount shouldBe 4
        }

        test("field access") {
            probe.method("read").instructionCount shouldBe 3
        }

        test("type instructions (instanceof)") {
            probe.method("check").instructionCount shouldBe 3
        }

        test("invokedynamic") {
            probe.method("lambda").instructionCount shouldBe 2
        }
    }

    context("B7: compiler-generated methods are not counted") {
        test("bridge methods are excluded") {
            val strCmp = result.classNamed("fixtures.metrics.StrCmp")
            strCmp.methods.map { it.name + it.descriptor } shouldContainExactlyInAnyOrder listOf(
                "<init>()V",
                "compare(Ljava/lang/String;Ljava/lang/String;)I"
            )
            strCmp.publicMethodCount shouldBe 2
        }

        test("synthetic enum helper \$values() is excluded") {
            result.classNamed("fixtures.metrics.Color").methods.map { it.name }.contains("\$values") shouldBe false
        }

        test("lambda bodies are real code and are kept") {
            val probe = result.classNamed("fixtures.metrics.InstructionProbe")
            probe.methods.any { it.name.startsWith("lambda\$") } shouldBe true
        }

        context("Kotlin default-argument stubs") {
            val kotlinResult = FixtureJar.analyze("fixtures/kotlindefaults")
            val greeter = kotlinResult.classNamed("fixtures.kotlindefaults.Greeter")

            test("greet\$default is excluded") {
                greeter.methods.map { it.name } shouldContainExactlyInAnyOrder listOf("<init>", "greet")
            }

            test("a call through the stub is attributed to the real method") {
                val client = kotlinResult.classNamed("fixtures.kotlindefaults.GreeterClient")
                client.method("call").fanOut shouldBe 1
                greeter.method("greet").fanIn shouldBe 1
            }
        }
    }

    context("B8: calls to inherited methods are attributed to the declaring type") {
        val inherit = FixtureJar.analyze("fixtures/inherit")

        test("method inherited from a superclass") {
            val call = inherit.classNamed("fixtures.inherit.Caller").method("call")
            call.fanOut shouldBe 1
            call.outgoingCalls.single().toClass shouldBe "fixtures.inherit.Base"
            inherit.classNamed("fixtures.inherit.Base").method("foo").fanIn shouldBe 1
            inherit.classNamed("fixtures.inherit.Caller").responseForClass shouldBe 3
        }

        test("default method inherited from an interface") {
            val call = inherit.classNamed("fixtures.inherit.DefaultCaller").method("call")
            call.fanOut shouldBe 1
            call.outgoingCalls.single().toClass shouldBe "fixtures.inherit.Greeting"
        }
    }

    context("cyclomatic complexity counts decisions only") {
        val flow = result.classNamed("fixtures.metrics.Flow")

        test("finally handlers are not decisions") {
            flow.method("tryCatchFinally").cyclomaticComplexity shouldBe 2
        }

        test("a multi-catch clause is one decision") {
            flow.method("multiCatch").cyclomaticComplexity shouldBe 2
        }

        test("synchronized blocks are not decisions") {
            flow.method("syncBlock").cyclomaticComplexity shouldBe 1
        }

        test("tableswitch gaps that jump to default are not cases") {
            flow.method("sparseSwitch").cyclomaticComplexity shouldBe 5
        }

        test("dense tableswitch and lookupswitch are unchanged") {
            flow.method("denseSwitch").cyclomaticComplexity shouldBe 4
            flow.method("lookupSwitch").cyclomaticComplexity shouldBe 4
        }

        test("a case that shares the default branch is no decision, in a tableswitch and in a lookupswitch") {
            flow.method("denseSharedDefault").cyclomaticComplexity shouldBe 3
            flow.method("lookupSharedDefault").cyclomaticComplexity shouldBe 3
        }
    }

    context("switch case count") {
        val flow = result.classNamed("fixtures.metrics.Flow")

        test("tableswitch gaps are not counted as cases") {
            flow.method("sparseSwitch").switchCaseCount shouldBe 4
        }

        test("dense tableswitch and lookupswitch count their cases") {
            flow.method("denseSwitch").switchCaseCount shouldBe 3
            flow.method("lookupSwitch").switchCaseCount shouldBe 3
        }

        test("a case that shares the default branch is not counted, in a tableswitch and in a lookupswitch") {
            flow.method("denseSharedDefault").switchCaseCount shouldBe 2
            flow.method("lookupSharedDefault").switchCaseCount shouldBe 2
        }

        test("methods without a switch have no cases") {
            flow.method("tryCatchFinally").switchCaseCount shouldBe 0
        }
    }

    context("method export fields in JSON") {
        test("methods.json carries switch cases, called classes, lambda flag and declaring class") {
            val json = methodJson(result, "fixtures.metrics.Flow", "sparseSwitch")

            json.getValue("switchCases").jsonPrimitive.int shouldBe 4
            json.getValue("distinctCalledClasses").jsonPrimitive.int shouldBe 0
            json.getValue("isLambda").jsonPrimitive.content shouldBe "false"
            json.getValue("declaringClass").jsonPrimitive.content shouldBe "fixtures.metrics.Flow"
        }
    }

    context("loop metrics, no nesting depth") {
        fun loopsOf(method: String): Pair<Int, Int> {
            val json = methodJson(result, "fixtures.metrics.Loops", method)
            val loopCount = json.getValue("loops").jsonPrimitive.int
            return loopCount to json.getValue("maxLoopNesting").jsonPrimitive.int
        }

        test("sequential ifs are not loops") {
            loopsOf("fiveIfs") shouldBe (0 to 0)
        }

        test("nested loops") {
            loopsOf("nestedFor") shouldBe (2 to 2)
        }

        test("sequential loops") {
            loopsOf("twoWhile") shouldBe (2 to 1)
        }

        test("continue does not create a second loop") {
            loopsOf("forWithContinue") shouldBe (1 to 1)
        }

        test("methods.json has loop nesting and no nesting depth") {
            val methods = ReportJson.text(result, "methods")
            methods shouldNotContain "maxNestingDepth"
            methods shouldContain "maxLoopNesting"
        }
    }
})

/** Finds a method object in methods.json. */
private fun methodJson(result: AnalysisResult.Success, className: String, methodName: String): JsonObject =
    ReportJson.table(result, "methods").single {
        it.getValue("class").jsonPrimitive.content == className &&
            it.getValue("method").jsonPrimitive.content == methodName
    }

private fun Class.method(name: String): Method =
    checkNotNull(methods.find { it.name == name }) { "Method $name not found in ${this.name}" }
