package com.jarlens.regression

import com.jarlens.FixtureJar
import com.jarlens.classNamed
import com.jarlens.export.JsonExporter
import com.jarlens.export.LlmJsonExporter
import com.jarlens.model.Class
import com.jarlens.model.Method
import com.jarlens.testdata.fanIn
import com.jarlens.testdata.fanOut
import com.jarlens.testdata.publicMethodCount
import com.jarlens.testdata.responseForClass
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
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

    context("B11: cyclomatic complexity counts decisions only") {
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

        test("methods without a switch have no cases") {
            flow.method("tryCatchFinally").switchCaseCount shouldBe 0
        }
    }

    context("method export fields in JSON") {
        test("app-data.json carries switch cases, called classes, lambda flag and declaring class") {
            val appData = Json.parseToJsonElement(JsonExporter().exportToString(result))
            val json = appData.methodJson("fixtures.metrics.Flow", "sparseSwitch")

            json.getValue("switchCaseCount").jsonPrimitive.int shouldBe 4
            json.getValue("distinctCalledClasses").jsonPrimitive.int shouldBe 0
            json.getValue("isLambda").jsonPrimitive.content shouldBe "false"
            json.getValue("declaringClass").jsonPrimitive.content shouldBe "fixtures.metrics.Flow"
        }

        test("analysis.json carries the same fields") {
            val llm = LlmJsonExporter().exportToString(result, "fixture.jar")
            llm shouldContain "\"switchCaseCount\""
            llm shouldContain "\"distinctCalledClasses\""
            llm shouldContain "\"isLambda\""
        }
    }

    context("B12: loop metrics replace the meaningless nesting depth") {
        val appData = Json.parseToJsonElement(JsonExporter().exportToString(result))

        fun loopsOf(method: String): Pair<Int, Int> {
            val json = appData.methodJson("fixtures.metrics.Loops", method)
            val loopCount = json.getValue("loopCount").jsonPrimitive.int
            return loopCount to json.getValue("maxLoopNestingDepth").jsonPrimitive.int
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

        test("the old nesting depth is gone from app-data.json and analysis.json") {
            JsonExporter().exportToString(result) shouldNotContain "maxNestingDepth"
            val llm = LlmJsonExporter().exportToString(result, "fixture.jar")
            llm shouldNotContain "nestingDepth\""
            llm shouldContain "maxLoopNestingDepth"
        }
    }
})

/** Finds a method object in app-data.json (packages -> classes -> methods). */
private fun kotlinx.serialization.json.JsonElement.methodJson(className: String, methodName: String): JsonObject =
    jsonObject.getValue("packages").jsonArray
        .flatMap { it.jsonObject.getValue("classes").jsonArray }
        .map { it.jsonObject }
        .single { it.getValue("name").jsonPrimitive.content == className }
        .getValue("methods").jsonArray
        .map { it.jsonObject }
        .single { it.getValue("name").jsonPrimitive.content == methodName }

private fun Class.method(name: String): Method =
    checkNotNull(methods.find { it.name == name }) { "Method $name not found in ${this.name}" }
