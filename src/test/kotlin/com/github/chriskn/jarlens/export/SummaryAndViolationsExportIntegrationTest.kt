package com.github.chriskn.jarlens.export

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.RunInfo
import com.github.chriskn.jarlens.analysis.run.JarAnalyzer
import com.github.chriskn.jarlens.export.json.JsonReportWriter
import com.github.chriskn.jarlens.export.table.SummaryReport
import com.github.chriskn.jarlens.export.table.csv.CsvExporter
import com.github.chriskn.jarlens.export.table.excel.XlsxReportWriter
import com.github.chriskn.jarlens.export.table.row.ClassDependencyRows
import com.github.chriskn.jarlens.export.table.row.ClassRows
import com.github.chriskn.jarlens.export.table.row.MethodRows
import com.github.chriskn.jarlens.export.table.row.PackageDependencyRows
import com.github.chriskn.jarlens.export.table.row.PackageRows
import com.github.chriskn.jarlens.export.table.row.TangleBackEdgeRows
import com.github.chriskn.jarlens.export.table.row.TangleMemberRows
import com.github.chriskn.jarlens.export.table.row.TangleRows
import com.github.chriskn.jarlens.export.table.row.ViolationRows
import com.github.chriskn.jarlens.model.findings.ViolationType
import com.github.doyaaaaaken.kotlincsv.dsl.csvReader
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotBeBlank
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.nio.file.Files

