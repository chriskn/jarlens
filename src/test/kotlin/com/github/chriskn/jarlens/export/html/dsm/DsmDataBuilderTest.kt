package com.github.chriskn.jarlens.export.html.dsm

import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.Dependency
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.PackageDependency
import com.github.chriskn.jarlens.model.code.PackageLevelMetrics
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aCodeGraph
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.overriddenBy
import com.github.chriskn.jarlens.testdata.packageMetricsOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class DsmDataBuilderTest : FunSpec({

    val builder = DsmDataBuilder()

    // Test helper functions
    fun createPackage(name: String, classCount: Int): Package {
        val classes = (1..classCount).map { i ->
            aClass(
                name = "$name.Class$i",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
        }
        return Package(name = name, classes = classes)
    }

    fun createPackageWithDeps(
        name: String,
        classes: List<Class>
    ): Package {
        return Package(name = name, classes = classes)
    }

    fun createClass(
        name: String,
        outgoingDeps: Set<Dependency> = emptySet()
    ): Class {
        return aClass(
            name = name,
            methods = emptyList(),
            incomingDependencies = emptySet(),
            outgoingDependencies = outgoingDeps
        )
    }

    fun createDependency(from: String, to: String, count: Int = 1): PackageDependency {
        return PackageDependency(from = from, to = to, classCount = count)
    }

    fun createMetrics(
        ca: Int = 0,
        ce: Int = 0,
        instability: Double = 0.0,
        abstractness: Double = 0.0,
        distance: Double = 0.0
    ): PackageLevelMetrics {
        val internalDeps = 0
        val numClasses = 1
        return PackageLevelMetrics(
            afferentCoupling = ca,
            efferentCoupling = ce,
            instability = instability,
            internalDependencies = internalDeps,
            relationalCohesion = (internalDeps + 1).toDouble() / numClasses,
            abstractness = abstractness,
            distance = distance
        )
    }

    context("buildPackageDsm - basic matrix building") {
        test("builds 2x2 matrix with correct cell types") {
            val pkgA = createPackage("com.example.a", 5)
            val pkgB = createPackage("com.example.b", 3)
            val deps = listOf(createDependency("com.example.a", "com.example.b", 2))

            val dsm = builder.buildPackageDsm(
                packages = listOf(pkgA, pkgB),
                packageDeps = deps,
                graph = aCodeGraph(listOf(pkgA, pkgB), deps),
                packageMetrics = emptyMap(),
                ordering = listOf("com.example.a", "com.example.b")
            )

            dsm.elements shouldHaveSize 2
            dsm.matrix shouldHaveSize 2
            dsm.matrix[0] shouldHaveSize 2

            // Diagonal cells
            dsm.matrix[0][0].type shouldBe CellType.SELF
            dsm.matrix[0][0].value shouldBe 5 // Package A has 5 classes

            dsm.matrix[1][1].type shouldBe CellType.SELF
            dsm.matrix[1][1].value shouldBe 3 // Package B has 3 classes

            // Forward dependency (row 0, col 1: A -> B)
            dsm.matrix[0][1].type shouldBe CellType.FORWARD
            dsm.matrix[0][1].value shouldBe 2

            // No backward dependency
            dsm.matrix[1][0].type shouldBe CellType.NONE
            dsm.matrix[1][0].value shouldBe 0
        }

        test("builds 3x3 matrix with mixed dependencies") {
            val pkgA = createPackage("com.a", 2)
            val pkgB = createPackage("com.b", 3)
            val pkgC = createPackage("com.c", 4)

            val deps = listOf(
                createDependency("com.a", "com.b", 1),
                createDependency("com.b", "com.c", 2),
                createDependency("com.c", "com.a", 1) // Backward dependency
            )

            val dsm = builder.buildPackageDsm(
                packages = listOf(pkgA, pkgB, pkgC),
                packageDeps = deps,
                graph = aCodeGraph(listOf(pkgA, pkgB, pkgC), deps),
                packageMetrics = emptyMap(),
                ordering = listOf("com.a", "com.b", "com.c")
            )

            dsm.elements shouldHaveSize 3
            dsm.matrix shouldHaveSize 3

            // Forward deps (above diagonal)
            dsm.matrix[0][1].type shouldBe CellType.FORWARD // A -> B
            dsm.matrix[0][1].value shouldBe 1
            dsm.matrix[1][2].type shouldBe CellType.FORWARD // B -> C
            dsm.matrix[1][2].value shouldBe 2

            // Backward dep (below diagonal)
            dsm.matrix[2][0].type shouldBe CellType.BACKWARD // C -> A
            dsm.matrix[2][0].value shouldBe 1

            // Empty cells
            dsm.matrix[0][2].type shouldBe CellType.NONE // A -/-> C
            dsm.matrix[1][0].type shouldBe CellType.NONE // B -/-> A
            dsm.matrix[2][1].type shouldBe CellType.NONE // C -/-> B
        }

        test("empty package list returns empty matrix") {
            val dsm = builder.buildPackageDsm(
                packages = emptyList(),
                packageDeps = emptyList(),
                graph = aCodeGraph(emptyList(), emptyList()),
                packageMetrics = emptyMap(),
                ordering = emptyList()
            )

            dsm.elements shouldHaveSize 0
            dsm.matrix shouldHaveSize 0
        }

        test("single package returns 1x1 matrix") {
            val pkg = createPackage("com.single", 10)

            val dsm = builder.buildPackageDsm(
                packages = listOf(pkg),
                packageDeps = emptyList(),
                graph = aCodeGraph(listOf(pkg), emptyList()),
                packageMetrics = emptyMap(),
                ordering = listOf("com.single")
            )

            dsm.elements shouldHaveSize 1
            dsm.matrix shouldHaveSize 1
            dsm.matrix[0] shouldHaveSize 1

            dsm.matrix[0][0].type shouldBe CellType.SELF
            dsm.matrix[0][0].value shouldBe 10
        }
    }

    context("buildPackageDsm - cycle marking") {
        test("marks cycle dependencies correctly") {
            val pkgA = createPackage("com.a", 2)
            val pkgB = createPackage("com.b", 2)

            val deps = listOf(
                createDependency("com.a", "com.b"),
                createDependency("com.b", "com.a")
            )

            val cycleDeps = setOf("com.a" to "com.b", "com.b" to "com.a")

            val dsm = builder.buildPackageDsm(
                packages = listOf(pkgA, pkgB),
                packageDeps = deps,
                graph = aCodeGraph(listOf(pkgA, pkgB), deps),
                packageMetrics = emptyMap(),
                ordering = listOf("com.a", "com.b"),
                cycleDeps = cycleDeps
            )

            // Forward dependency should remain FORWARD
            dsm.matrix[0][1].type shouldBe CellType.FORWARD
            dsm.matrix[0][1].value shouldBe 1

            // Backward dependency in cycle should be marked as CYCLE
            dsm.matrix[1][0].type shouldBe CellType.CYCLE
            dsm.matrix[1][0].value shouldBe 1
        }

        test("complex tangle marked as cycle") {
            val pkgA = createPackage("com.a", 1)
            val pkgB = createPackage("com.b", 1)
            val pkgC = createPackage("com.c", 1)

            val deps = listOf(
                createDependency("com.a", "com.b"),
                createDependency("com.b", "com.c"),
                createDependency("com.c", "com.a")
            )

            val cycleDeps = setOf(
                "com.a" to "com.b",
                "com.b" to "com.c",
                "com.c" to "com.a"
            )

            val dsm = builder.buildPackageDsm(
                packages = listOf(pkgA, pkgB, pkgC),
                packageDeps = deps,
                graph = aCodeGraph(listOf(pkgA, pkgB, pkgC), deps),
                packageMetrics = emptyMap(),
                ordering = listOf("com.a", "com.b", "com.c"),
                cycleDeps = cycleDeps
            )

            // Forward deps above diagonal
            dsm.matrix[0][1].type shouldBe CellType.FORWARD // A -> B
            dsm.matrix[1][2].type shouldBe CellType.FORWARD // B -> C

            // Backward dep in cycle marked as CYCLE
            dsm.matrix[2][0].type shouldBe CellType.CYCLE // C -> A
        }

        test("non-cycle backward dependencies remain BACKWARD") {
            val pkgA = createPackage("com.a", 1)
            val pkgB = createPackage("com.b", 1)

            val deps = listOf(
                createDependency("com.b", "com.a") // Only backward, not a cycle
            )

            val dsm = builder.buildPackageDsm(
                packages = listOf(pkgA, pkgB),
                packageDeps = deps,
                graph = aCodeGraph(listOf(pkgA, pkgB), deps),
                packageMetrics = emptyMap(),
                ordering = listOf("com.a", "com.b"),
                cycleDeps = emptySet() // No cycles
            )

            dsm.matrix[1][0].type shouldBe CellType.BACKWARD
            dsm.matrix[1][0].value shouldBe 1
        }
    }

    context("buildPackageDsm - class-level dependencies") {
        test("populates classDependencies for non-empty cells") {
            val classA1 = createClass(
                "com.a.ClassA1",
                setOf(
                    Dependency("com.a.ClassA1", "com.b.ClassB1", DependencyType.DEPENDENCY),
                    Dependency("com.a.ClassA1", "com.b.ClassB2", DependencyType.DEPENDENCY)
                )
            )

            val classB1 = createClass("com.b.ClassB1")
            val classB2 = createClass("com.b.ClassB2")

            val pkgA = createPackageWithDeps("com.a", listOf(classA1))
            val pkgB = createPackageWithDeps("com.b", listOf(classB1, classB2))

            val deps = listOf(createDependency("com.a", "com.b", 2))

            val dsm = builder.buildPackageDsm(
                packages = listOf(pkgA, pkgB),
                packageDeps = deps,
                graph = aCodeGraph(listOf(pkgA, pkgB), deps),
                packageMetrics = emptyMap(),
                ordering = listOf("com.a", "com.b")
            )

            val cell = dsm.matrix[0][1]
            cell.type shouldBe CellType.FORWARD
            cell.classDependencies shouldNotBe null
            cell.classDependencies!! shouldHaveSize 2

            // Check class dependencies are sorted by count
            val dep1 = cell.classDependencies[0]
            dep1.from shouldBe "com.a.ClassA1"
            dep1.to shouldBe "com.b.ClassB1"
            dep1.count shouldBe 1
        }

        test("null classDependencies for empty cells") {
            val pkgA = createPackage("com.a", 1)
            val pkgB = createPackage("com.b", 1)

            val dsm = builder.buildPackageDsm(
                packages = listOf(pkgA, pkgB),
                packageDeps = emptyList(),
                graph = aCodeGraph(listOf(pkgA, pkgB), emptyList()),
                packageMetrics = emptyMap(),
                ordering = listOf("com.a", "com.b")
            )

            val cell = dsm.matrix[0][1]
            cell.type shouldBe CellType.NONE
            cell.classDependencies shouldBe null
        }
    }

    context("buildPackageDsm - element ordering") {
        test("respects custom ordering") {
            val pkgA = createPackage("com.a", 1)
            val pkgB = createPackage("com.b", 2)
            val pkgC = createPackage("com.c", 3)

            val customOrdering = listOf("com.c", "com.a", "com.b")

            val dsm = builder.buildPackageDsm(
                packages = listOf(pkgA, pkgB, pkgC),
                packageDeps = emptyList(),
                graph = aCodeGraph(listOf(pkgA, pkgB, pkgC), emptyList()),
                packageMetrics = emptyMap(),
                ordering = customOrdering
            )

            dsm.elements[0].id shouldBe "com.c"
            dsm.elements[1].id shouldBe "com.a"
            dsm.elements[2].id shouldBe "com.b"
        }
    }

    context("buildPackageDsm - metrics embedding") {
        test("includes metrics in elements when provided") {
            val pkg = createPackage("com.test", 5)
            val metrics = mapOf(
                "com.test" to createMetrics(
                    ca = 3,
                    ce = 2,
                    instability = 0.4,
                    abstractness = 0.2,
                    distance = 0.5
                )
            )

            val dsm = builder.buildPackageDsm(
                packages = listOf(pkg),
                packageDeps = emptyList(),
                graph = aCodeGraph(listOf(pkg), emptyList()),
                packageMetrics = metrics.mapValues { (name, m) -> packageMetricsOf(aPackage(name)).overriddenBy(m) },
                ordering = listOf("com.test")
            )

            val element = dsm.elements[0]
            element.metrics shouldNotBe null
            element.metrics!!.ca shouldBe 3
            element.metrics.ce shouldBe 2
            element.metrics.instability shouldBe 0.4
            element.metrics.abstractness shouldBe 0.2
            element.metrics.distance shouldBe 0.5
        }

        test("null metrics when not provided") {
            val pkg = createPackage("com.test", 5)

            val dsm = builder.buildPackageDsm(
                packages = listOf(pkg),
                packageDeps = emptyList(),
                graph = aCodeGraph(listOf(pkg), emptyList()),
                packageMetrics = emptyMap(),
                ordering = listOf("com.test")
            )

            dsm.elements[0].metrics shouldBe null
        }
    }
})
