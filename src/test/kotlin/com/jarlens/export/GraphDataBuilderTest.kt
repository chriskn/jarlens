package com.jarlens.export

import com.jarlens.model.Class
import com.jarlens.model.Dependency
import com.jarlens.model.DependencyType
import com.jarlens.model.Package
import com.jarlens.testdata.aClass
import com.jarlens.testdata.aCodeGraph
import com.jarlens.testdata.aDependency
import com.jarlens.testdata.aPackage
import com.jarlens.testdata.aPackageDependency
import com.jarlens.testdata.anAnalysisResult
import com.jarlens.testdata.buildClassLevelGraph
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain

class GraphDataBuilderTest : FunSpec({

    // Test helper functions
    fun createTestPackage(
        name: String,
        classes: List<Class>
    ): Package {
        return aPackage(name, classes)
    }

    fun createTestClass(
        name: String,
        incomingDeps: Set<Dependency> = emptySet(),
        outgoingDeps: Set<Dependency> = emptySet()
    ): Class {
        return aClass(
            name = name,
            methods = emptyList(),
            incomingDependencies = incomingDeps,
            outgoingDependencies = outgoingDeps
        )
    }

    context("package-level graph - nodes") {
        test("package graph includes all packages as nodes") {
            val pkg1 = createTestPackage(
                "com.example.a",
                listOf(
                    createTestClass("com.example.a.ClassA")
                )
            )
            val pkg2 = createTestPackage(
                "com.example.b",
                listOf(
                    createTestClass("com.example.b.ClassB")
                )
            )
            val result = anAnalysisResult(
                packages = listOf(pkg1, pkg2),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val graph = buildPackageLevelGraph(result)

            graph.nodes.size shouldBe 2
            graph.nodes.map { it.id }.toSet() shouldBe setOf("com.example.a", "com.example.b")
        }

        test("nodes have correct labels (full package names)") {
            val pkg = createTestPackage(
                "com.example.service",
                listOf(
                    createTestClass("com.example.service.ClassA")
                )
            )
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val graph = buildPackageLevelGraph(result)

            graph.nodes.first().label shouldBe "com.example.service"
        }

        test("nodes have coupling value for filtering") {
            val cls1 = createTestClass(
                "com.example.a.ClassA",
                incomingDeps = setOf(
                    aDependency("com.example.b.ClassB", "com.example.a.ClassA", DependencyType.DEPENDENCY)
                ),
                outgoingDeps = setOf(
                    aDependency("com.example.a.ClassA", "com.example.c.ClassC", DependencyType.DEPENDENCY)
                )
            )
            val pkg = createTestPackage("com.example.a", listOf(cls1))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val graph = buildPackageLevelGraph(result)

            // Ca=1 (incoming from b.ClassB), Ce=1 (outgoing to c.ClassC)
            graph.nodes.first().coupling shouldBe 2
        }

        test("top 5 most coupled packages have distinct color") {
            val packages = (1..10).map { i ->
                val cls = createTestClass(
                    "com.example.pkg$i.Class$i",
                    incomingDeps = (1..i).map { j ->
                        aDependency(
                            "com.example.other$j.Class$j",
                            "com.example.pkg$i.Class$i",
                            DependencyType.DEPENDENCY
                        )
                    }.toSet()
                )
                createTestPackage("com.example.pkg$i", listOf(cls))
            }
            val result = anAnalysisResult(
                packages = packages,
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val graph = buildPackageLevelGraph(result)

            // Top 5 by coupling: pkg10 (10), pkg9 (9), pkg8 (8), pkg7 (7), pkg6 (6)
            val topCoupledNodes = graph.nodes.filter { it.color == "#ff6b6b" }
            topCoupledNodes.size shouldBe 5
            topCoupledNodes.map { it.coupling }.sorted() shouldBe listOf(6, 7, 8, 9, 10)
        }

        test("top 5 most coupled packages have larger size") {
            val packages = (1..10).map { i ->
                val cls = createTestClass(
                    "com.example.pkg$i.Class$i",
                    incomingDeps = (1..i).map { j ->
                        aDependency(
                            "com.example.other$j.Class$j",
                            "com.example.pkg$i.Class$i",
                            DependencyType.DEPENDENCY
                        )
                    }.toSet()
                )
                createTestPackage("com.example.pkg$i", listOf(cls))
            }
            val result = anAnalysisResult(
                packages = packages,
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val graph = buildPackageLevelGraph(result)

            val topCoupledNodes = graph.nodes.filter { it.size == 30 }
            topCoupledNodes.size shouldBe 5
        }

        test("packages outside top 5 have default color") {
            val packages = (1..10).map { i ->
                val cls = createTestClass(
                    "com.example.pkg$i.Class$i",
                    incomingDeps = (1..i).map { j ->
                        aDependency(
                            "com.example.other$j.Class$j",
                            "com.example.pkg$i.Class$i",
                            DependencyType.DEPENDENCY
                        )
                    }.toSet()
                )
                createTestPackage("com.example.pkg$i", listOf(cls))
            }
            val result = anAnalysisResult(
                packages = packages,
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val graph = buildPackageLevelGraph(result)

            val nonTopCoupledNodes = graph.nodes.filter { it.color == null }
            nonTopCoupledNodes.size shouldBe 5
            nonTopCoupledNodes.all { it.size == 20 } shouldBe true
        }

        test("nodes have tooltips with metrics") {
            val cls = createTestClass(
                "com.example.a.ClassA",
                incomingDeps = setOf(
                    aDependency("com.example.b.ClassB", "com.example.a.ClassA", DependencyType.DEPENDENCY)
                )
            )
            val pkg = createTestPackage("com.example.a", listOf(cls))
            val result = anAnalysisResult(
                packages = listOf(pkg),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val graph = buildPackageLevelGraph(result)

            val node = graph.nodes.first()
            node.title shouldNotBe null
            node.title shouldContain "Ca:"
            node.title shouldContain "Ce:"
            node.title shouldContain "I:"
        }
    }

    context("package-level graph - edges") {
        test("edges created from package dependencies") {
            val pkg1 = createTestPackage("com.example.a", listOf(createTestClass("com.example.a.ClassA")))
            val pkg2 = createTestPackage("com.example.b", listOf(createTestClass("com.example.b.ClassB")))
            val result = anAnalysisResult(
                packages = listOf(pkg1, pkg2),
                packageDependencies = listOf(
                    aPackageDependency("com.example.a", "com.example.b", 1)
                ),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val graph = buildPackageLevelGraph(result)

            graph.edges.size shouldBe 1
            graph.edges.first().from shouldBe "com.example.a"
            graph.edges.first().to shouldBe "com.example.b"
        }

        test("cycle edges have red color") {
            val pkg1 = createTestPackage("com.example.a", listOf(createTestClass("com.example.a.ClassA")))
            val pkg2 = createTestPackage("com.example.b", listOf(createTestClass("com.example.b.ClassB")))
            val result = anAnalysisResult(
                packages = listOf(pkg1, pkg2),
                packageDependencies = listOf(
                    aPackageDependency("com.example.a", "com.example.b", 1),
                    aPackageDependency("com.example.b", "com.example.a", 1)
                ),
                cycles = listOf(
                    listOf("com.example.a", "com.example.b", "com.example.a")
                ),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val graph = buildPackageLevelGraph(result)

            graph.edges.all { it.color?.color == "#9b59b6" } shouldBe true
        }

        test("cycle edges have thicker width") {
            val pkg1 = createTestPackage("com.example.a", listOf(createTestClass("com.example.a.ClassA")))
            val pkg2 = createTestPackage("com.example.b", listOf(createTestClass("com.example.b.ClassB")))
            val result = anAnalysisResult(
                packages = listOf(pkg1, pkg2),
                packageDependencies = listOf(
                    aPackageDependency("com.example.a", "com.example.b", 1),
                    aPackageDependency("com.example.b", "com.example.a", 1)
                ),
                cycles = listOf(
                    listOf("com.example.a", "com.example.b", "com.example.a")
                ),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val graph = buildPackageLevelGraph(result)

            graph.edges.all { it.width == 3 } shouldBe true
        }

        test("non-cycle edges have default color") {
            val pkg1 = createTestPackage("com.example.a", listOf(createTestClass("com.example.a.ClassA")))
            val pkg2 = createTestPackage("com.example.b", listOf(createTestClass("com.example.b.ClassB")))
            val result = anAnalysisResult(
                packages = listOf(pkg1, pkg2),
                packageDependencies = listOf(
                    aPackageDependency("com.example.a", "com.example.b", 1)
                ),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val graph = buildPackageLevelGraph(result)

            graph.edges.first().color shouldBe null
            graph.edges.first().width shouldBe null
        }

        test("isolated packages (no deps) still appear as nodes") {
            val pkg1 = createTestPackage("com.example.a", listOf(createTestClass("com.example.a.ClassA")))
            val pkg2 = createTestPackage("com.example.b", listOf(createTestClass("com.example.b.ClassB")))
            val result = anAnalysisResult(
                packages = listOf(pkg1, pkg2),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val graph = buildPackageLevelGraph(result)

            graph.nodes.size shouldBe 2
            graph.edges.size shouldBe 0
        }
    }

    context("class-level graph") {
        test("class graph includes all classes in package") {
            val cls1 = createTestClass("com.example.a.ClassA")
            val cls2 = createTestClass("com.example.a.ClassB")
            val pkg = createTestPackage("com.example.a", listOf(cls1, cls2))

            val graph = buildClassLevelGraph(pkg, aCodeGraph(listOf(pkg)))

            graph.nodes.size shouldBe 2
            graph.nodes.map { it.id }.toSet() shouldBe setOf("com.example.a.ClassA", "com.example.a.ClassB")
        }

        test("class nodes have correct labels (short names)") {
            val cls = createTestClass("com.example.service.UserService")
            val pkg = createTestPackage("com.example.service", listOf(cls))

            val graph = buildClassLevelGraph(pkg, aCodeGraph(listOf(pkg)))

            graph.nodes.first().label shouldBe "UserService"
        }

        test("class nodes have coupling metrics") {
            val cls = createTestClass(
                "com.example.a.ClassA",
                incomingDeps = setOf(
                    aDependency("com.example.a.ClassB", "com.example.a.ClassA", DependencyType.DEPENDENCY)
                ),
                outgoingDeps = setOf(
                    aDependency("com.example.a.ClassA", "com.example.a.ClassC", DependencyType.DEPENDENCY)
                )
            )
            val pkg = createTestPackage("com.example.a", listOf(cls))

            val graph = buildClassLevelGraph(pkg, aCodeGraph(listOf(pkg)))

            // Ca=1, Ce=1
            graph.nodes.first().coupling shouldBe 2
        }

        test("edges show intra-package dependencies only") {
            val cls1 = createTestClass(
                "com.example.a.ClassA",
                outgoingDeps = setOf(
                    aDependency("com.example.a.ClassA", "com.example.a.ClassB", DependencyType.DEPENDENCY),
                    aDependency("com.example.a.ClassA", "com.example.b.ClassC", DependencyType.DEPENDENCY) // External
                )
            )
            val cls2 = createTestClass("com.example.a.ClassB")
            val pkg = createTestPackage("com.example.a", listOf(cls1, cls2))

            val graph = buildClassLevelGraph(pkg, aCodeGraph(listOf(pkg)))

            graph.edges.size shouldBe 1
            graph.edges.first().from shouldBe "com.example.a.ClassA"
            graph.edges.first().to shouldBe "com.example.a.ClassB"
        }

        test("empty package produces empty graph") {
            val pkg = createTestPackage("com.example.empty", emptyList())

            val graph = buildClassLevelGraph(pkg, aCodeGraph(listOf(pkg)))

            graph.nodes.size shouldBe 0
            graph.edges.size shouldBe 0
        }

        test("package with no internal deps has no edges") {
            val cls1 = createTestClass(
                "com.example.a.ClassA",
                outgoingDeps = setOf(
                    aDependency("com.example.a.ClassA", "com.example.b.ClassB", DependencyType.DEPENDENCY)
                )
            )
            val cls2 = createTestClass("com.example.a.ClassB")
            val pkg = createTestPackage("com.example.a", listOf(cls1, cls2))

            val graph = buildClassLevelGraph(pkg, aCodeGraph(listOf(pkg)))

            graph.nodes.size shouldBe 2
            graph.edges.size shouldBe 0
        }

        test("handles NaN instability in tooltips") {
            val cls = createTestClass("com.example.a.ClassA") // No dependencies = NaN instability
            val pkg = createTestPackage("com.example.a", listOf(cls))

            val graph = buildClassLevelGraph(pkg, aCodeGraph(listOf(pkg)))

            val node = graph.nodes.first()
            node.title shouldContain "N/A"
        }
    }

    context("class-level graphs map") {
        test("buildClassLevelGraphsMap returns graph for each package") {
            val pkg1 = createTestPackage("com.example.a", listOf(createTestClass("com.example.a.ClassA")))
            val pkg2 = createTestPackage("com.example.b", listOf(createTestClass("com.example.b.ClassB")))
            val result = anAnalysisResult(
                packages = listOf(pkg1, pkg2),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )

            val graphsMap = buildClassLevelGraphsMap(result)

            graphsMap.size shouldBe 2
            graphsMap.keys shouldBe setOf("com.example.a", "com.example.b")
            graphsMap["com.example.a"]!!.nodes.size shouldBe 1
            graphsMap["com.example.b"]!!.nodes.size shouldBe 1
        }
    }
})
