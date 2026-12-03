package com.github.chriskn.jarlens.analysis.judgment

import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.findings.Severity
import com.github.chriskn.jarlens.model.findings.Violation
import com.github.chriskn.jarlens.model.findings.ViolationCategory
import com.github.chriskn.jarlens.model.findings.ViolationType
import com.github.chriskn.jarlens.model.structure.CycleComponent
import com.github.chriskn.jarlens.model.structure.CycleComponents
import com.github.chriskn.jarlens.model.structure.CycleHub
import com.github.chriskn.jarlens.model.structure.CycleLevel
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

/** One circular dependency violation per cycle component, not per path; its severity follows level, size and kind. */
class CycleComponentViolationTest : FunSpec({

    fun component(
        id: String,
        level: CycleLevel,
        members: List<String>,
        parentChildOnly: Boolean = false,
        paths: Int = 7
    ) = CycleComponent(
        id,
        level,
        members.sorted(),
        paths,
        parentChildOnly,
        hubs = members.sorted().take(2).mapIndexed { i, name -> CycleHub(name, 10 - i, 1, 1) },
        backEdges = emptyList()
    )

    fun violations(
        vararg components: CycleComponent,
        detector: ViolationDetector = ViolationDetector()
    ): List<Violation> {
        val result = anAnalysisResult(
            cycleComponents = CycleComponents(
                components.filter { it.level == CycleLevel.PACKAGE },
                components.filter { it.level == CycleLevel.CLASS }
            )
        )
        return detector.detectAll(result).byCategory.values.flatten()
            .filter { it.type == ViolationType.CIRCULAR_DEPENDENCY }
    }

    fun packages(id: String, vararg names: String, parentChildOnly: Boolean = false) =
        component(id, CycleLevel.PACKAGE, names.toList(), parentChildOnly)

    fun classes(id: String, vararg names: String, parentChildOnly: Boolean = false) =
        component(id, CycleLevel.CLASS, names.toList(), parentChildOnly)

    context("package components") {
        test("three or more packages are CRITICAL") {
            val found = violations(packages("PKGSCC_001", "a.x", "a.y", "b.z")).single()

            found.severity shouldBe Severity.CRITICAL
            found.id shouldBe "PKGSCC_001"
            found.category shouldBe ViolationCategory.STRUCTURAL
        }

        test("two packages that are not parent and child are HIGH") {
            violations(packages("PKGSCC_001", "a.x", "b.y")).single().severity shouldBe Severity.HIGH
        }

        test("a parent with its direct children is MEDIUM, the cheapest to fix, whatever the size") {
            violations(packages("PKGSCC_001", "a", "a.b", "a.c", "a.d", parentChildOnly = true))
                .single().severity shouldBe Severity.MEDIUM
            violations(packages("PKGSCC_001", "a", "a.b", parentChildOnly = true)).single().severity shouldBe
                Severity.MEDIUM
        }

        test("the violation carries the size as its value, the hubs as its cycle, and the first hub as its place") {
            val found = violations(packages("PKGSCC_001", "a.x", "a.y", "b.z")).single()

            found.metric.value shouldBe 3.0
            found.metric.name shouldBe "Component Size"
            found.cycle shouldBe listOf("a.x", "a.y")
            found.location.`package` shouldBe "a.x"
            found.location.`class` shouldBe null
        }

        test("the title and description say how many packages and which are the hubs") {
            val found = violations(packages("PKGSCC_002", "a.x", "a.y", "b.z")).single()

            found.title shouldBe "Circular dependency between 3 packages"
            found.description.contains("a.x") shouldBe true
            found.description.contains("7") shouldBe true // the paths inside
        }
    }

    context("class components") {
        test("an outer class with its nested classes gets no violation") {
            violations(classes("CLSSCC_001", "p.Outer", "p.Outer\$Inner", parentChildOnly = true)).shouldBeEmpty()
        }

        test("classes within one package are MEDIUM, however many") {
            val members = (1..40).map { "p.C$it" }.toTypedArray()

            violations(classes("CLSSCC_001", *members)).single().severity shouldBe Severity.MEDIUM
        }

        test("three or more classes across packages are HIGH, two are MEDIUM") {
            violations(classes("CLSSCC_001", "p.A", "q.B", "q.C")).single().severity shouldBe Severity.HIGH
            violations(classes("CLSSCC_001", "p.A", "q.B")).single().severity shouldBe Severity.MEDIUM
        }

        test("a class component is never CRITICAL") {
            val members = (1..200).map { "p${it % 7}.C$it" }.toTypedArray()

            violations(classes("CLSSCC_001", *members)).single().severity shouldBe Severity.HIGH
        }

        test("a class in the default package has the package name empty, and its hub names the place") {
            val found = violations(classes("CLSSCC_001", "Top", "p.B", "p.C")).single()

            found.id shouldBe "CLSSCC_001"
            found.location.`package` shouldBe "" // the first hub is Top
            found.title shouldBe "Circular dependency between 3 classes"
        }
    }

    test("a violation per component on both levels, not per path: ids are the component ids") {
        val found = violations(
            packages("PKGSCC_001", "a.x", "a.y", "b.z"),
            packages("PKGSCC_002", "c", "c.d", parentChildOnly = true),
            classes("CLSSCC_001", "p.A", "q.B")
        )

        found.map { it.id } shouldBe listOf("PKGSCC_001", "PKGSCC_002", "CLSSCC_001")
    }

    test("no component, no violation") {
        violations().shouldBeEmpty()
    }

    test("the severities are thresholds: a file can change them") {
        val file = ThresholdLoader.parse(
            """
            packageComponentSize:
              severity: [">= 10: CRITICAL", "else: LOW"]
            classComponentAcrossPackages:
              severity: ["else: CRITICAL"]
            """.trimIndent(),
            "t.yaml"
        )
        val detector = ViolationDetector(ThresholdLoader.defaults().overriddenBy(file))

        violations(packages("PKGSCC_001", "a.x", "a.y", "b.z"), detector = detector).single().severity shouldBe
            Severity.LOW
        violations(classes("CLSSCC_001", "p.A", "q.B"), detector = detector).single().severity shouldBe
            Severity.CRITICAL
    }
})
