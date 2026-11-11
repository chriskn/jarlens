package com.jarlens.regression

import com.jarlens.FixtureJar
import com.jarlens.JarFixture
import com.jarlens.analyzer.PackageAnalyzer
import com.jarlens.classNamed
import com.jarlens.export.toReportDto
import com.jarlens.filter.ExclusionFilter
import com.jarlens.model.AnalysisResult
import com.jarlens.model.DependencyType
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

/**
 * Regression tests for coupling metrics, based on Java fixtures in src/test/java/fixtures.
 */
class CouplingRegressionTest : FunSpec({

    context("B4: package coupling counts only dependencies crossing the package boundary") {
        val result = FixtureJar.analyze("fixtures/coupling/pkga", "fixtures/coupling/pkgb")
        val pkgA = result.packages.single { it.name == "fixtures.coupling.pkga" }
        val pkgB = result.packages.single { it.name == "fixtures.coupling.pkgb" }

        test("package getters ignore intra-package dependencies") {
            pkgA.afferentCoupling shouldBe 0
            pkgA.efferentCoupling shouldBe 1
            pkgA.instability shouldBe 1.0
            pkgB.afferentCoupling shouldBe 1
            pkgB.efferentCoupling shouldBe 0
            pkgB.instability shouldBe 0.0
        }

        test("app-data.json package values match the package metrics") {
            val dto = result.toReportDto().packages.single { it.name == "fixtures.coupling.pkga" }
            dto.afferentCoupling shouldBe 0
            dto.efferentCoupling shouldBe 1
            dto.instability shouldBe 1.0
        }
    }

    context("B1: every kind of type reference creates a dependency") {
        val result = FixtureJar.analyze("fixtures/deps")
        val pkg = "fixtures.deps"

        fun targetsOf(simpleName: String): Map<String, DependencyType> =
            result.classNamed("$pkg.$simpleName").outgoingDependencies
                .associate { it.to.removePrefix("$pkg.") to it.type }

        test("parameter, return and throws types of an abstract method") {
            targetsOf("Repo").keys shouldBe setOf("Order", "OrderId", "NotFound")
        }

        test("generic type argument of a field is a composition") {
            targetsOf("Holder") shouldBe mapOf("Order" to DependencyType.COMPOSITION)
        }

        test("generic signature of a method") {
            targetsOf("GenericMethod").keys shouldBe setOf("OrderId")
        }

        test("generic signature of a class") {
            targetsOf("OrderList").keys shouldBe setOf("Order")
        }

        test("method reference (invokedynamic)") {
            targetsOf("MethodRef").keys shouldBe setOf("Order")
        }

        test("class annotation") {
            targetsOf("Annotated") shouldBe mapOf("Marker" to DependencyType.ANNOTATION)
        }

        test("field and parameter annotations, visible and invisible") {
            targetsOf("AnnotatedMembers") shouldBe mapOf(
                "Marker" to DependencyType.ANNOTATION,
                "Tag" to DependencyType.ANNOTATION
            )
        }

        test("class literal") {
            targetsOf("ClassLiteral").keys shouldBe setOf("Order")
        }

        test("array-typed instruction operand") {
            targetsOf("MultiArray").keys shouldBe setOf("Order")
        }
    }

    context("B5: merging anonymous and local classes keeps dependencies on named nested classes") {
        val result = FixtureJar.analyze("fixtures/anon")
        val builder = result.classNamed("fixtures.anon.Outer\$Builder")
        val withAnon = result.classNamed("fixtures.anon.WithAnon")
        val noAnon = result.classNamed("fixtures.anon.NoAnon")

        test("a class with an anonymous class still depends on Outer\$Builder") {
            withAnon.outgoingDependencies.map { it.to }.toSet() shouldBe
                noAnon.outgoingDependencies.map { it.to }.toSet()
        }

        test("Outer\$Builder is used by both WithAnon and NoAnon") {
            builder.incomingDependencies.map { it.from }.toSet() shouldBe
                setOf("fixtures.anon.WithAnon", "fixtures.anon.NoAnon")
        }

        test("the call to Outer\$Builder.build() is kept for a class with an anonymous class") {
            withAnon.methods.single { it.name == "go" }.fanOut shouldBe 1
            withAnon.responseForClass - withAnon.methods.size shouldBe
                noAnon.responseForClass - noAnon.methods.size
        }

        test("an anonymous class inside a named inner class merges into that inner class") {
            result.classNamed("fixtures.anon.Outer\$Inner").methods.map { it.name } shouldContain "run"
            result.classNamed("fixtures.anon.Outer").methods.map { it.name } shouldNotContain "run"
        }

        test("a local class merges into its enclosing class instead of disappearing") {
            result.classNamed("fixtures.anon.WithLocal").methods.map { it.name } shouldContain "twice"
            result.packages.flatMap { it.classes }.map { it.name } shouldNotContain "fixtures.anon.WithLocal\$1Helper"
        }
    }

    test("B13: an exclusion pattern on a nested class also works with --merge-nested") {
        val result = FixtureJar.analyze(
            "fixtures/anon",
            mergeNested = true,
            exclusionFilter = ExclusionFilter(classPatterns = listOf("*\$Builder"))
        )

        result.classNamed("fixtures.anon.Outer").methods.map { it.name } shouldNotContain "build"
    }

    test("B14: dependencies of a JAR whose code lives in a kotlinx/javax/... namespace are kept") {
        val result = FixtureJar.analyze("kotlinx/jarlensfixture")
        val a = result.classNamed("kotlinx.jarlensfixture.A")

        a.efferentCoupling shouldBe 1
        a.afferentCoupling shouldBe 1
        result.classCycles shouldBe listOf(
            listOf("kotlinx.jarlensfixture.A", "kotlinx.jarlensfixture.B", "kotlinx.jarlensfixture.A")
        )
    }

    test("B4: package getters agree with PackageLevelMetrics for every package of the jarlens jar") {
        val result = PackageAnalyzer().analyze(JarFixture.JAR_PATH)
        result.shouldBeInstanceOf<AnalysisResult.Success>()

        result.packages.forEach { pkg ->
            val metrics = result.packageMetrics.getValue(pkg.name)
            Triple(pkg.name, pkg.afferentCoupling, pkg.efferentCoupling) shouldBe
                Triple(pkg.name, metrics.afferentCoupling, metrics.efferentCoupling)
        }
    }
})
