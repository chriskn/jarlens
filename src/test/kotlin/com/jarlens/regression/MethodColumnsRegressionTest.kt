package com.jarlens.regression

import com.jarlens.FixtureJar
import com.jarlens.classNamed
import com.jarlens.export.JsonExporter
import com.jarlens.export.LlmJsonExporter
import com.jarlens.model.Method
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

private const val P = "fixtures.methodcols"
private const val SUSPENDING = "suspending(I)Lkotlin/jvm/functions/Function1;"

/** Line of the first source line containing [text], 1-based. */
private fun lineOf(file: String, text: String): Int =
    File("src/test/$file").readLines().indexOfFirst { it.contains(text) } + 1

class MethodColumnsRegressionTest : FunSpec({

    val result = FixtureJar.analyze("fixtures/methodcols")
    fun methods(cls: String): Map<String, Method> =
        result.classNamed("$P.$cls").methods.associateBy { it.name + it.descriptor }

    context("Java") {
        val lambdas = methods("Lambdas")

        test("static, body and enclosing method per method, hand-checked against javap") {
            val actual = lambdas.mapValues { (_, m) -> Triple(m.isStatic, m.hasBody, m.enclosingMethod) }

            actual shouldBe mapOf(
                "<init>()V" to Triple(false, true, null),
                "size()I" to Triple(false, false, null),
                "nativeTime()J" to Triple(false, false, null),
                "twice(I)I" to Triple(true, true, null),
                "outer()Ljava/lang/Runnable;" to Triple(false, true, null),
                "sum(Ljava/util/List;)I" to Triple(false, true, null),
                "lambda\$sum\$2(Ljava/lang/Integer;)I" to Triple(true, true, "sum(Ljava/util/List;)I"),
                "lambda\$outer\$1()V" to Triple(true, true, "outer()Ljava/lang/Runnable;"),
                "lambda\$outer\$0()Ljava/lang/String;" to Triple(true, true, "lambda\$outer\$1()V")
            )
        }

        test("the first line comes from the debug info; methods without a body have none") {
            val source = "java/fixtures/methodcols/Lambdas.java"
            lambdas.getValue("twice(I)I").firstLine shouldBe lineOf(source, "return x * 2")
            lambdas.getValue("sum(Ljava/util/List;)I").firstLine shouldBe lineOf(source, "xs.stream()")
            lambdas.getValue("size()I").firstLine shouldBe null
        }

        test("the CC of a method and its lambdas can be summed through Enclosing Method") {
            fun total(signature: String): Int = lambdas.getValue(signature).cyclomaticComplexity +
                lambdas.values.filter { it.enclosingMethod == signature }.sumOf { total(it.signature) }

            total("outer()Ljava/lang/Runnable;") shouldBe 3 // outer and its two nested lambdas, CC 1 each
        }
    }

    context("Kotlin") {
        val kotlin = methods("KLambdas")

        test("an invokedynamic lambda is enclosed by its method") {
            kotlin.getValue("runner\$lambda\$0(I)I").enclosingMethod shouldBe
                "runner(I)Lkotlin/jvm/functions/Function0;"
        }

        test("the methods of a merged suspend lambda class are enclosed by the method that creates it") {
            val fromLambdaClass = kotlin.values.filter { it.enclosingMethod == SUSPENDING }.map { it.name }.toSet()

            fromLambdaClass shouldBe setOf("<init>", "invokeSuspend", "create", "invoke")
            kotlin.values.filter { it.enclosingMethod == SUSPENDING }.any { it.isLambda } shouldBe false
        }

        test("the first line of a Kotlin function") {
            kotlin.getValue("runner(I)Lkotlin/jvm/functions/Function0;").firstLine shouldBe
                lineOf("kotlin/fixtures/methodcols/KLambdas.kt", "fun runner")
        }
    }

    context("JSON") {
        test("app-data.json has the new fields per method") {
            val twice = Json.parseToJsonElement(JsonExporter().exportToString(result)).jsonObject
                .getValue("packages").jsonArray
                .flatMap { it.jsonObject.getValue("classes").jsonArray }
                .flatMap { it.jsonObject.getValue("methods").jsonArray }
                .map { it.jsonObject }
                .single { it.getValue("name").jsonPrimitive.content == "twice" }

            twice.getValue("isStatic").jsonPrimitive.boolean shouldBe true
            twice.getValue("hasBody").jsonPrimitive.boolean shouldBe true
            twice.getValue("isGenerated").jsonPrimitive.boolean shouldBe false
            twice.getValue("firstLine").jsonPrimitive.int shouldBe
                lineOf("java/fixtures/methodcols/Lambdas.java", "return x * 2")
            twice.getValue("enclosingMethod").jsonPrimitive.content shouldBe "null"
        }

        test("analysis.json has the new fields per method") {
            val llm = LlmJsonExporter().exportToString(result, "fixture.jar")

            llm shouldContain "\"enclosingMethod\": \"lambda\$outer\$1()V\""
            llm shouldContain "\"hasBody\": false"
            llm shouldContain "\"firstLine\""
            llm shouldContain "\"isStatic\": true"
            llm shouldContain "\"isGenerated\": false"
        }
    }
})
