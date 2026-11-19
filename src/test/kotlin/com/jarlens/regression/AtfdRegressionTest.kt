package com.jarlens.regression

import com.jarlens.FixtureJar
import com.jarlens.classNamed
import com.jarlens.export.JsonExporter
import com.jarlens.export.LlmJsonExporter
import com.jarlens.filter.ExclusionFilter
import com.jarlens.model.AnalysisResult
import com.jarlens.testdata.atfd
import com.jarlens.testdata.atfdClasses
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val P = "fixtures.atfd"

/**
 * Foreign fields (`Owner.field`, unmerged owner names) per `Class.method`, hand-checked against javap output
 * of the Java and Kotlin fixtures. Every other method of the fixtures accesses no foreign data.
 */
private val expected: Map<String, Set<String>> = mapOf(
    // Java
    "Statement.render" to setOf("Account.owner", "Account.balance"),
    "Statement.rename" to setOf("Account.owner"),
    "Statement.cents" to setOf("Money.cents"),
    "Statement.rates" to setOf("Account.openCount", "Account.rate"),
    "Statement.limit" to setOf("Account\$Limit.amount"),
    "Statement.owners" to setOf("Account.owner"),
    // Kotlin
    "KStatement.render" to setOf("KAccount.owner", "KAccount.note", "KAccount.iban"),
    "KStatement.rename" to setOf("KAccount.owner"),
    "KStatement.destructure" to setOf("KMoney.cents"),
    "KStatement.staticState" to setOf(
        "KRates.rate",
        "KAccount.created",
        "KGlobalsKt.kOpenAccounts",
        "KGlobalsKt.kLastOwner"
    ),
    "KStatement.nested" to setOf("KAccount\$Card.number")
)

/** Foreign fields per `Class.method` as `Owner.field`; nested classes are listed under their top-level class. */
private fun AnalysisResult.Success.foreignData(): Map<String, Set<String>> =
    packages.flatMap { it.classes }
        .flatMap { cls ->
            cls.methods.map { method ->
                "${cls.name.removePrefix("$P.").substringBefore('$')}.${method.name}" to
                    method.foreignDataAccesses.map { "${it.owner.removePrefix("$P.")}.${it.name}" }.toSet()
            }
        }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, sets) -> sets.flatten().toSet() }

class AtfdRegressionTest : FunSpec({

    listOf(false, true).forEach { mergeNested ->
        context("foreign data with mergeNested=$mergeNested") {
            val result = FixtureJar.analyze("fixtures/atfd", mergeNested = mergeNested)
            val actual = result.foreignData()

            // With --merge-nested a foreign nested class is part of its top-level class
            fun owners(fields: Set<String>) = if (mergeNested) {
                fields.map { field ->
                    val owner = field.substringBeforeLast('.').substringBefore('$')
                    "$owner.${field.substringAfterLast('.')}"
                }.toSet()
            } else {
                fields
            }

            expected.forEach { (method, fields) ->
                test(method) { actual[method] shouldBe owners(fields) }
            }

            test("every other method accesses no foreign data") {
                actual.filterKeys { it !in expected }.filterValues { it.isNotEmpty() } shouldBe emptyMap()
            }

            test("Java class counts: each field once, owners follow the merge") {
                val statement = result.classNamed("$P.Statement")
                statement.atfd shouldBe 6
                statement.atfdClasses shouldBe if (mergeNested) 2 else 3
            }

            test("Kotlin class counts: each field once, owners follow the merge") {
                val statement = result.classNamed("$P.KStatement")
                statement.atfd shouldBe 9
                statement.atfdClasses shouldBe if (mergeNested) 4 else 5
            }
        }
    }

    context("ATFD in JSON") {
        val result = FixtureJar.analyze("fixtures/atfd")

        test("app-data.json carries ATFD per class and per method") {
            val statement = Json.parseToJsonElement(JsonExporter().exportToString(result)).jsonObject
                .getValue("packages").jsonArray
                .flatMap { it.jsonObject.getValue("classes").jsonArray }
                .map { it.jsonObject }
                .single { it.getValue("name").jsonPrimitive.content == "$P.Statement" }
            val render = statement.getValue("methods").jsonArray.map { it.jsonObject }
                .single { it.getValue("name").jsonPrimitive.content == "render" }

            statement.getValue("atfd").jsonPrimitive.int shouldBe 6
            statement.getValue("atfdClasses").jsonPrimitive.int shouldBe 3
            render.getValue("atfd").jsonPrimitive.int shouldBe 2
        }

        test("analysis.json carries ATFD") {
            val llm = LlmJsonExporter().exportToString(result, "fixture.jar")
            llm shouldContain "\"atfd\""
            llm shouldContain "\"atfdClasses\""
        }
    }

    context("with --exclude") {
        val result = FixtureJar.analyze(
            "fixtures/atfd",
            exclusionFilter = ExclusionFilter(classPatterns = listOf("$P.Money"))
        )

        test("fields of an excluded class are not foreign data") {
            result.foreignData()["Statement.cents"] shouldBe emptySet()
            result.classNamed("$P.Statement").atfd shouldBe 5
        }
    }
})
