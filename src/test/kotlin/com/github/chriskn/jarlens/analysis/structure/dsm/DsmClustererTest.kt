package com.github.chriskn.jarlens.analysis.structure.dsm

import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.PackageDependency
import com.github.chriskn.jarlens.testdata.aClass
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class DsmClustererTest : FunSpec({

    val clusterer = DsmClusterer()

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

    context("prefix extraction") {
        test("extracts prefix from multi-level package") {
            val pkg1 = createPackage("com.github.chriskn.jarlens.export.dto")
            val pkg2 = createPackage("com.github.chriskn.jarlens.export.dsm")

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg1, pkg2),
                dependencies = emptyList()
            )

            // Both should be grouped under "com.github.chriskn.jarlens.export"
            result.clusters shouldHaveSize 1
            result.clusters[0].name shouldBe "com.github.chriskn.jarlens.export"
            result.clusters[0].packages shouldContainAll listOf(
                "com.github.chriskn.jarlens.export.dto",
                "com.github.chriskn.jarlens.export.dsm"
            )
        }

        test("handles two-level package names") {
            val pkg = createPackage("com.example")

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg),
                dependencies = emptyList()
            )

            // Two-level packages use full name as prefix
            result.clusters shouldHaveSize 1
            result.clusters[0].name shouldBe "com.example"
        }

        test("handles single-level package names") {
            val pkg = createPackage("example")

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg),
                dependencies = emptyList()
            )

            result.clusters shouldHaveSize 1
            result.clusters[0].name shouldBe "example"
        }
    }

    context("package grouping") {
        test("groups packages by common prefix") {
            val pkg1 = createPackage("com.github.chriskn.jarlens.model")
            val pkg2 = createPackage("com.github.chriskn.jarlens.parser")
            val pkg3 = createPackage("com.github.chriskn.jarlens.export")

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg1, pkg2, pkg3),
                dependencies = emptyList()
            )

            // All should be in one cluster "com.github.chriskn.jarlens"
            result.clusters shouldHaveSize 1
            result.clusters[0].name shouldBe "com.github.chriskn.jarlens"
            result.clusters[0].packages shouldHaveSize 3
        }

        test("creates separate clusters for different prefixes") {
            val pkg1 = createPackage("com.github.chriskn.jarlens.export")
            val pkg2 = createPackage("org.example.service")

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg1, pkg2),
                dependencies = emptyList()
            )

            // Two different top-level prefixes
            result.clusters shouldHaveSize 2
        }

        test("alphabetical cluster ordering") {
            val pkg1 = createPackage("org.zebra.service")
            val pkg2 = createPackage("com.alpha.model")

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg1, pkg2),
                dependencies = emptyList()
            )

            // Clusters ordered alphabetically
            result.clusters[0].name shouldBe "com.alpha"
            result.clusters[1].name shouldBe "org.zebra"
        }

        test("alphabetical package ordering within clusters") {
            val pkg1 = createPackage("com.example.zebra")
            val pkg2 = createPackage("com.example.alpha")

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg1, pkg2),
                dependencies = emptyList()
            )

            // Packages within cluster ordered alphabetically
            result.ordering[0] shouldBe "com.example.alpha"
            result.ordering[1] shouldBe "com.example.zebra"
        }
    }

    context("modularity calculation") {
        test("perfect modularity (all intra-cluster deps)") {
            val pkg1 = createPackage("com.module1.a")
            val pkg2 = createPackage("com.module1.b")

            val deps = listOf(
                createDep("com.module1.a", "com.module1.b")
            )

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg1, pkg2),
                dependencies = deps
            )

            // All deps are within same cluster
            result.modularity shouldBe 1.0
        }

        test("poor modularity (all inter-cluster deps)") {
            val pkg1 = createPackage("com.module1.service")
            val pkg2 = createPackage("org.module2.service")

            val deps = listOf(
                createDep("com.module1.service", "org.module2.service")
            )

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg1, pkg2),
                dependencies = deps
            )

            // All deps are between different clusters
            result.modularity shouldBe 0.0
        }

        test("mixed modularity") {
            val pkg1 = createPackage("com.module.a")
            val pkg2 = createPackage("com.module.b")
            val pkg3 = createPackage("org.other.service")

            val deps = listOf(
                createDep("com.module.a", "com.module.b"), // Intra-cluster
                createDep("com.module.a", "org.other.service") // Inter-cluster
            )

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg1, pkg2, pkg3),
                dependencies = deps
            )

            // 1 out of 2 deps is intra-cluster
            result.modularity shouldBe 0.5
        }

        test("no dependencies has modularity 1.0") {
            val pkg1 = createPackage("com.a")
            val pkg2 = createPackage("com.b")

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg1, pkg2),
                dependencies = emptyList()
            )

            result.modularity shouldBe 1.0
        }
    }

    context("nested package handling") {
        test("correctly groups nested packages") {
            val pkg1 = createPackage("com.github.chriskn.jarlens.export.dto")
            val pkg2 = createPackage("com.github.chriskn.jarlens.export.dsm")
            val pkg3 = createPackage("com.github.chriskn.jarlens.model")

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg1, pkg2, pkg3),
                dependencies = emptyList()
            )

            // Should create two clusters:
            // 1. com.github.chriskn.jarlens.export (containing dto and dsm)
            // 2. com.github.chriskn.jarlens (containing model)
            result.clusters shouldHaveSize 2

            val exportCluster = result.clusters.find { it.name == "com.github.chriskn.jarlens.export" }
            exportCluster shouldNotBe null
            exportCluster!!.packages shouldContainAll listOf(
                "com.github.chriskn.jarlens.export.dto",
                "com.github.chriskn.jarlens.export.dsm"
            )
        }

        test("handles deeply nested packages") {
            val pkg1 = createPackage("com.example.module.feature.service.impl")
            val pkg2 = createPackage("com.example.module.feature.service.api")

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg1, pkg2),
                dependencies = emptyList()
            )

            // Should cluster at "com.example.module.feature.service"
            result.clusters shouldHaveSize 1
            result.clusters[0].name shouldBe "com.example.module.feature.service"
        }
    }

    context("edge cases") {
        test("empty package list") {
            val result = clusterer.clusterByModularity(
                packages = emptyList(),
                dependencies = emptyList()
            )

            result.ordering shouldHaveSize 0
            result.clusters shouldHaveSize 0
            result.modularity shouldBe 1.0
        }

        test("single package") {
            val pkg = createPackage("com.single")

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg),
                dependencies = emptyList()
            )

            result.ordering shouldHaveSize 1
            result.clusters shouldHaveSize 1
            result.clusters[0].packages shouldHaveSize 1
        }

        test("calculates modularity correctly with multiple clusters") {
            val pkg1 = createPackage("com.a.service")
            val pkg2 = createPackage("com.a.repository")
            val pkg3 = createPackage("com.b.controller")
            val pkg4 = createPackage("com.b.dto")

            val deps = listOf(
                createDep("com.a.service", "com.a.repository"), // Intra-cluster A
                createDep("com.b.controller", "com.b.dto"), // Intra-cluster B
                createDep("com.a.service", "com.b.dto") // Inter-cluster
            )

            val result = clusterer.clusterByModularity(
                packages = listOf(pkg1, pkg2, pkg3, pkg4),
                dependencies = deps
            )

            // 2 out of 3 deps are intra-cluster
            result.modularity shouldBeGreaterThan 0.6
            result.modularity shouldBeLessThan 0.7
        }
    }
})
