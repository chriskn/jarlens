package com.github.chriskn.jarlens.analysis.structure

import com.github.chriskn.jarlens.model.code.PackageDependency
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class CycleDetectorTest : FunSpec({
    val detector = CycleDetector()

    // Helper to create PackageDependency
    fun dep(from: String, to: String) = PackageDependency(from, to, 1)

    context("empty/trivial cases") {
        test("empty dependency list returns no cycles") {
            val cycles = detector.detectCycles(emptyList())
            cycles shouldBe emptyList()
        }

        test("single dependency with no cycle") {
            val deps = listOf(dep("A", "B"))
            val cycles = detector.detectCycles(deps)
            cycles shouldBe emptyList()
        }

        test("linear chain has no cycles") {
            val deps = listOf(
                dep("A", "B"),
                dep("B", "C"),
                dep("C", "D")
            )
            val cycles = detector.detectCycles(deps)
            cycles shouldBe emptyList()
        }
    }

    context("simple cycles") {
        test("detects simple two-node cycle") {
            val deps = listOf(
                dep("A", "B"),
                dep("B", "A")
            )
            val cycles = detector.detectCycles(deps)

            cycles.size shouldBe 1
            val cycle = cycles.first()
            // Cycle should contain A and B and loop back
            cycle.first() shouldBe cycle.last() // Forms a loop
            cycle.dropLast(1).toSet() shouldBe setOf("A", "B")
        }

        test("closes a rotated cycle with its own first node (B3)") {
            // Z is visited first, so the raw DFS path starts at Z and must be rotated to start at A
            val cycles = detector.detectCycles(listOf(dep("Z", "A"), dep("A", "Z")))

            cycles shouldBe listOf(listOf("A", "Z", "A"))
        }

        test("detects self-referential cycle") {
            val deps = listOf(dep("A", "A"))
            val cycles = detector.detectCycles(deps)

            cycles.size shouldBe 1
            val cycle = cycles.first()
            cycle.first() shouldBe "A"
            cycle.last() shouldBe "A"
            cycle.size shouldBe 2 // [A, A]
        }

        test("detects three-node cycle") {
            val deps = listOf(
                dep("A", "B"),
                dep("B", "C"),
                dep("C", "A")
            )
            val cycles = detector.detectCycles(deps)

            cycles.size shouldBe 1
            val cycle = cycles.first()
            cycle.first() shouldBe cycle.last() // Forms a loop
            cycle.dropLast(1).toSet() shouldBe setOf("A", "B", "C")
        }
    }

    context("complex graphs") {
        test("detects cycle in larger graph") {
            val deps = listOf(
                dep("A", "B"),
                dep("B", "C"),
                dep("C", "D"),
                dep("D", "B"), // Cycle: B -> C -> D -> B
                dep("D", "E")
            )
            val cycles = detector.detectCycles(deps)

            cycles.size shouldBe 1
            val cycle = cycles.first()
            cycle.first() shouldBe cycle.last()
            // Cycle should contain B, C, D
            cycle.dropLast(1).toSet() shouldBe setOf("B", "C", "D")
        }

        test("detects multiple independent cycles") {
            val deps = listOf(
                // First cycle: A -> B -> A
                dep("A", "B"),
                dep("B", "A"),
                // Second cycle: C -> D -> C
                dep("C", "D"),
                dep("D", "C")
            )
            val cycles = detector.detectCycles(deps)

            cycles.size shouldBe 2
            // Each cycle should have its nodes
            val allNodes = cycles.flatMap { it.dropLast(1) }.toSet()
            allNodes shouldContainExactlyInAnyOrder listOf("A", "B", "C", "D")
        }

        test("handles graph with shared nodes between cycles") {
            val deps = listOf(
                dep("A", "B"),
                dep("B", "C"),
                dep("C", "A"), // First cycle: A -> B -> C -> A
                dep("B", "D"),
                dep("D", "B") // Second cycle: B -> D -> B
            )
            val cycles = detector.detectCycles(deps)

            // Should detect both cycles
            cycles.size shouldBe 2

            // One cycle should contain A, B, C
            val largeCycle = cycles.find { it.dropLast(1).toSet().contains("A") }
            largeCycle shouldNotBe null
            largeCycle!!.dropLast(1).toSet() shouldBe setOf("A", "B", "C")

            // Another cycle should contain B, D
            val smallCycle = cycles.find { it.dropLast(1).toSet() == setOf("B", "D") }
            smallCycle shouldNotBe null
        }
    }

    context("completeness and determinism (B2)") {
        test("finds a cycle that runs through an already finished node") {
            // DFS from 1 visits 1 -> 2 -> 3 -> 1 first; the cycle 1 -> 3 -> 1 goes through finished node 3
            val deps = listOf(
                dep("1", "2"),
                dep("1", "3"),
                dep("2", "3"),
                dep("3", "1")
            )

            detector.detectCycles(deps) shouldContainExactlyInAnyOrder listOf(
                listOf("1", "2", "3", "1"),
                listOf("1", "3", "1")
            )
        }

        test("result does not depend on input order") {
            val deps = listOf(
                dep("A", "B"),
                dep("B", "C"),
                dep("C", "A"),
                dep("C", "D"),
                dep("D", "B"),
                dep("B", "A")
            )

            detector.detectCycles(deps.reversed()) shouldBe detector.detectCycles(deps)
            detector.detectCycles(deps.shuffled(kotlin.random.Random(42))) shouldBe detector.detectCycles(deps)
        }

        test("every edge inside a tangle appears in at least one reported cycle") {
            val deps = listOf(
                dep("A", "B"),
                dep("B", "C"),
                dep("C", "A"),
                dep("B", "A"),
                dep("C", "B"),
                dep("A", "D"),
                dep("D", "C"),
                dep("D", "E")
            )
            val coveredEdges = detector.detectCycles(deps)
                .flatMap { cycle -> cycle.zipWithNext() }
                .toSet()

            // D -> E leaves the tangle {A, B, C, D}; every other edge is cyclic
            val cyclicEdges = deps.map { it.from to it.to }.filter { it != ("D" to "E") }
            cyclicEdges.forEach { edge -> (edge in coveredEdges) shouldBe true }
        }
    }

    context("edge cases") {
        test("handles package with no outgoing edges") {
            val deps = listOf(
                dep("A", "B"),
                dep("B", "C"),
                dep("C", "B") // Cycle: B -> C -> B, A has no outgoing after B
            )
            val cycles = detector.detectCycles(deps)

            cycles.size shouldBe 1
            val cycle = cycles.first()
            cycle.dropLast(1).toSet() shouldBe setOf("B", "C")
        }

        test("handles disconnected components") {
            val deps = listOf(
                // Component 1: No cycle
                dep("A", "B"),
                dep("B", "C"),
                // Component 2: Has cycle
                dep("X", "Y"),
                dep("Y", "Z"),
                dep("Z", "X")
            )
            val cycles = detector.detectCycles(deps)

            cycles.size shouldBe 1
            val cycle = cycles.first()
            cycle.dropLast(1).toSet() shouldBe setOf("X", "Y", "Z")
        }

        test("handles diamond graph with no cycles") {
            val deps = listOf(
                dep("A", "B"),
                dep("A", "C"),
                dep("B", "D"),
                dep("C", "D")
            )
            val cycles = detector.detectCycles(deps)

            cycles shouldBe emptyList()
        }
    }
})
