package com.github.chriskn.jarlens.analysis.components

import com.github.chriskn.jarlens.analysis.components.TangleCalculator.Edge
import com.github.chriskn.jarlens.analysis.components.TangleCalculator.Stats
import com.github.chriskn.jarlens.model.graph.ClassNode
import com.github.chriskn.jarlens.model.graph.CodeGraph
import com.github.chriskn.jarlens.model.graph.JarInfo
import com.github.chriskn.jarlens.model.graph.PackageNode
import com.github.chriskn.jarlens.model.structure.CycleLevel
import com.github.chriskn.jarlens.model.structure.TangleBackEdge
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aCodeGraph
import com.github.chriskn.jarlens.testdata.aPackage
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

class TangleCalculatorTest : FunSpec({
    fun edge(from: String, to: String, references: Int = 1) = Edge(from, to, references)

    fun components(
        edges: List<Edge>,
        cycles: List<List<String>> = emptyList(),
        stats: (String) -> Stats = { Stats(0, 0, Double.NaN) },
        parentChildOnly: (List<String>, List<Edge>) -> Boolean = { _, _ -> false },
        level: CycleLevel = CycleLevel.PACKAGE
    ) = TangleCalculator.components(level, edges, cycles, stats, parentChildOnly)

    context("which tangles are components") {
        test("no edges, no components") {
            components(emptyList()).shouldBeEmpty()
        }

        test("a chain and a diamond are not tangles") {
            components(listOf(edge("A", "B"), edge("B", "C"), edge("A", "C"), edge("C", "D"))).shouldBeEmpty()
        }

        test("a mutual pair is one component of two members, sorted by name") {
            val result = components(listOf(edge("B", "A"), edge("A", "B")), listOf(listOf("A", "B", "A")))

            result.size shouldBe 1
            result.single().id shouldBe "PKGSCC_001"
            result.single().level shouldBe CycleLevel.PACKAGE
            result.single().members shouldBe listOf("A", "B")
            result.single().size shouldBe 2
            result.single().cycles shouldBe 1
        }

        test("a self-loop alone is not a component") {
            components(listOf(edge("A", "A"), edge("A", "B"))).shouldBeEmpty()
        }

        test("components are ordered by size, then by first member; ids count up") {
            val result = components(
                listOf(
                    edge("X", "Y"),
                    edge("Y", "X"),
                    edge("A", "B"),
                    edge("B", "C"),
                    edge("C", "A"),
                    edge("M", "N"),
                    edge("N", "M"),
                    edge("A", "X")
                )
            )

            result.map { it.id } shouldBe listOf("PKGSCC_001", "PKGSCC_002", "PKGSCC_003")
            result.map { it.members } shouldBe listOf(listOf("A", "B", "C"), listOf("M", "N"), listOf("X", "Y"))
        }

        test("the id prefix follows the level, and the id is padded to three digits") {
            val result = components(listOf(edge("A", "B"), edge("B", "A")), level = CycleLevel.CLASS)

            result.single().id shouldBe "CLSSCC_001"
            result.single().level shouldBe CycleLevel.CLASS
        }

        test("paths counts the cycles inside each component only") {
            val cycles = listOf(
                listOf("A", "B", "A"),
                listOf("A", "B", "C", "A"),
                listOf("M", "N", "M")
            )
            val result = components(
                listOf(edge("A", "B"), edge("B", "A"), edge("B", "C"), edge("C", "A"), edge("M", "N"), edge("N", "M")),
                cycles
            )

            result.map { it.cycles } shouldBe listOf(2, 1)
        }
    }

    context("parent and child") {
        test("the flag is what the predicate says about the sorted members and the edges inside the component") {
            val seen = mutableListOf<Pair<List<String>, List<Pair<String, String>>>>()
            val result = components(
                listOf(edge("b", "a"), edge("a", "b"), edge("b", "outside")),
                parentChildOnly = { members, arcs ->
                    seen.add(members to arcs.map { it.from to it.to }.sortedBy { it.first })
                    true
                }
            )

            result.single().parentChildOnly shouldBe true
            seen shouldBe listOf(listOf("a", "b") to listOf("a" to "b", "b" to "a"))
        }
    }

    context("parent and child at package level") {
        fun parentChild(members: List<String>, vararg arcs: Pair<String, String>) =
            TangleCalculator.parentChildPackages(members, arcs.map { edge(it.first, it.second) })

        test("a package and its direct sub-package") {
            parentChild(listOf("a.b", "a.b.c"), "a.b" to "a.b.c", "a.b.c" to "a.b") shouldBe true
            parentChild(listOf("a", "a.b"), "a.b" to "a", "a" to "a.b") shouldBe true
        }

        test("a grandchild, siblings and unrelated packages are not parent and child") {
            parentChild(listOf("a", "a.b.c"), "a" to "a.b.c", "a.b.c" to "a") shouldBe false
            parentChild(listOf("a.b", "a.c"), "a.b" to "a.c", "a.c" to "a.b") shouldBe false
            parentChild(listOf("a.b", "x.y"), "a.b" to "x.y", "x.y" to "a.b") shouldBe false
            parentChild(listOf("a.bc", "a.b"), "a.bc" to "a.b", "a.b" to "a.bc") shouldBe false
        }

        test("a parent with several direct children is parent and child while every edge touches the parent") {
            parentChild(
                listOf("a", "a.b", "a.c", "a.d"),
                "a" to "a.b", "a.b" to "a", "a.c" to "a", "a" to "a.d", "a.d" to "a"
            ) shouldBe true
        }

        test("an edge between two children makes it a real tangle again") {
            parentChild(
                listOf("a", "a.b", "a.c"),
                "a" to "a.b", "a.b" to "a", "a.c" to "a", "a" to "a.c", "a.b" to "a.c"
            ) shouldBe false
        }

        test("a chain of parent, child and grandchild has no hub that is the parent of all") {
            parentChild(
                listOf("a", "a.b", "a.b.c"),
                "a" to "a.b", "a.b" to "a", "a.b" to "a.b.c", "a.b.c" to "a.b"
            ) shouldBe false
        }

        test("members under one root that are not children of one hub are not parent and child") {
            parentChild(
                listOf("a.b", "a.c", "a.d"),
                "a.b" to "a.c", "a.c" to "a.d", "a.d" to "a.b"
            ) shouldBe false
        }
    }
    context("parent and child at class level") {
        val graph = aCodeGraph(
            listOf(
                aPackage(
                    "p",
                    listOf(
                        aClass("p.Outer"),
                        aClass("p.Outer\$Inner"),
                        aClass("p.Outer\$Inner\$Deep"),
                        aClass("p.Other")
                    )
                )
            )
        )

        test("without Nests edges every class is its own top-level class") {
            graph.outermostClassName("p.Outer\$Inner") shouldBe "p.Outer\$Inner"
            graph.outermostClassName("unknown.Name") shouldBe "unknown.Name"
        }

        test("the outermost class follows the Nests edges at any depth") {
            val nested = CodeGraph.Builder().let { builder ->
                val pkg = PackageNode("p")
                builder.addPackage(pkg)
                val nodes = listOf("p.Outer", "p.Outer\$Inner", "p.Outer\$Inner\$Deep", "p.Other")
                    .map { ClassNode(aClass(it)) }
                nodes.forEach { builder.addClass(pkg, it) }
                builder.nests(nodes[0], nodes[1]).nests(nodes[1], nodes[2])
                builder.build(JarInfo("t.jar", emptySet()))
            }

            nested.outermostClassName("p.Outer\$Inner\$Deep") shouldBe "p.Outer"
            nested.outermostClassName("p.Outer") shouldBe "p.Outer"
            TangleCalculator.sameTopLevelClass(listOf("p.Outer", "p.Outer\$Inner\$Deep"), nested) shouldBe true
            TangleCalculator.sameTopLevelClass(listOf("p.Outer", "p.Other"), nested) shouldBe false
        }
    }

    context("hubs") {
        test("hubs are the members in most cycles, with ca and ce, at most five") {
            val nodes = listOf("A", "B", "C", "D", "E", "F", "G")
            val edges = nodes.flatMapIndexed { i, from -> listOf(edge(from, nodes[(i + 1) % nodes.size])) } +
                edge("B", "A")
            val cycles = listOf(
                listOf("A", "B", "A"),
                listOf("A", "B", "C", "D", "E", "F", "G", "A")
            ) + List(3) { listOf("B", "C", "B") }
            val result = components(edges, cycles, stats = { Stats(it[0].code, it[0].code + 1, 0.5) })

            val hubs = result.single().hubs
            hubs.size shouldBe 5
            hubs.first().name shouldBe "B"
            hubs.first().inCycles shouldBe 5
            hubs.first().ca shouldBe 'B'.code
            hubs.first().ce shouldBe 'B'.code + 1
            hubs.map { it.name } shouldBe listOf("B", "C", "A", "D", "E")
        }

        test("members in equally many cycles are ordered by name") {
            val result = components(
                listOf(edge("A", "B"), edge("B", "A")),
                listOf(listOf("A", "B", "A"))
            )

            result.single().hubs.map { it.name } shouldBe listOf("A", "B")
        }
    }

    context("back edges") {
        test("a triangle is cut at the edge that closes it, with its class edges") {
            val result = components(listOf(edge("A", "B", 5), edge("B", "C", 5), edge("C", "A", 2)))

            result.single().backEdges shouldBe listOf(TangleBackEdge("C", "A", 2))
        }

        test("a mutual pair is cut where the stable package depends on the unstable one") {
            val stats = { name: String -> Stats(1, 1, if (name == "A") 0.2 else 0.8) }
            val result = components(listOf(edge("A", "B", 3), edge("B", "A", 3)), stats = stats)

            result.single().backEdges shouldBe listOf(TangleBackEdge("A", "B", 3))
        }

        test("edges against the instability direction come before the others, then fewer class edges") {
            // Two pairs inside one component: P<->Q (Q is the unstable one) and R<->S (no instability known).
            val stats = { name: String ->
                when (name) {
                    "P" -> Stats(0, 0, 0.1)
                    "Q" -> Stats(0, 0, 0.9)
                    else -> Stats(0, 0, Double.NaN)
                }
            }
            val edges = listOf(
                edge("P", "Q", 9),
                edge("Q", "P", 1),
                edge("R", "S", 1),
                edge("S", "R", 2),
                edge("Q", "R", 1),
                edge("S", "P", 1),
                edge("P", "R", 1),
                edge("R", "P", 1)
            )
            val result = components(edges, stats = stats).single()

            result.backEdges.first() shouldBe TangleBackEdge("P", "Q", 9)
        }

        test("at most ten back edges") {
            val nodes = (1..12).map { "N%02d".format(it) }
            val edges = nodes.flatMap { from -> nodes.filter { it != from }.map { edge(from, it) } }
            val result = components(edges).single()

            result.backEdges.size shouldBe 10
        }

        test("the total counts every back edge, also the ones beyond the ten listed") {
            val nodes = (1..12).map { "N%02d".format(it) }
            val edges = nodes.flatMap { from -> nodes.filter { it != from }.map { edge(from, it) } }
            val result = components(edges).single()

            // Any order of a complete graph has one back edge per pair of nodes: 12 * 11 / 2.
            result.backEdgeTotal shouldBe 66
        }

        test("the total equals the listed back edges when there are at most ten") {
            val result = components(listOf(edge("A", "B"), edge("B", "C"), edge("C", "A"))).single()

            result.backEdgeTotal shouldBe result.backEdges.size
        }

        test("the class dependencies count every back edge, also the ones beyond the ten listed") {
            val nodes = (1..12).map { "N%02d".format(it) }
            val edges = nodes.flatMap { from -> nodes.filter { it != from }.map { edge(from, it, 3) } }
            val result = components(edges).single()

            result.backEdgeClassDependencies shouldBe 66 * 3
        }

        test("in a class tangle, one class dependency per edge, the class dependencies equal the total") {
            val nodes = (1..12).map { "N%02d".format(it) }
            val edges = nodes.flatMap { from -> nodes.filter { it != from }.map { edge(from, it) } }
            val result = components(edges, level = CycleLevel.CLASS).single()

            result.backEdgeClassDependencies shouldBe result.backEdgeTotal
        }

        test("the same input gives the same back edges in any edge order") {
            val edges = listOf(
                edge("A", "B"),
                edge("B", "C"),
                edge("C", "A"),
                edge("C", "D"),
                edge("D", "B"),
                edge("D", "A")
            )

            components(edges.reversed()).single().backEdges shouldBe components(edges).single().backEdges
        }

        test("a dependency whose cut is not needed to break the cycles stays") {
            val edges = listOf(
                edge("A", "C"),
                edge("A", "D"),
                edge("B", "A"),
                edge("B", "C"),
                edge("C", "D"),
                edge("D", "B")
            )

            components(edges).single().backEdges shouldBe listOf(TangleBackEdge("D", "B", 1))
        }

        // The smallest such graph has five nodes, so the graphs below do not cover it: of the four dependencies that
        // point backwards, one is put back and closes the only other way of a second one.
        test("a dependency put back into the graph counts for the next ones") {
            val arcs = listOf("AD", "AE", "BA", "BE", "CB", "CE", "DC", "DE", "EB", "ED")
            val result = components(arcs.map { edge(it.take(1), it.drop(1)) }).single()

            result.backEdges.map { it.from + it.to } shouldBe listOf("DC", "EB", "ED")
        }

        // Every back edge of these graphs is listed: four nodes have at most six, below the limit of ten.
        context("over every strongly connected graph of three and four nodes") {
            val graphs = stronglyConnectedGraphs(3) + stronglyConnectedGraphs(4)

            test("there are 18 and 1606 of them") {
                graphs.groupingBy { arcs -> arcs.map { it.first }.distinct().size }.eachCount() shouldBe
                    mapOf(3 to 18, 4 to 1606)
            }

            listOf<Pair<String, (Int) -> Int>>(
                "equal" to { _ -> 1 },
                "different" to { index -> 1 + index * 7 % 5 }
            ).forEach { (name, references) ->
                test("with $name numbers of class dependencies the cut is acyclic and no arc can be left out of it") {
                    val failures = graphs.filterNot { arcs ->
                        val edges = arcs.mapIndexed { i, (from, to) -> edge(from, to, references(i)) }
                        val cut = components(edges).single().backEdges.map { it.from to it.to }.toSet()
                        val kept = arcs - cut
                        isAcyclic(kept) && cut.all { !isAcyclic(kept + it) }
                    }

                    failures.shouldBeEmpty()
                }
            }
        }
    }
})

/** The arcs of every strongly connected directed graph without self-loops on the first [size] letters. */
private fun stronglyConnectedGraphs(size: Int): List<List<Pair<String, String>>> {
    val nodes = ('A' until 'A' + size).map { it.toString() }
    val pairs = nodes.flatMap { from -> nodes.filter { it != from }.map { from to it } }
    return (0 until (1 shl pairs.size))
        .map { mask -> pairs.filterIndexed { i, _ -> mask and (1 shl i) != 0 } }
        .filter { arcs -> nodes.all { reachable(it, arcs).containsAll(nodes) } }
}

private fun reachable(start: String, arcs: List<Pair<String, String>>): Set<String> {
    val seen = mutableSetOf<String>()
    val open = mutableListOf(start)
    while (open.isNotEmpty()) {
        val node = open.removeLast()
        arcs.filter { it.first == node && seen.add(it.second) }.forEach { open.add(it.second) }
    }
    return seen
}

private fun isAcyclic(arcs: List<Pair<String, String>>): Boolean = arcs.none { it.first in reachable(it.second, arcs) }
