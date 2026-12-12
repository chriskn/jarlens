package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.model.code.PackageDependency
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import kotlin.math.abs

/** graph.js and graph/<n>.js: the package tree with counts, sibling edges per level, the classes of each package. */
class ReportGraphDataTest : FunSpec({

    fun cls(name: String, vararg targets: String) =
        aClass(name, outgoingDependencies = targets.map { aDependency(name, it) }.toSet())

    val result = anAnalysisResult(
        packages = listOf(
            aPackage("", listOf(cls("Main", "app.App"))),
            aPackage("app", listOf(cls("app.App", "app.web.Page", "lib.Util"))),
            aPackage("app.core", listOf(cls("app.core.A", "app.core.impl.I"), cls("app.core.B"))),
            aPackage("app.core.impl", listOf(cls("app.core.impl.I", "app.core.A"))),
            aPackage("app.web", listOf(cls("app.web.Page", "app.core.A", "app.core.B", "lib.Util"))),
            aPackage("lib", listOf(cls("lib.Util"), cls("lib.Lonely")))
        )
    )
    val dir = Files.createTempDirectory("report-graph").toFile().apply { deleteOnExit() }
    ReportDataWriter().write(result, dir)
    val data = File(dir, "report/data")

    fun payload(key: String): JsonObject =
        Json.parseToJsonElement(File(data, "$key.js").readText().substringAfter("] = ").removeSuffix(";\n"))
            .jsonObject

    fun rows(file: JsonObject, array: String) = file[array]!!.jsonArray.map { it.jsonObject }

    fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    fun JsonObject.number(key: String) = getValue(key).jsonPrimitive.int

    val graph = payload("graph")
    val nodes = rows(graph, "nodes").associateBy { it.text("id") }

    // the picture of the top-level nodes has no node of its own: its size is the one the widest sibling needs
    fun nodeExtent(parent: String, key: String): Int =
        if (parent.isEmpty()) Int.MAX_VALUE else nodes.getValue(parent).number(key)

    test("the tree: parent is the longest shorter package, the default package gets a name") {
        nodes.keys shouldBe setOf("(default)", "app", "app.core", "app.core.impl", "app.web", "lib")
        nodes.mapValues { it.value.text("parent") } shouldBe mapOf(
            "(default)" to "", "app" to "", "app.core" to "app", "app.core.impl" to "app.core",
            "app.web" to "app", "lib" to ""
        )
        nodes.mapValues { it.value.number("depth") } shouldBe
            mapOf("(default)" to 0, "app" to 0, "app.core" to 1, "app.core.impl" to 2, "app.web" to 1, "lib" to 0)
        nodes.getValue("app.core").text("label") shouldBe "core"
        nodes.getValue("app.core.impl").text("label") shouldBe "impl"
        nodes.getValue("app").number("children") shouldBe 2
    }

    test("the classes of a node are its own and those of the nodes below; every parent is the sum of its children") {
        nodes.getValue("app").number("classes") shouldBe 5
        nodes.getValue("app").number("ownClasses") shouldBe 1
        nodes.values.forEach { node ->
            val below = nodes.values.filter { it.text("parent") == node.text("id") }.sumOf { it.number("classes") }
            node.number("classes") shouldBe node.number("ownClasses") + below
        }
    }

    test("the pairs table holds every package dependency, so any two boxes can be added up") {
        val own = anAnalysisResult(
            packages = listOf(
                aPackage("app", listOf(cls("app.A"))),
                aPackage("app.sub", listOf(cls("app.sub.B"))),
                aPackage("lib", listOf(cls("lib.C")))
            ),
            packageDependencies = listOf(
                PackageDependency("app.sub", "lib", 3),
                PackageDependency("app", "lib", 1)
            )
        )
        val out = Files.createTempDirectory("report-pairs").toFile().apply { deleteOnExit() }
        ReportDataWriter().write(own, out)
        val script = File(out, "report/data/graph.js").readText().substringAfter("] = ").removeSuffix(";\n")
        val table = rows(Json.parseToJsonElement(script).jsonObject, "pairs")
        val pairs = table.associate { (it.text("from") to it.text("to")) to it.number("classes") }

        pairs shouldBe mapOf(("app.sub" to "lib") to 3, ("app" to "lib") to 1)
    }

    test("a sibling edge counts the class dependencies from below one end to below the other") {
        val packageDependencies = result.graph.packageDependencies()

        fun under(name: String, root: String) = name == root || name.startsWith("$root.")

        val expected = mutableMapOf<Pair<String, String>, Int>()
        val ids = nodes.keys.map { if (it == "(default)") "" else it }
        for (a in ids) {
            for (b in ids) {
                val parentA = nodes.getValue(a.ifEmpty { "(default)" }).text("parent")
                val parentB = nodes.getValue(b.ifEmpty { "(default)" }).text("parent")
                if (a == b || parentA != parentB) continue
                val count = packageDependencies
                    .filter { dep -> under(dep.from, a) && under(dep.to, b) && a.isNotEmpty() && b.isNotEmpty() }
                    .sumOf { it.classCount }
                if (count > 0) expected[a to b] = count
            }
        }
        val edges = rows(graph, "edges").associate { (it.text("from") to it.text("to")) to it.number("classes") }

        edges shouldBe expected
    }

    test("siblings do not overlap, and a node is as big as the picture of its children") {
        nodes.values.groupBy { it.text("parent") }.forEach { (parent, siblings) ->
            siblings.forEach { a ->
                siblings.filter { it !== a }.forEach { b ->
                    val apart = abs(a.number("x") - b.number("x")) >= LayeredLayout.NODE_WIDTH ||
                        abs(a.number("y") - b.number("y")) >= LayeredLayout.NODE_HEIGHT
                    apart shouldBe true
                }
                (abs(a.number("x")) + LayeredLayout.NODE_WIDTH / 2 <= nodeExtent(parent, "width") / 2 + 1) shouldBe true
            }
        }
        nodes.getValue("app.core.impl").number("width") shouldBe 0
        (nodes.getValue("app").number("width") > 0) shouldBe true
        (nodes.getValue("app").number("height") > 0) shouldBe true
    }

    val shardPayloads = payload("shards")["graph"]!!.jsonArray.map { it.jsonObject }.associate { entry ->
        entry.text("package") to payload(entry["keys"]!!.jsonArray.single().jsonPrimitive.content)
    }

    test("every class of a shard has a place, no two on one point, and its node knows the size of the picture") {
        shardPayloads.forEach { (pkg, shard) ->
            val classes = rows(shard, "classes")
            classes.map { it.number("x") to it.number("y") }.toSet().size shouldBe classes.size
            val node = nodes.getValue(pkg.ifEmpty { "(default)" })
            classes.forEach {
                val halfWidth = node.number("classWidth") / 2 + 1
                val halfHeight = node.number("classHeight") / 2 + 1
                (abs(it.number("x")) + it.number("width") / 2 <= halfWidth) shouldBe true
                (abs(it.number("y")) + LayeredLayout.NODE_HEIGHT / 2 <= halfHeight) shouldBe true
            }
        }
    }

    test("a node with classes of its own has a class picture, a node without has none") {
        nodes.values.forEach { node ->
            val has = node.number("ownClasses") > 0
            (node.number("classWidth") > 0) shouldBe has
            (node.number("classHeight") > 0) shouldBe has
        }
    }

    test("isolated is true for a class without any dependency, internal or external, in either direction") {
        val names = result.packages.flatMap { it.classes }.map { it.name }
        val targets = names.flatMap { name -> result.graph.dependenciesOf(name).keys }.toSet()
        val expected = names.filter { it !in targets && result.graph.dependenciesOf(it).isEmpty() }
        val isolated = shardPayloads.values.flatMap { rows(it, "classes") }
            .filter { it.getValue("isolated").jsonPrimitive.boolean }.map { it.text("class") }

        expected shouldBe listOf("lib.Lonely")
        isolated shouldContainExactlyInAnyOrder expected
    }

    test("the layout columns are only in the graph data of the report") {
        val others = File(dir, "report").walkTopDown().filter { it.isFile && it.extension == "js" }
            .filter { !it.path.replace('\\', '/').contains("/data/graph") }
        others.forEach { it.readText().contains("classWidth") shouldBe false }
    }

    test("an edge inside a tangle is cyclic") {
        val cyclic = rows(graph, "edges").filter { it.getValue("cyclic").jsonPrimitive.boolean }

        cyclic.map { it.text("from") to it.text("to") } shouldContainExactlyInAnyOrder
            result.graph.packageDependencies()
                .filter {
                    val c = result.cycleComponents.packageComponent(it.from)
                    c.isNotEmpty() && c == result.cycleComponents.packageComponent(it.to)
                }
                .filter { it.from.substringBeforeLast('.', "") == it.to.substringBeforeLast('.', "") }
                .map { it.from to it.to }
    }

    test("every class is in exactly one shard, the one of its package, and the nodes name the shard") {
        val manifest = payload("shards")["graph"]!!.jsonArray.map { it.jsonObject }
        val shardClasses = manifest.flatMap { entry ->
            val key = entry["keys"]!!.jsonArray.single().jsonPrimitive.content
            rows(payload(key), "classes").map { it.text("class") to entry.text("package") }
        }

        shardClasses.map { it.first } shouldContainExactlyInAnyOrder result.packages.flatMap { p ->
            p.classes.map { it.name }
        }
        shardClasses.toSet() shouldBe result.packages.flatMap { p -> p.classes.map { it.name to p.name } }.toSet()
        nodes.values.filter { it.text("shard").isNotEmpty() }.map { it.text("shard") } shouldContainExactlyInAnyOrder
            manifest.map { it["keys"]!!.jsonArray.single().jsonPrimitive.content }
    }

    test("every class dependency is an edge inside one shard or a pair of out and in rows") {
        val shards = payload("shards")["graph"]!!.jsonArray.map { it.jsonObject }
            .map { payload(it["keys"]!!.jsonArray.single().jsonPrimitive.content) }
        val total = result.packages.sumOf { p -> p.classes.sumOf { result.graph.dependenciesOf(it.name).size } }
        val internal = shards.sumOf { rows(it, "edges").size }
        fun sum(direction: String) = shards.sumOf { shard ->
            rows(shard, "external").filter { it.text("direction") == direction }.sumOf { it.number("classes") }
        }
        val out = sum("out")
        val incoming = sum("in")

        internal + out shouldBe total
        incoming shouldBe out
    }
})
