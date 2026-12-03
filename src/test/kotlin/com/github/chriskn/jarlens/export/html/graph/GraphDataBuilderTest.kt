package com.github.chriskn.jarlens.export.html.graph

import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe

class GraphDataBuilderTest : FunSpec({

    context("a graph with more than 1000 edges is limited") {
        val bigClasses = (1..25).map { c ->
            aClass(
                "big.C$c",
                outgoingDependencies = (1..45).map { aDependency("big.C$c", "ext.X$c-$it") }.toSet()
            )
        }
        val result = anAnalysisResult(packages = listOf(aPackage("big", bigClasses), aPackage("small", emptyList())))
        val graph = buildUnifiedHierarchicalGraph(result)

        test("the metadata names the original sizes") {
            val metadata = checkNotNull(graph.metadata)
            metadata.isLimited shouldBe true
            metadata.originalEdgeCount shouldBe 25 * 45
            metadata.limitReason!! shouldBe
                "Graph limited to ~${graph.nodes.size} most coupled nodes (2 packages, max 20 classes per package) " +
                "for performance. Original: ${result.packages.size + 25} nodes, ${25 * 45} edges."
        }

        test("a package keeps at most 20 classes") {
            graph.nodes.filter { it.level == 1 } shouldHaveSize 20
        }
    }

    test("a small graph is not limited and keeps every class") {
        val result = anAnalysisResult(
            packages = listOf(
                aPackage(
                    "p",
                    listOf(aClass("p.A", outgoingDependencies = setOf(aDependency("p.A", "p.B"))), aClass("p.B"))
                )
            )
        )
        val graph = buildUnifiedHierarchicalGraph(result)

        graph.metadata shouldBe null
        graph.nodes.filter { it.level == 1 } shouldHaveSize 2
    }
})
