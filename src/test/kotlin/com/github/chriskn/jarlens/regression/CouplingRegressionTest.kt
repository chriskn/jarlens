package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.JarFixture
import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.run.JarAnalyzer
import com.github.chriskn.jarlens.classNamed
import com.github.chriskn.jarlens.filter.ExclusionFilter
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.testdata.fanIn
import com.github.chriskn.jarlens.testdata.fanOut
import com.github.chriskn.jarlens.testdata.incomingOf
import com.github.chriskn.jarlens.testdata.outgoingOf
import com.github.chriskn.jarlens.testdata.responseForClass
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

/**
 * Regression tests for coupling metrics, based on Java fixtures in src/test/java/fixtures.
 */
class CouplingRegressionTest : FunSpec({

    context("B4: package coupling counts only dependencies crossing the package boundary") {
        val result = FixtureJar.analyze("fixtures/coupling/pkga", "fixtures/coupling/pkgb")
        val pkgA = result.packages.single { it.name == "fixtures.coupling.pkga" }
        val pkgB = result.packages.single { it.name == "fixtures.coupling.pkgb" }

        test("package getters ignore intra-package dependencies") {
            result.valuesOf(pkgA).int(MetricMetadata.AFFERENT_COUPLING_PKG) shouldBe 0
            result.valuesOf(pkgA).int(MetricMetadata.EFFERENT_COUPLING_PKG) shouldBe 1
            result.valuesOf(pkgA)[MetricMetadata.INSTABILITY_PKG] shouldBe 1.0
            result.valuesOf(pkgB).int(MetricMetadata.AFFERENT_COUPLING_PKG) shouldBe 1
            result.valuesOf(pkgB).int(MetricMetadata.EFFERENT_COUPLING_PKG) shouldBe 0
            result.valuesOf(pkgB)[MetricMetadata.INSTABILITY_PKG] shouldBe 0.0
        }

        test("packages.json package values match the package metrics") {
            val pkg = ReportJson.table(result, "packages")
                .single { it.getValue("package").jsonPrimitive.content == "fixtures.coupling.pkga" }
            pkg.getValue("ca").jsonPrimitive.int shouldBe 0
            pkg.getValue("ce").jsonPrimitive.int shouldBe 1
            pkg.getValue("instability").jsonPrimitive.double shouldBe 1.0
        }
    }

    context("B1: every kind of type reference creates a dependency") {
        val result = FixtureJar.analyze("fixtures/deps")
        val pkg = "fixtures.deps"

        fun targetsOf(simpleName: String): Map<String, DependencyType> =
            result.outgoingOf(result.classNamed("$pkg.$simpleName"))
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
            result.outgoingOf(withAnon).map { it.to }.toSet() shouldBe
                result.outgoingOf(noAnon).map { it.to }.toSet()
        }

        test("Outer\$Builder is used by both WithAnon and NoAnon") {
            result.incomingOf(builder).map { it.from }.toSet() shouldBe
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

        test("a member class of a local class depends on the class the local class is merged into") {
            val member = result.classNamed("fixtures.anon.WithLocalMember\$1Local\$Member")

            result.outgoingOf(member).map { it.to } shouldBe listOf("fixtures.anon.WithLocalMember")
        }

        test("the call of a member class counts for the method of the local class") {
            // called by run() and by Member.read()
            result.classNamed("fixtures.anon.WithLocalMember").methods.single { it.name == "value" }.fanIn shouldBe 2
        }
    }

    context("calls of a method that an anonymous or local class inherits from its own supertype") {
        val result = FixtureJar.analyze("fixtures/anon")

        test("reach the method, although the host does not have that supertype") {
            val base = result.classNamed("fixtures.anon.AnonymousInherits\$Base")

            // called by the run() of the local class and the go() of the anonymous class
            base.methods.single { it.name == "inherited" }.fanIn shouldBe 2
        }
    }

    context("the class javac generates for a switch over an enum is no part of the class that encloses it") {
        val result = FixtureJar.analyze("fixtures/anon")
        val outer = result.classNamed("fixtures.anon.WithSwitch")
        val reader = result.classNamed("fixtures.anon.WithSwitch\$Reader")

        test("the outer class gets no static initializer") {
            outer.methods.map { it.name } shouldBe listOf("<init>")
        }

        test("the outer class does not depend on the enum, the class with the switch does") {
            result.outgoingOf(outer).map { it.to } shouldBe emptyList()
            result.outgoingOf(reader).map { it.to } shouldBe listOf("fixtures.anon.Unit")
        }
    }

    test("an exclusion pattern on a nested class also works with --merge-nested") {
        val result = FixtureJar.analyze(
            "fixtures/anon",
            mergeNested = true,
            exclusionFilter = ExclusionFilter(classPatterns = listOf("*\$Builder"))
        )

        result.classNamed("fixtures.anon.Outer").methods.map { it.name } shouldNotContain "build"
    }

    test("dependencies of a JAR whose code lives in a kotlinx/javax/... namespace are kept") {
        val result = FixtureJar.analyze("kotlinx/jarlensfixture")
        val a = result.classNamed("kotlinx.jarlensfixture.A")

        result.valuesOf(a).int(MetricMetadata.EFFERENT_COUPLING_CLASS) shouldBe 1
        result.valuesOf(a).int(MetricMetadata.AFFERENT_COUPLING_CLASS) shouldBe 1
        result.classCycles shouldBe listOf(
            listOf("kotlinx.jarlensfixture.A", "kotlinx.jarlensfixture.B", "kotlinx.jarlensfixture.A")
        )
    }

    test("B4: Ca and Ce of every package of the jarlens jar are the class dependencies of its package edges") {
        val result = JarAnalyzer().analyze(JarFixture.JAR_PATH)
        result.shouldBeInstanceOf<AnalysisResult.Success>()
        val edges = result.graph.packageDependencies()

        result.packages.forEach { pkg ->
            val values = result.valuesOf(pkg)
            val ca = values.int(MetricMetadata.AFFERENT_COUPLING_PKG)
            val ce = values.int(MetricMetadata.EFFERENT_COUPLING_PKG)
            Triple(pkg.name, ca, ce) shouldBe
                Triple(
                    pkg.name,
                    edges.filter {
                        it.to == pkg.name
                    }.sumOf { it.classCount },
                    edges.filter { it.from == pkg.name }.sumOf { it.classCount }
                )
        }
    }
})
