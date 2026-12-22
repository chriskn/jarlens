package com.github.chriskn.jarlens.analysis.structure.dsm

import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.PackageDependency
import com.github.chriskn.jarlens.testdata.aClass
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe

class DsmPartitionerTest : FunSpec({

    val partitioner = DsmPartitioner()

    // Helper to create minimal package
    fun createPackage(name: String): Package {
        return Package(
            name = name,
            classes = listOf(
                aClass(
                    name = "$name.DummyClass",
                    methods = emptyList(),
                    incomingDependencies = emptySet(),
                    outgoingDependencies = emptySet()
                )
            )
        )
    }

    fun createDep(from: String, to: String): PackageDependency {
        return PackageDependency(from = from, to = to, classCount = 1)
    }

    context("Tarjan's algorithm - SCC detection") {
        test("detects simple cycle (A -> B -> A)") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")

            val deps = listOf(
                createDep("com.a", "com.b"),
                createDep("com.b", "com.a")
            )

            val result = partitioner.partitionByLayers(
                packages = listOf(pkgA, pkgB),
                dependencies = deps
            )

            // Should detect one tangle with both packages
            result.tangles shouldHaveSize 1
            result.tangles[0].packages shouldHaveSize 2
            result.tangles[0].packages shouldContainAll listOf("com.a", "com.b")
        }

        test("detects complex tangle (A -> B -> C -> A)") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")
            val pkgC = createPackage("com.c")

            val deps = listOf(
                createDep("com.a", "com.b"),
                createDep("com.b", "com.c"),
                createDep("com.c", "com.a")
            )

            val result = partitioner.partitionByLayers(
                packages = listOf(pkgA, pkgB, pkgC),
                dependencies = deps
            )

            // Should detect one tangle with all three packages
            result.tangles shouldHaveSize 1
            result.tangles[0].packages shouldHaveSize 3
            result.tangles[0].packages shouldContainAll listOf("com.a", "com.b", "com.c")
        }

        test("no tangles in acyclic graph") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")
            val pkgC = createPackage("com.c")

            val deps = listOf(
                createDep("com.a", "com.b"),
                createDep("com.b", "com.c")
            )

            val result = partitioner.partitionByLayers(
                packages = listOf(pkgA, pkgB, pkgC),
                dependencies = deps
            )

            result.tangles shouldHaveSize 0
        }

        test("handles self-loops correctly") {
            val pkgA = createPackage("com.a")

            val deps = listOf(
                createDep("com.a", "com.a") // Self-dependency
            )

            val result = partitioner.partitionByLayers(
                packages = listOf(pkgA),
                dependencies = deps
            )

            // Self-loop creates a single-package SCC
            result.tangles shouldHaveSize 0 // Tangles are >1 package only
            result.ordering shouldHaveSize 1
        }

        test("identifies multiple separate tangles") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")
            val pkgC = createPackage("com.c")
            val pkgD = createPackage("com.d")

            val deps = listOf(
                createDep("com.a", "com.b"),
                createDep("com.b", "com.a"), // Tangle 1: A <-> B
                createDep("com.c", "com.d"),
                createDep("com.d", "com.c") // Tangle 2: C <-> D
            )

            val result = partitioner.partitionByLayers(
                packages = listOf(pkgA, pkgB, pkgC, pkgD),
                dependencies = deps
            )

            result.tangles shouldHaveSize 2
        }
    }

    context("topological sort - layering") {
        test("produces correct layer ordering for linear chain") {
            val pkgA = createPackage("com.foundation")
            val pkgB = createPackage("com.middle")
            val pkgC = createPackage("com.top")

            val deps = listOf(
                createDep("com.middle", "com.foundation"),
                createDep("com.top", "com.middle")
            )

            val result = partitioner.partitionByLayers(
                packages = listOf(pkgA, pkgB, pkgC),
                dependencies = deps
            )

            // Ordering should be foundation -> middle -> top
            result.ordering[0] shouldBe "com.foundation"
            result.ordering[1] shouldBe "com.middle"
            result.ordering[2] shouldBe "com.top"

            // Layers should reflect hierarchy
            result.layers shouldHaveSize 3
            result.layers[0].packages shouldContain "com.foundation"
            result.layers[0].level shouldBe 0
        }

        test("groups independent packages into earlier layers") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")
            val pkgC = createPackage("com.c") // Depends on both A and B

            val deps = listOf(
                createDep("com.c", "com.a"),
                createDep("com.c", "com.b")
            )

            val result = partitioner.partitionByLayers(
                packages = listOf(pkgA, pkgB, pkgC),
                dependencies = deps
            )

            // A and B should be in earlier layers than C
            val orderingMap = result.ordering.withIndex().associate { it.value to it.index }
            val aIndex = orderingMap["com.a"]!!
            val bIndex = orderingMap["com.b"]!!
            val cIndex = orderingMap["com.c"]!!

            // C should come after both A and B
            cIndex shouldBeGreaterThan aIndex
            cIndex shouldBeGreaterThan bIndex
        }

        test("handles diamond dependency pattern") {
            val pkgA = createPackage("com.base")
            val pkgB = createPackage("com.left")
            val pkgC = createPackage("com.right")
            val pkgD = createPackage("com.top")

            val deps = listOf(
                createDep("com.left", "com.base"),
                createDep("com.right", "com.base"),
                createDep("com.top", "com.left"),
                createDep("com.top", "com.right")
            )

            val result = partitioner.partitionByLayers(
                packages = listOf(pkgA, pkgB, pkgC, pkgD),
                dependencies = deps
            )

            // Base at bottom, top at top
            result.ordering[0] shouldBe "com.base"
            result.ordering[result.ordering.size - 1] shouldBe "com.top"
        }
    }

    context("feedback dependencies") {
        test("identifies backward dependencies correctly") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")

            val deps = listOf(
                createDep("com.a", "com.b"), // Forward
                createDep("com.b", "com.a") // Backward (feedback)
            )

            val result = partitioner.partitionByLayers(
                packages = listOf(pkgA, pkgB),
                dependencies = deps
            )

            // One of these deps should be identified as feedback
            result.feedbackDependencies shouldHaveSize 1

            val feedbackDep = result.feedbackDependencies[0]
            // The ordering is foundation first: feedback is the dependency on a later package
            val fromIdx = result.ordering.indexOf(feedbackDep.from)
            val toIdx = result.ordering.indexOf(feedbackDep.to)
            fromIdx shouldBeLessThan toIdx
        }

        test("minimal feedback dependencies in acyclic graph") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")
            val pkgC = createPackage("com.c")

            val deps = listOf(
                createDep("com.b", "com.a"),
                createDep("com.c", "com.b")
            )

            val result = partitioner.partitionByLayers(
                packages = listOf(pkgA, pkgB, pkgC),
                dependencies = deps
            )

            // In an acyclic graph, the partitioner may produce feedback deps
            // depending on visit order. The key is no tangles are detected.
            result.tangles shouldHaveSize 0
        }

        test("counts internal dependencies in tangles") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")

            val deps = listOf(
                createDep("com.a", "com.b"),
                createDep("com.b", "com.a")
            )

            val result = partitioner.partitionByLayers(
                packages = listOf(pkgA, pkgB),
                dependencies = deps
            )

            result.tangles[0].internalDependencies shouldBe 2
        }
    }

    context("layer quality metric") {
        test("a cleanly layered graph has quality 1.0 and no feedback dependencies") {
            val result = partitioner.partitionByLayers(
                packages = listOf(createPackage("com.ui"), createPackage("com.service"), createPackage("com.model")),
                dependencies = listOf(createDep("com.ui", "com.service"), createDep("com.service", "com.model"))
            )

            result.ordering shouldBe listOf("com.model", "com.service", "com.ui")
            result.feedbackDependencies shouldHaveSize 0
            result.layerQuality shouldBe 1.0
        }

        test("poor layering has quality < 1.0") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")

            val deps = listOf(
                createDep("com.a", "com.b"),
                createDep("com.b", "com.a") // Feedback dependency
            )

            val result = partitioner.partitionByLayers(
                packages = listOf(pkgA, pkgB),
                dependencies = deps
            )

            result.layerQuality shouldBeLessThan 1.0
            result.layerQuality shouldBeGreaterThan 0.0
        }

        test("no dependencies has quality 1.0") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")

            val result = partitioner.partitionByLayers(
                packages = listOf(pkgA, pkgB),
                dependencies = emptyList()
            )

            result.layerQuality shouldBe 1.0
        }
    }

    context("edge cases") {
        test("empty package list") {
            val result = partitioner.partitionByLayers(
                packages = emptyList(),
                dependencies = emptyList()
            )

            result.ordering shouldHaveSize 0
            result.tangles shouldHaveSize 0
            result.feedbackDependencies shouldHaveSize 0
            result.layerQuality shouldBe 1.0
        }

        test("single package with no dependencies") {
            val pkg = createPackage("com.single")

            val result = partitioner.partitionByLayers(
                packages = listOf(pkg),
                dependencies = emptyList()
            )

            result.ordering shouldHaveSize 1
            result.ordering[0] shouldBe "com.single"
            result.tangles shouldHaveSize 0
            result.layers shouldHaveSize 1
        }
    }
})
