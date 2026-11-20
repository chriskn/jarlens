package com.jarlens.regression

import com.jarlens.FixtureJar
import com.jarlens.classNamed
import com.jarlens.export.CsvExporter
import com.jarlens.export.JsonExporter
import com.jarlens.export.LlmJsonExporter
import com.jarlens.export.exportWithExcel
import com.jarlens.model.AnalysisResult
import com.jarlens.testdata.atfd
import com.jarlens.testdata.atfdClassesResolved
import com.jarlens.testdata.atfdResolved
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.io.File
import java.nio.file.Files

private const val P = "fixtures.atfdresolved"

// An abstract accessor with several implementations is one datum of its declaring type, named by the fields
// behind it, so the getter and setter of one property are the same datum
private const val SHAPE_NAME = "Shape.Shapes\$Triangle.label|Square.name"
private const val SHAPE_SIDES = "Shape.Shapes\$Triangle.corners|Square.sides"

/**
 * Data reached through abstract accessors per `Class.method` (`Owner.field`, unmerged owner names), hand-checked
 * against the fixture sources. ATFD of every fixture method is 0: they read data only through abstract accessors.
 */
private val expected: Map<String, Set<String>> = mapOf(
    // Java: Shape has two implementations with plain accessors (Square, Shapes$Triangle); area() has logic
    "Report.render" to setOf(SHAPE_NAME, SHAPE_SIDES),
    "Report.reset" to setOf(SHAPE_SIDES), // the setter's datum is the getter's
    "Report.id" to setOf("Entity.id"), // one implementation: its field
    "Report.name" to emptySet(), // Person.getName has logic
    "Report.names" to setOf(SHAPE_NAME), // method reference Shape::getName
    "Report.code" to setOf("Codes\$Upper.code"), // one nested implementation
    // Kotlin: interface properties with two implementations
    "KReport.render" to setOf("KShape.KCircle.name|KSquare.name", "KShape.KCircle.sides|KSquare.sides"),
    "KReport.title" to emptySet() // custom getter
)

/** Data per `Class.method` through resolved accessors as `Owner.field`, without the package. */
private fun AnalysisResult.Success.resolvedData(): Map<String, Set<String>> =
    packages.flatMap { it.classes }
        .flatMap { cls ->
            cls.methods.map { method ->
                "${cls.name.removePrefix("$P.")}.${method.name}" to method.resolvedAccessorData.map {
                    "${it.owner.removePrefix("$P.")}.${it.name.replace("fixtures/atfdresolved/", "")}"
                }.toSet()
            }
        }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, sets) -> sets.flatten().toSet() }

class AtfdResolvedRegressionTest : FunSpec({

    listOf(false, true).forEach { mergeNested ->
        context("resolved accessors with mergeNested=$mergeNested") {
            val result = FixtureJar.analyze("fixtures/atfdresolved", mergeNested = mergeNested)
            val actual = result.resolvedData()

            // With --merge-nested the field of the nested Codes$Upper belongs to Codes
            fun owners(fields: Set<String>) =
                if (mergeNested) fields.mapTo(HashSet()) { it.replace("Codes\$Upper.", "Codes.") } else fields

            expected.forEach { (method, fields) ->
                test(method) { actual[method] shouldBe owners(fields) }
            }

            test("every other method reaches no data through resolved accessors") {
                actual.filterKeys { it !in expected }.filterValues { it.isNotEmpty() } shouldBe emptyMap()
            }

            test("Java class counts: ATFD stays 0") {
                val report = result.classNamed("$P.Report")
                report.atfd shouldBe 0
                report.atfdResolved shouldBe 4 // name and sides of Shape, Entity.id, Codes$Upper.code
                report.atfdClassesResolved shouldBe 3 // Shape, Entity and Codes$Upper (or Codes)
                report.methods.single { it.name == "render" }.atfdResolved shouldBe 2
            }

            test("Kotlin class counts") {
                val report = result.classNamed("$P.KReport")
                report.atfd shouldBe 0
                report.atfdResolved shouldBe 2
                report.atfdClassesResolved shouldBe 1 // KShape
            }
        }
    }

    context("exports") {
        val result = FixtureJar.analyze("fixtures/atfdresolved")

        test("classes.csv appends ATFD Resolved and ATFD Classes Resolved; methods.csv has ATFD Resolved after ATFD") {
            val dir = Files.createTempDirectory("atfd-resolved").toFile().apply { deleteOnExit() }
            CsvExporter().exportWithExcel(result, dir.path)

            val classes = File(dir, "classes.csv").readLines()
            classes.first().split(',').takeLast(2) shouldBe listOf("ATFD Resolved", "ATFD Classes Resolved")
            classes.single { it.startsWith("$P.Report,") }.split(',').takeLast(2) shouldBe listOf("4", "3")

            val methods = File(dir, "methods.csv").readLines()
            val header = methods.first().split(',')
            header[header.indexOf("ATFD") + 1] shouldBe "ATFD Resolved"
            val render = methods.single { it.contains(",$P.Report,render,") }.split(',')
            render[header.indexOf("ATFD Resolved")] shouldBe "2"

            val legend = File(dir, CsvExporter.LEGEND_FILE).readText()
            legend shouldContain "classes.csv,ATFD Resolved,"
            legend shouldContain "methods.csv,ATFD Resolved,"
        }

        test("app-data.json and analysis.json") {
            val appData = JsonExporter().exportToString(result)
            appData shouldContain "\"atfdResolved\": 4"
            appData shouldContain "\"atfdClassesResolved\": 3"

            val llm = LlmJsonExporter().exportToString(result, "fixture.jar")
            llm shouldContain "\"atfdResolved\": 2"
            llm shouldContain "\"atfdClassesResolved\": 3"
        }
    }
})