/** The summary and the violations in CSV, Excel and JSON: the same parts and the same numbers. */
class SummaryAndViolationsExportIntegrationTest : FunSpec({

    val packages = listOf(
        "fixtures/cycles/zeta",
        "fixtures/cycles/alpha",
        "fixtures/cycles/p1",
        "fixtures/cycles/p2",
        "fixtures/cycles/p3",
        "fixtures/coupling/pkga",
        "fixtures/coupling/pkgb",
        "fixtures/cohesion",
        "fixtures/metrics"
    )
    val jar = FixtureJar.build(packages)
    val result: AnalysisResult.Success = JarAnalyzer(info = RunInfo("1.2.3", top = 3))
        .analyze(jar.path) as AnalysisResult.Success

    fun outputDir(): File = Files.createTempDirectory("summary-export").toFile().apply { deleteOnExit() }

    fun csv(dir: File, name: String): List<List<String>> = csvReader().readAll(File(dir, name))

    val dir = outputDir().also {
        CsvExporter().write(result, it)
        XlsxReportWriter().write(result, it)
        JsonReportWriter().write(result, it)
    }
    val summaryJson = Json.parseToJsonElement(File(dir, "summary.json").readText()).jsonObject
    val violationsJson = Json.parseToJsonElement(File(dir, "violations.json").readText()).jsonObject

    test("the fixture has violations, or the checks below would prove nothing") {
        (result.violations.summary.total > 0) shouldBe true
    }

    test("violations.csv has one row per violation under the documented columns") {
        val rows = csv(dir, "violations.csv")

        rows.first() shouldBe ViolationRows.HEADERS
        rows.drop(1) shouldHaveSize result.violations.summary.total
        rows.drop(1).forEach { row ->
            row shouldHaveSize ViolationRows.HEADERS.size
            row[0].shouldNotBeBlank()
        }
    }

    test("summary.csv is the long table of the summary: sections in order, ranked entries with rank and subject") {
        val rows = csv(dir, "summary.csv")

        rows.first() shouldBe SummaryReport.HEADERS
        rows.drop(1).map { it[0] }.distinct() shouldBe SummaryReport.sections(result).map { it.title }
            .filter { title -> rows.any { it[0] == title } }
        val topMethods = rows.drop(1).filter { it[0] == "Most complex methods" }
        topMethods.map { it[1] }.distinct() shouldBe listOf("1", "2", "3")
        topMethods.forEach { it[2].shouldNotBeBlank() }
        rows.drop(1).filter { it[0] == "Provenance" }.forEach { (it[1] to it[2]) shouldBe ("" to "") }
    }

    test("the provenance names the JAR, the version and the options") {
        val provenance = summaryJson["provenance"]!!.jsonObject

        provenance["jar"]!!.jsonPrimitive.content shouldBe jar.name
        provenance["jarlensVersion"]!!.jsonPrimitive.content shouldBe "1.2.3"
        provenance["top"]!!.jsonPrimitive.int shouldBe 3
        provenance["mergeNested"]!!.jsonPrimitive.content shouldBe "false"
        provenance["excludedClasses"]!!.jsonPrimitive.int shouldBe 0
    }

    test("summary.json starts with its schema version and nests the sections") {
        summaryJson.keys.first() shouldBe "schemaVersion"
        summaryJson["schemaVersion"]!!.jsonPrimitive.int shouldBe SummaryReport.SUMMARY_SCHEMA_VERSION
        SummaryReport.SUMMARY_SCHEMA_VERSION shouldBe 4
        summaryJson.keys.toList() shouldBe listOf("schemaVersion") + SummaryReport.sections(result)
            .map { it.key }
        val first = summaryJson["topMethods"]!!.jsonArray.first().jsonObject
        first["rank"]!!.jsonPrimitive.int shouldBe 1
        first.keys.toList() shouldBe listOf(
            "rank", "class", "name", "descriptor", "firstLine", "kind", "cyclomaticComplexity", "instructions",
            "declaringClass"
        )
        val expected = result.report.topMethods.first()
        first["class"]!!.jsonPrimitive.content shouldBe expected.className
        first["name"]!!.jsonPrimitive.content shouldBe expected.methodName
        first["descriptor"]!!.jsonPrimitive.content shouldBe expected.descriptor
        first["kind"]!!.jsonPrimitive.content shouldBe expected.kind
        first["declaringClass"]!!.jsonPrimitive.content shouldBe expected.declaringClass
        first["cyclomaticComplexity"]!!.jsonPrimitive.int shouldBe expected.cyclomaticComplexity
        summaryJson["topMethods"]!!.jsonArray shouldHaveSize 3
        summaryJson["violationsByType"]!!.jsonObject.keys shouldBe ViolationType.entries.map { it.name }.toSet()
    }

    test("the worst severity of each type that has violations is in the summary") {
        val worst = summaryJson["worstSeverityByType"]!!.jsonObject
        val expected = result.report.violations.worstSeverityByType

        worst.keys shouldBe expected.keys.map { it.name }.toSet()
        expected.forEach { (type, severity) -> worst[type.name]!!.jsonPrimitive.content shouldBe severity.name }
        (expected.isNotEmpty()) shouldBe true
        expected.forEach { (type, severity) ->
            result.violations.byCategory.values.flatten().filter { it.type == type }
                .minOf { it.severity } shouldBe severity
        }
    }

    test("violations.json has the schema version and one object per violation with the CSV values") {
        violationsJson["schemaVersion"]!!.jsonPrimitive.int shouldBe SummaryReport.VIOLATIONS_SCHEMA_VERSION
        SummaryReport.VIOLATIONS_SCHEMA_VERSION shouldBe 3
        val violations = violationsJson["violations"]!!.jsonArray
        violations shouldHaveSize result.violations.summary.total
        val csvRows = csv(dir, "violations.csv").drop(1)
        violations.zip(csvRows).forEach { (json, row) ->
            val obj: JsonObject = json.jsonObject
            obj["id"]!!.jsonPrimitive.content shouldBe row[0]
            obj["type"]!!.jsonPrimitive.content shouldBe row[1]
            obj["severity"]!!.jsonPrimitive.content shouldBe row[2]
            obj["title"]!!.jsonPrimitive.content shouldBe row[14]
        }
    }

    test("a cycle violation is one per component and carries its hubs, in CSV and in JSON") {
        val components = result.tangles.packages +
            result.tangles.classes.filterNot { it.parentChildOnly }
        components.isNotEmpty() shouldBe true
        val rows = csv(dir, "violations.csv")
        val cycleColumn = rows.first().indexOf("Tangle Hubs")
        val typeColumn = rows.first().indexOf("Type")
        val valueColumn = rows.first().indexOf("Value")
        val cycleRows = rows.drop(1).filter { it[typeColumn] == "CIRCULAR_DEPENDENCY" }

        rows.first().takeLast(3) shouldBe listOf("Tangle Hubs", "Suppressed", "Framework Instantiated")
        cycleRows.associate { it[0] to it[cycleColumn] } shouldBe
            components.associate { c -> c.id to c.hubs.joinToString(";") { it.name } }
        cycleRows.associate { it[0] to it[valueColumn] } shouldBe components.associate { it.id to it.size.toString() }
        rows.drop(1).filter { it[typeColumn] != "CIRCULAR_DEPENDENCY" }.forEach { it[cycleColumn] shouldBe "" }

        val json = violationsJson["violations"]!!.jsonArray.map { it.jsonObject }
        json.filter { it["type"]!!.jsonPrimitive.content == "CIRCULAR_DEPENDENCY" }
            .associate { v ->
                v["id"]!!.jsonPrimitive.content to v["tangleHubs"]!!.jsonArray.map { it.jsonPrimitive.content }
            } shouldBe
            components.associate { c -> c.id to c.hubs.map { it.name } }
        json.filter { it["type"]!!.jsonPrimitive.content != "CIRCULAR_DEPENDENCY" }
            .forEach { it["tangleHubs"] shouldBe JsonNull }
    }

    test("the same numbers in CSV, Excel and JSON") {
        val total = result.violations.summary.total
        val summaryRows = csv(dir, "summary.csv").drop(1)
        fun scalar(section: String, metric: String) = summaryRows.first { it[0] == section && it[3] == metric }[4]

        scalar("Violations", "Total") shouldBe total.toString()
        summaryJson["violations"]!!.jsonObject["total"]!!.jsonPrimitive.int shouldBe total
        scalar("Size", "Classes") shouldBe csv(dir, "classes.csv").drop(1).size.toString()
        summaryJson["size"]!!.jsonObject["classes"]!!.jsonPrimitive.int shouldBe
            csv(dir, "classes.csv").drop(1).size

        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use { workbook ->
            workbook.getSheet("Violations").lastRowNum shouldBe total
            workbook.getSheet("Overview").lastRowNum shouldBe summaryRows.size
            val overview = workbook.getSheet("Overview")
            overview.getRow(0).getCell(0).stringCellValue shouldBe "Section"
            val totalRow = (1..overview.lastRowNum).map { overview.getRow(it) }
                .first { it.getCell(0).stringCellValue == "Violations" && it.getCell(3).stringCellValue == "Total" }
            totalRow.getCell(4).numericCellValue.toInt() shouldBe total
        }
    }

    fun entities(name: String) = Json.parseToJsonElement(File(dir, "$name.json").readText()).jsonObject

    test("packages.json, classes.json and methods.json carry every CSV column, row for row") {
        mapOf(
            "packages" to PackageRows.HEADERS,
            "classes" to ClassRows.HEADERS,
            "methods" to MethodRows.HEADERS
        ).forEach { (name, headers) ->
            val json = entities(name)
            val csvRows = csv(dir, "$name.csv").drop(1)
            val objects = json[name]!!.jsonArray

            json.keys.toList() shouldBe listOf("schemaVersion", name)
            json["schemaVersion"]!!.jsonPrimitive.int shouldBe SummaryReport.SCHEMA_VERSION
            objects shouldHaveSize csvRows.size
            objects.first().jsonObject.keys.toList() shouldBe headers.map { SummaryReport.camel(it) }
            headers.map { SummaryReport.camel(it) }.toSet() shouldHaveSize headers.size
            objects.zip(csvRows).forEach { (obj, row) ->
                obj.jsonObject.values.first().jsonPrimitive.content shouldBe row.first()
            }
        }
    }

    test("numbers are numbers, flags are flags and an undefined ratio is null in the entity files") {
        val classes = entities("classes")["classes"]!!.jsonArray.map { it.jsonObject }
        val csvClasses = csv(dir, "classes.csv")
        val header = csvClasses.first()
        val tccColumn = header.indexOf("TCC")

        classes.first()["methodCount"]!!.jsonPrimitive.int shouldBe
            csvClasses[1][header.indexOf("Method Count")].toInt()
        classes.forEachIndexed { i, obj ->
            val text = csvClasses[i + 1][tccColumn]
            if (text.isEmpty()) {
                obj["tcc"] shouldBe JsonNull
            } else {
                // CSV and JSON round to three decimals
                obj["tcc"]!!.jsonPrimitive.double shouldBe text.toDouble()
            }
        }
        (classes.any { it["tcc"] == JsonNull }) shouldBe true
        val methods = entities("methods")["methods"]!!.jsonArray.map { it.jsonObject }
        methods.first()["isLambda"]!!.jsonPrimitive.boolean shouldBe csv(dir, "methods.csv")[1][5].toBoolean()
    }

    test("the dependency reports list every edge of the code graph in CSV, JSON and Excel") {
        val packageEdges = result.graph.packageDependencies()
        val classEdges = result.graph.classes().sumOf { result.graph.dependenciesOf(it).size }
        (packageEdges.isNotEmpty() && classEdges > 0) shouldBe true

        val packageCsv = csv(dir, "package-dependencies.csv")
        packageCsv.first() shouldBe listOf("From", "To", "Classes", "Tangle", "Cyclic")
        packageCsv.drop(1).map { Triple(it[0], it[1], it[2].toInt()) } shouldBe
            packageEdges.map { Triple(it.from, it.to, it.classCount) }

        val classCsv = csv(dir, "class-dependencies.csv")
        classCsv.first() shouldBe listOf("From", "To", "Type", "Tangle", "Cyclic", "Weight")
        classCsv.drop(1) shouldHaveSize classEdges
        classCsv.drop(1).forEach { it[2] shouldBe result.graph.dependenciesOf(it[0])[it[1]]!!.name }
        classCsv.drop(1).forEach { it[5].toInt() shouldBe result.graph.weightOf(it[0], it[1]) }
        classCsv.drop(1).all { it[5].toInt() >= 1 } shouldBe true

        val packageJson = entities("package-dependencies")
        packageJson.keys.toList() shouldBe listOf("schemaVersion", "dependencies")
        packageJson["dependencies"]!!.jsonArray shouldHaveSize packageEdges.size
        packageJson["dependencies"]!!.jsonArray.first().jsonObject.keys.toList() shouldBe
            listOf("from", "to", "classes", "tangle", "cyclic")
        val classJson = entities("class-dependencies")["dependencies"]!!.jsonArray
        classJson shouldHaveSize classEdges
        classJson.first().jsonObject.keys.toList() shouldBe
            listOf("from", "to", "type", "tangle", "cyclic", "weight")
        classJson.map { it.jsonObject["weight"]!!.jsonPrimitive.int } shouldBe classCsv.drop(1).map { it[5].toInt() }

        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use { workbook ->
            workbook.getSheet("Package Dependencies").lastRowNum shouldBe packageEdges.size
            workbook.getSheet("Class Dependencies").lastRowNum shouldBe classEdges
        }
    }

    test("the judgment inputs count the cycle components, the largest package and class tangle, and the cheap ones") {
        val components = result.tangles
        val expected = mapOf(
            "packageTangles" to components.packages.size,
            "classTangles" to components.classes.size,
            "largestPackageTangle" to components.packages.maxOf { it.size },
            "packageParentChildOnlyTangles" to components.packages.count { it.parentChildOnly },
            "largestClassTangle" to components.classes.maxOf { it.size },
            "nestedOnlyClassTangles" to components.classes.count { it.parentChildOnly }
        )

        val inputs = summaryJson["judgmentInputs"]!!.jsonObject
        expected.forEach { (key, value) -> inputs[key]!!.jsonPrimitive.int shouldBe value }
        inputs["classTanglePercent"]!!.jsonPrimitive.double shouldBe
            (result.health.classTanglePercent plusOrMinus 0.0005)
        inputs["packageTanglePercentWithoutParentChild"]!!.jsonPrimitive.double shouldBe
            (result.health.packageTanglePercentWithoutParentChild plusOrMinus 0.0005)

        val csvInputs = csv(dir, "summary.csv").filter { it[0] == "Judgment Inputs" }.associate { it[3] to it[4] }
        csvInputs["Package Tangles"] shouldBe expected.getValue("packageTangles").toString()
        csvInputs["Class Tangles"] shouldBe expected.getValue("classTangles").toString()
        csvInputs["Largest Package Tangle"] shouldBe expected.getValue("largestPackageTangle").toString()
        csvInputs["Package Parent Child Only Tangles"] shouldBe
            expected.getValue("packageParentChildOnlyTangles").toString()
    }

    test("the filtered counts are raw and afterFilter: raw is the count of the violations, nothing is lost") {
        val violations = result.violations.byCategory.values.flatten()
        val inputs = summaryJson["judgmentInputs"]!!.jsonObject
        val csvInputs = csv(dir, "summary.csv").filter { it[0] == "Judgment Inputs" }.associate { it[3] to it[4] }

        mapOf(
            "unstablePackages" to
                Triple(ViolationType.UNSTABLE_PACKAGE, "Unstable Packages", result.health.unstablePackages),
            "godClasses" to Triple(ViolationType.GOD_CLASS, "God Classes", result.health.godClasses),
            "highlyCoupledClasses" to Triple(ViolationType.HIGH_COUPLING_CLASS, "Highly Coupled Classes", null),
            "lowCohesionClasses" to
                Triple(ViolationType.LOW_COHESION_CLASS, "Low Cohesion Classes", result.health.lowCohesionClasses),
            "complexMethods" to
                Triple(ViolationType.HIGH_COMPLEXITY_METHOD, "Complex Methods", result.health.complexMethods)
        ).forEach { (key, expected) ->
            val (type, label, healthCount) = expected
            val rows = violations.filter { it.type == type }
            val count = inputs[key]!!.jsonObject

            count.keys.toList() shouldBe listOf("raw", "afterFilter")
            count["raw"]!!.jsonPrimitive.int shouldBe rows.size
            count["afterFilter"]!!.jsonPrimitive.int shouldBe rows.count { it.suppressed == null }
            healthCount?.let { count["afterFilter"]!!.jsonPrimitive.int shouldBe it } // the health counts are filtered
            csvInputs[label] shouldBe rows.size.toString()
            csvInputs["$label After Filter"] shouldBe rows.count { it.suppressed == null }.toString()
        }
    }

    test("the list definitions are an object per list with its order and filter, in JSON and in the CSV") {
        val definitions = summaryJson["listDefinitions"]!!.jsonObject

        definitions.keys.toList() shouldBe listOf(
            "topMethods", "dominantMethod", "broadClasses", "cycleHubs", "zoneOfPain", "complexAndWidelyUsed",
            "mostDependent"
        )
        definitions.values.forEach { it.jsonObject.keys.toList() shouldBe listOf("order", "filter") }
        val expected = result.report.listDefinitions.first { it.list == "Top Methods" }
        definitions["topMethods"]!!.jsonObject["order"]!!.jsonPrimitive.content shouldBe expected.order
        val csvRow = csv(dir, "summary.csv").first { it[0] == "List Definitions" && it[3] == "Most complex methods" }
        csvRow[4] shouldBe "${expected.order}; ${expected.filter}"
    }

    test("the summary says how many suppressed methods the top list passed over") {
        val skipped = summaryJson["suppressedInTopLists"]!!.jsonObject

        skipped.keys.toList() shouldBe listOf("topMethods")
        skipped["topMethods"]!!.jsonPrimitive.int shouldBe result.report.skipped.topMethods
        val csvRows = csv(dir, "summary.csv").filter { it[0] == "Suppressed In Top Lists" }.associate { it[3] to it[4] }
        csvRows["Most complex methods"] shouldBe result.report.skipped.topMethods.toString()
    }

    test("the fixture has a package tangle, or the component checks prove nothing") {
        result.tangles.packages.isNotEmpty() shouldBe true
        result.tangles.classes.isNotEmpty() shouldBe true
    }

    test("tangles.csv has one row per component, packages first, under the documented columns") {
        val rows = csv(dir, "tangles.csv")
        val components = result.tangles.all()

        rows.first() shouldBe TangleRows.HEADERS
        rows.drop(1) shouldHaveSize components.size
        rows.drop(1).zip(components).forEach { (row, component) ->
            row[0] shouldBe component.id
            row[1] shouldBe component.level.label
            row[2].toInt() shouldBe component.size
            row[3].toInt() shouldBe component.cycles
            row[4] shouldBe component.parentChildOnly.toString()
            row[5] shouldBe
                component.hubs.joinToString(";") { "${it.name} [cycles ${it.inCycles}, ca ${it.ca}, ce ${it.ce}]" }
            row[6] shouldBe component.backEdges.joinToString(";") { "${it.from} -> ${it.to} (${it.classEdges})" }
            row[7].toInt() shouldBe component.backEdgeTotal
            row[8].toInt() shouldBe component.backEdgeClassDependencies
            row[9] shouldBe component.members.joinToString(";")
        }
    }

    test("tangle-members.csv has one row per member of every component, and the same rows are in JSON and Excel") {
        val components = result.tangles.all()
        (components.isNotEmpty()) shouldBe true
        val rows = csv(dir, "tangle-members.csv")

        rows.first() shouldBe listOf("Tangle", "Member")
        rows.drop(1) shouldBe components.flatMap { c -> c.members.map { listOf(c.id, it) } }
        components.forEach { c -> rows.drop(1).count { it[0] == c.id } shouldBe c.size }
        entities("tangle-members")["tangleMembers"]!!.jsonArray.map {
            it.jsonObject["tangle"]!!.jsonPrimitive.content to it.jsonObject["member"]!!.jsonPrimitive.content
        } shouldBe rows.drop(1).map { it[0] to it[1] }
        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use {
            it.getSheet("Tangle Members").lastRowNum shouldBe rows.size - 1
        }
    }

    test("tangle-back-edges.csv has one row per back edge of every component, with the class edges as Count") {
        val components = result.tangles.all()
        val rows = csv(dir, "tangle-back-edges.csv")

        rows.first() shouldBe listOf("Tangle", "From", "To", "Count")
        rows.drop(1) shouldBe components.flatMap { c ->
            c.backEdges.map { listOf(c.id, it.from, it.to, it.classEdges.toString()) }
        }
        (rows.size > 1) shouldBe true
        components.forEach { c -> rows.drop(1).count { it[0] == c.id } shouldBe c.backEdges.size }
        val backEdgesJson = entities("tangle-back-edges")["tangleBackEdges"]!!.jsonArray
        backEdgesJson.map { it.jsonObject["count"]!!.jsonPrimitive.int } shouldBe rows.drop(1).map { it[3].toInt() }
        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use {
            it.getSheet("Tangle Back Edges").lastRowNum shouldBe rows.size - 1
        }
    }

    test("external-dependencies.csv lists every dependency outside the JAR, and JSON and Excel hold the same rows") {
        val rows = csv(dir, "external-dependencies.csv")

        rows.first() shouldBe listOf("From", "To", "To Package", "Type", "Weight", "JDK")
        (rows.size > 1) shouldBe true
        rows.drop(1) shouldHaveSize result.externalDependencies.size
        rows.drop(1).forEach { row ->
            result.graph.classNamed(row[0]) shouldNotBe null
            result.graph.classNamed(row[1]) shouldBe null
            (row[4].toInt() >= 1) shouldBe true
            row[5] shouldBe (row[1].startsWith("java.") || row[1].startsWith("javax.")).toString()
        }
        val json = entities("external-dependencies")["dependencies"]!!.jsonArray
        json.first().jsonObject.keys.toList() shouldBe listOf("from", "to", "toPackage", "type", "weight", "jdk")
        json.map { it.jsonObject["to"]!!.jsonPrimitive.content } shouldBe rows.drop(1).map { it[1] }
        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use {
            it.getSheet("External Dependencies").lastRowNum shouldBe rows.size - 1
        }
    }

    test("nodes.csv has one row per package, per class and per external class, and the other files join to it") {
        val rows = csv(dir, "nodes.csv")

        rows.first() shouldBe listOf("Name", "Level", "Kind", "Package", "External")
        val packageRows = rows.drop(1).filter { it[1] == "package" }
        val classRows = rows.drop(1).filter { it[1] == "class" }
        val externalRows = rows.drop(1).filter { it[1] == "external" }
        packageRows.map { it[0] } shouldBe csv(dir, "packages.csv").drop(1).map { it[0] }
        classRows.map { it[0] } shouldBe csv(dir, "classes.csv").drop(1).map { it[0] }
        classRows.map { it[3] } shouldBe csv(dir, "classes.csv").drop(1).map { it[1] }
        externalRows.map { it[0] } shouldBe result.externalDependencies.map { it.to }.distinct()
        rows.drop(1).map { it[4] } shouldBe
            rows.drop(1).map { (it[1] == "external").toString() }
        rows.drop(1).map { it[0] to it[1] }.distinct() shouldHaveSize rows.size - 1
        val names = classRows.map { it[0] }.toSet() + externalRows.map { it[0] }
        csv(dir, "class-dependencies.csv").drop(1).forEach { (it[0] in names) shouldBe true }
        csv(dir, "external-dependencies.csv").drop(1).forEach { (it[1] in names) shouldBe true }
        entities("nodes")["nodes"]!!.jsonArray.map { it.jsonObject["name"]!!.jsonPrimitive.content } shouldBe
            rows.drop(1).map { it[0] }
        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use {
            it.getSheet("Nodes").lastRowNum shouldBe rows.size - 1
        }
    }

    test("the new columns follow the formatting rules of the other fields in every format") {
        // whole numbers are numeric cells with the format 0 and JSON numbers; flags are booleans in Excel and JSON
        val numbers = mapOf(
            "class-dependencies" to ("Class Dependencies" to listOf(5 to "weight")),
            "external-dependencies" to ("External Dependencies" to listOf(4 to "weight")),
            "tangle-back-edges" to ("Tangle Back Edges" to listOf(3 to "count"))
        )
        val flags = mapOf(
            "external-dependencies" to ("External Dependencies" to (5 to "jdk")),
            "nodes" to ("Nodes" to (4 to "external"))
        )
        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use { workbook ->
            numbers.forEach { (file, spec) ->
                val sheet = workbook.getSheet(spec.first)
                val array = entities(file).values.first { it is kotlinx.serialization.json.JsonArray }.jsonArray
                (array.size > 0) shouldBe true
                spec.second.forEach { (column, field) ->
                    (1..sheet.lastRowNum).forEach { r ->
                        val cell = sheet.getRow(r).getCell(column)
                        cell.cellType shouldBe org.apache.poi.ss.usermodel.CellType.NUMERIC
                        cell.cellStyle.dataFormatString shouldBe "0"
                        array[r - 1].jsonObject[field]!!.jsonPrimitive.isString shouldBe false
                        array[r - 1].jsonObject[field]!!.jsonPrimitive.int shouldBe cell.numericCellValue.toInt()
                    }
                }
            }
            flags.forEach { (file, spec) ->
                val sheet = workbook.getSheet(spec.first)
                val array = entities(file).values.first { it is kotlinx.serialization.json.JsonArray }.jsonArray
                val (column, field) = spec.second
                (1..sheet.lastRowNum).forEach { r ->
                    val cell = sheet.getRow(r).getCell(column)
                    cell.cellType shouldBe org.apache.poi.ss.usermodel.CellType.BOOLEAN
                    array[r - 1].jsonObject[field]!!.jsonPrimitive.boolean shouldBe cell.booleanCellValue
                }
            }
        }
    }

    test("the JSON key of every column is the camel form of its header, also in the files written by hand") {
        violationsJson["violations"]!!.jsonArray.first().jsonObject.keys.toList() shouldBe
            ViolationRows.HEADERS.map { SummaryReport.camel(it) }
        entities("tangles")["tangles"]!!.jsonArray.first().jsonObject.keys.toList() shouldBe
            TangleRows.HEADERS.map { SummaryReport.camel(it) }
        listOf(
            "tangle-members" to TangleMemberRows.HEADERS,
            "tangle-back-edges" to TangleBackEdgeRows.HEADERS,
            "package-dependencies" to PackageDependencyRows.HEADERS,
            "class-dependencies" to ClassDependencyRows.HEADERS
        ).forEach { (file, headers) ->
            val array = entities(file).entries.single { it.key != "schemaVersion" }.value.jsonArray
            array.first().jsonObject.keys.toList() shouldBe headers.map { SummaryReport.camel(it) }
        }
    }

    test("tangles.json has the arrays of the CSV strings, and the Excel sheet the same rows") {
        val json = entities("tangles")
        val components = result.tangles.all()

        json.keys.toList() shouldBe listOf("schemaVersion", "tangles")
        val objects = json["tangles"]!!.jsonArray.map { it.jsonObject }
        objects.map { it["id"]!!.jsonPrimitive.content } shouldBe components.map { it.id }
        objects.first().keys.toList() shouldBe listOf(
            "id", "level", "size", "cycles", "parentChildOnly", "hubs", "backEdges", "backEdgeTotal",
            "backEdgeClassDependencies", "members"
        )
        objects.zip(components).forEach { (obj, component) ->
            obj["members"]!!.jsonArray.map { it.jsonPrimitive.content } shouldBe component.members
            obj["hubs"]!!.jsonArray.map { it.jsonObject["name"]!!.jsonPrimitive.content } shouldBe
                component.hubs.map { it.name }
            obj["hubs"]!!.jsonArray.firstOrNull()?.jsonObject?.keys?.toList()?.shouldBe(
                listOf("name", "inCycles", "ca", "ce")
            )
            obj["backEdges"]!!.jsonArray.firstOrNull()?.jsonObject?.keys?.toList()?.shouldBe(
                listOf("from", "to", "classEdges")
            )
            obj["backEdgeTotal"]!!.jsonPrimitive.int shouldBe component.backEdgeTotal
            obj["backEdgeClassDependencies"]!!.jsonPrimitive.int shouldBe component.backEdgeClassDependencies
            obj["parentChildOnly"]!!.jsonPrimitive.boolean shouldBe component.parentChildOnly
        }
        XSSFWorkbook(File(dir, "metrics.xlsx").inputStream()).use { workbook ->
            workbook.getSheet("Tangles").lastRowNum shouldBe components.size
        }
    }

    test("packages and classes name their component in an appended column, empty outside a tangle") {
        val packageRows = csv(dir, "packages.csv")
        packageRows.first().last() shouldBe "Tangle"
        packageRows.drop(1).forEach { it.last() shouldBe result.tangles.packageTangle(it[0]) }
        packageRows.drop(1).any { it.last().isNotEmpty() } shouldBe true
        packageRows.drop(1).any { it.last().isEmpty() } shouldBe true

        val classRows = csv(dir, "classes.csv")
        classRows.first()[classRows.first().size - 2] shouldBe "Tangle"
        classRows.first().last() shouldBe "Source File"
        classRows.drop(1).forEach { it[it.size - 2] shouldBe result.tangles.classTangle(it[0]) }

        val packageJson = entities("packages")["packages"]!!.jsonArray.map { it.jsonObject }
        packageJson.forEach {
            it["tangle"]!!.jsonPrimitive.content shouldBe
                result.tangles.packageTangle(it["package"]!!.jsonPrimitive.content)
        }
    }

    test("a dependency is cyclic when both ends are in the same component, and names that component") {
        val packageRows = csv(dir, "package-dependencies.csv").drop(1)
        val cyclic = packageRows.filter { it[4] == "true" }
        cyclic.isNotEmpty() shouldBe true
        packageRows.forEach { row ->
            val from = result.tangles.packageTangle(row[0])
            val same = from.isNotEmpty() && from == result.tangles.packageTangle(row[1])
            row[3] shouldBe (if (same) from else "")
            row[4] shouldBe same.toString()
        }

        val classRows = csv(dir, "class-dependencies.csv").drop(1)
        classRows.forEach { row ->
            val from = result.tangles.classTangle(row[0])
            val same = from.isNotEmpty() && from == result.tangles.classTangle(row[1])
            row[3] shouldBe (if (same) from else "")
            row[4] shouldBe same.toString()
        }
        entities("package-dependencies")["dependencies"]!!.jsonArray.map { it.jsonObject }
            .count { it["cyclic"]!!.jsonPrimitive.boolean } shouldBe cyclic.size
    }

    test(
        "the legend describes the columns of tangles.csv and the appended Component columns and Source File"
    ) {
        val legend = csv(dir, CsvExporter.LEGEND_FILE).drop(1)

        legend.filter { it[0] == "tangles.csv" }.map { it[1] } shouldBe TangleRows.HEADERS
        legend.filter { it[0] == "tangle-members.csv" }.map { it[1] } shouldBe listOf("Tangle", "Member")
        legend.filter { it[0] == "tangle-back-edges.csv" }.map { it[1] } shouldBe
            listOf("Tangle", "From", "To", "Count")
        legend.filter { it[0] == "packages.csv" }.last()[1] shouldBe "Tangle"
        legend.filter { it[0] == "classes.csv" }.takeLast(2).map { it[1] } shouldBe listOf("Tangle", "Source File")
    }

    test("the legend describes the columns of violations.csv and summary.csv") {
        val legend = csv(dir, CsvExporter.LEGEND_FILE).drop(1)

        legend.filter { it[0] == "violations.csv" }.map { it[1] } shouldBe ViolationRows.HEADERS
        legend.filter { it[0] == "summary.csv" }.map { it[1] } shouldBe
            (SummaryReport.HEADERS + SummaryReport.DISTRIBUTION_COLUMNS.map { it.first })
        legend.filter { it[0] == "package-dependencies.csv" }.map { it[1] } shouldBe
            listOf("From", "To", "Classes", "Tangle", "Cyclic")
        legend.filter { it[0] == "class-dependencies.csv" }.map { it[1] } shouldBe
            listOf("From", "To", "Type", "Tangle", "Cyclic", "Weight")
    }
})
