package com.github.chriskn.jarlens.export.html.dsm

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.PackageDependency
import com.github.chriskn.jarlens.model.code.PackageLevelMetrics
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.aPackageDependency
import com.github.chriskn.jarlens.testdata.aPackageLevelMetrics
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class DsmAnalysisTest : FunSpec({

    // Helper to create minimal package
    fun createPackage(name: String): Package {
        return aPackage(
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
        return aPackageDependency(from = from, to = to, classCount = 1)
    }

    fun createMetrics(
        ca: Int = 0,
        ce: Int = 0
    ): PackageLevelMetrics {
        val total = ca + ce
        val internalDeps = 0
        val numClasses = 1
        return aPackageLevelMetrics(
            afferentCoupling = ca,
            efferentCoupling = ce,
            instability = if (total > 0) ce.toDouble() / total else 0.0,
            internalDependencies = internalDeps,
            relationalCohesion = (internalDeps + 1).toDouble() / numClasses,
            abstractness = 0.0,
            distance = 0.0
        )
    }

    fun createAnalysisResult(
        packages: List<Package>,
        dependencies: List<PackageDependency>,
        metrics: Map<String, PackageLevelMetrics> = emptyMap()
    ): AnalysisResult.Success {
        return anAnalysisResult(
            packages = packages,
            packageDependencies = dependencies,
            cycles = emptyList(),
            classCycles = emptyList(),
            packageMetrics = metrics
        )
    }

    context("buildDsmAnalysis - all orderings generated") {
        test("generates all three orderings") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")
            val pkgC = createPackage("com.c")

            val deps = listOf(
                createDep("com.b", "com.a"),
                createDep("com.c", "com.b")
            )

            val result = createAnalysisResult(
                packages = listOf(pkgA, pkgB, pkgC),
                dependencies = deps
            )

            val analysis = buildDsmAnalysis(result)

            analysis.alphabetical shouldNotBe null
            analysis.layered shouldNotBe null
            analysis.clustered shouldNotBe null
            analysis.partitionResult shouldNotBe null
            analysis.clusterResult shouldNotBe null
        }

        test("alphabetical ordering is sorted") {
            val pkgC = createPackage("com.c")
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")

            val result = createAnalysisResult(
                packages = listOf(pkgC, pkgA, pkgB), // Unsorted input
                dependencies = emptyList()
            )

            val analysis = buildDsmAnalysis(result)

            // Alphabetical DSM should be A, B, C
            analysis.alphabetical.elements[0].id shouldBe "com.a"
            analysis.alphabetical.elements[1].id shouldBe "com.b"
            analysis.alphabetical.elements[2].id shouldBe "com.c"
        }

        test("layered ordering respects dependencies") {
            val pkgA = createPackage("com.foundation")
            val pkgB = createPackage("com.middle")
            val pkgC = createPackage("com.top")

            val deps = listOf(
                createDep("com.middle", "com.foundation"),
                createDep("com.top", "com.middle")
            )

            val result = createAnalysisResult(
                packages = listOf(pkgA, pkgB, pkgC),
                dependencies = deps
            )

            val analysis = buildDsmAnalysis(result)

            // Layered should put foundation first
            analysis.layered.elements[0].id shouldBe "com.foundation"
        }

        test("clustered ordering groups by prefix") {
            val pkg1 = createPackage("com.module1.service")
            val pkg2 = createPackage("com.module1.repository")
            val pkg3 = createPackage("com.module2.controller")

            val result = createAnalysisResult(
                packages = listOf(pkg3, pkg1, pkg2), // Unsorted
                dependencies = emptyList()
            )

            val analysis = buildDsmAnalysis(result)

            // Clustered should group module1 packages together
            val ordering = analysis.clustered.elements.map { it.id }

            // module1 packages should be adjacent
            val module1Indices = listOf(
                ordering.indexOf("com.module1.service"),
                ordering.indexOf("com.module1.repository")
            ).sorted()

            // They should be consecutive (differ by 1)
            (module1Indices[1] - module1Indices[0]) shouldBe 1
        }
    }

    context("buildDsmAnalysis - cycle identification") {
        test("identifies cycle dependencies from tangles") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")

            val deps = listOf(
                createDep("com.a", "com.b"),
                createDep("com.b", "com.a")
            )

            val result = createAnalysisResult(
                packages = listOf(pkgA, pkgB),
                dependencies = deps
            )

            val analysis = buildDsmAnalysis(result)

            // Should detect the tangle
            analysis.partitionResult.tangles shouldHaveSize 1
            analysis.partitionResult.tangles[0].packages shouldContain "com.a"
            analysis.partitionResult.tangles[0].packages shouldContain "com.b"

            // Cycle dependencies should be marked in all DSMs
            // In alphabetical: A -> B is forward, B -> A is cycle
            val alphabeticalCell = analysis.alphabetical.matrix[1][0] // B -> A (backward)
            alphabeticalCell.type shouldBe CellType.CYCLE
        }

        test("no cycles in acyclic graph") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")

            val deps = listOf(
                createDep("com.a", "com.b") // Only forward
            )

            val result = createAnalysisResult(
                packages = listOf(pkgA, pkgB),
                dependencies = deps
            )

            val analysis = buildDsmAnalysis(result)

            analysis.partitionResult.tangles shouldHaveSize 0
        }

        test("identifies multiple tangles") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")
            val pkgC = createPackage("com.c")
            val pkgD = createPackage("com.d")

            val deps = listOf(
                createDep("com.a", "com.b"),
                createDep("com.b", "com.a"), // Tangle 1
                createDep("com.c", "com.d"),
                createDep("com.d", "com.c") // Tangle 2
            )

            val result = createAnalysisResult(
                packages = listOf(pkgA, pkgB, pkgC, pkgD),
                dependencies = deps
            )

            val analysis = buildDsmAnalysis(result)

            analysis.partitionResult.tangles shouldHaveSize 2
        }
    }

    context("buildDsmAnalysis - same data, different orderings") {
        test("different orderings produce different matrices") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")
            val pkgC = createPackage("com.c")

            val deps = listOf(
                createDep("com.b", "com.a"),
                createDep("com.c", "com.b")
            )

            val result = createAnalysisResult(
                packages = listOf(pkgA, pkgB, pkgC),
                dependencies = deps
            )

            val analysis = buildDsmAnalysis(result)

            // Alphabetical: A, B, C
            val alphOrdering = analysis.alphabetical.elements.map { it.id }
            alphOrdering shouldBe listOf("com.a", "com.b", "com.c")

            // Layered: Should be A, B, C (A is foundation)
            val layeredOrdering = analysis.layered.elements.map { it.id }
            layeredOrdering[0] shouldBe "com.a"

            // All should have same size but potentially different orders
            analysis.alphabetical.elements shouldHaveSize 3
            analysis.layered.elements shouldHaveSize 3
            analysis.clustered.elements shouldHaveSize 3
        }

        test("cell types change based on ordering") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")

            val deps = listOf(
                createDep("com.b", "com.a") // B depends on A
            )

            val result = createAnalysisResult(
                packages = listOf(pkgA, pkgB),
                dependencies = deps
            )

            val analysis = buildDsmAnalysis(result)

            // In alphabetical (A, B), B->A is backward (below diagonal)
            val alphCell = analysis.alphabetical.matrix[1][0]
            alphCell.type shouldBe CellType.BACKWARD

            // In layered (A, B), B->A should still be backward since A is foundation
            val layeredCell = analysis.layered.matrix[1][0]
            layeredCell.type shouldBe CellType.BACKWARD
        }
    }

    context("buildDsmAnalysis - metrics integration") {
        test("includes package metrics in all orderings") {
            val pkgA = createPackage("com.a")
            val pkgB = createPackage("com.b")

            val metrics = mapOf(
                "com.a" to createMetrics(ca = 1, ce = 2),
                "com.b" to createMetrics(ca = 3, ce = 1)
            )

            val result = createAnalysisResult(
                packages = listOf(pkgA, pkgB),
                dependencies = emptyList(),
                metrics = metrics
            )

            val analysis = buildDsmAnalysis(result)

            // Check metrics in alphabetical DSM
            val elemA = analysis.alphabetical.elements.find { it.id == "com.a" }!!
            elemA.metrics shouldNotBe null
            elemA.metrics!!.ca shouldBe 1
            elemA.metrics.ce shouldBe 2

            // Check metrics in layered DSM
            val elemB = analysis.layered.elements.find { it.id == "com.b" }!!
            elemB.metrics shouldNotBe null
            elemB.metrics!!.ca shouldBe 3
            elemB.metrics.ce shouldBe 1
        }
    }

    context("buildDsmAnalysis - partition and cluster results") {
        test("partition result contains layer information") {
            val pkgA = createPackage("com.foundation")
            val pkgB = createPackage("com.top")

            val deps = listOf(
                createDep("com.top", "com.foundation")
            )

            val result = createAnalysisResult(
                packages = listOf(pkgA, pkgB),
                dependencies = deps
            )

            val analysis = buildDsmAnalysis(result)

            analysis.partitionResult.layers shouldHaveSize 2
            // Layer quality should be >= 0.0 (depends on topological sort)
            analysis.partitionResult.layerQuality shouldBeGreaterThan -0.1
        }

        test("cluster result contains modularity information") {
            val pkg1 = createPackage("com.module.a")
            val pkg2 = createPackage("com.module.b")

            val deps = listOf(
                createDep("com.module.a", "com.module.b")
            )

            val result = createAnalysisResult(
                packages = listOf(pkg1, pkg2),
                dependencies = deps
            )

            val analysis = buildDsmAnalysis(result)

            analysis.clusterResult.clusters shouldHaveSize 1
            analysis.clusterResult.modularity shouldBe 1.0 // Perfect modularity
        }
    }
})
