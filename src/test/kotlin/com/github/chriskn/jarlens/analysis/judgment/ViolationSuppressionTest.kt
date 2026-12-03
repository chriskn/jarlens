package com.github.chriskn.jarlens.analysis.judgment

import com.github.chriskn.jarlens.analysis.judgment.ViolationSuppression.ClassFacts
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.findings.Violation
import com.github.chriskn.jarlens.model.findings.ViolationType
import com.github.chriskn.jarlens.model.thresholds.SuppressionRules
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.aPackageLevelMetrics
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe

/** A violation that is expected for the kind of class carries its reason; nothing is dropped. */
class ViolationSuppressionTest : FunSpec({
    val suppression = ViolationSuppression(ThresholdLoader.defaults().suppression)

    // The rule for a big class with low CBO is off in the defaults since 0.12.0; a config can switch it on
    val withCboRule = ThresholdLoader.parse("suppression:\n  godClass:\n    maxCbo: \"<= 15\"\n", "t.yaml")
    val cboRule = ViolationSuppression(withCboRule.suppression)

    fun facts(
        kind: ClassKind = ClassKind.CLASS,
        cbo: Double = 20.0,
        dataHolder: Boolean = false,
        frameworkReasons: List<String> = emptyList()
    ) = ClassFacts(kind, cbo, dataHolder, frameworkReasons)

    context("God class") {
        test("a data kind is expected: kind:<Kind>") {
            suppression.classReason(ViolationType.GOD_CLASS, facts(kind = ClassKind.DATA_CLASS)) shouldBe
                "kind:DataClass"
            suppression.classReason(ViolationType.GOD_CLASS, facts(kind = ClassKind.RECORD)) shouldBe "kind:Record"
            suppression.classReason(ViolationType.GOD_CLASS, facts(kind = ClassKind.COMPANION)) shouldBe
                "kind:Companion"
        }

        test("big but not coupled (CBO at most 15) is expected when the rule is on: rule:wmc-cbo") {
            cboRule.classReason(ViolationType.GOD_CLASS, facts(cbo = 15.0)) shouldBe "rule:wmc-cbo"
            cboRule.classReason(ViolationType.GOD_CLASS, facts(cbo = 0.0)) shouldBe "rule:wmc-cbo"
            suppression.classReason(ViolationType.GOD_CLASS, facts(cbo = 0.0)) shouldBe null // off by default
        }

        test("big and coupled is a real finding") {
            cboRule.classReason(ViolationType.GOD_CLASS, facts(cbo = 16.0)) shouldBe null
        }

        test("the kind wins over the CBO rule") {
            suppression.classReason(ViolationType.GOD_CLASS, facts(kind = ClassKind.ENUM, cbo = 2.0)) shouldBe
                "kind:Enum"
        }

        test("an interface or an abstract class is not suppressed by kind") {
            suppression.classReason(ViolationType.GOD_CLASS, facts(kind = ClassKind.ABSTRACT)) shouldBe null
            suppression.classReason(ViolationType.GOD_CLASS, facts(kind = ClassKind.INTERFACE)) shouldBe null
        }
    }

    context("Low cohesion class") {
        test("a data kind, an object, a companion or a file facade is expected") {
            ClassKind.entries.filter {
                suppression.classReason(ViolationType.LOW_COHESION_CLASS, facts(kind = it)) == "kind:${it.label}"
            }.toSet() shouldBe setOf(
                ClassKind.DATA_CLASS, ClassKind.RECORD, ClassKind.ENUM, ClassKind.OBJECT, ClassKind.COMPANION,
                ClassKind.FILE_FACADE, ClassKind.SYNTHETIC
            )
        }

        test("an entity with the accessors of a data holder is expected: rule:entity-accessors") {
            suppression.classReason(
                ViolationType.LOW_COHESION_CLASS,
                facts(dataHolder = true, frameworkReasons = listOf("annotation:Entity"))
            ) shouldBe "rule:entity-accessors"
            suppression.classReason(
                ViolationType.LOW_COHESION_CLASS,
                facts(dataHolder = true, frameworkReasons = listOf("annotation:JsonProperty"))
            ) shouldBe "rule:entity-accessors"
        }

        test("an entity without the accessors of a data holder, or another framework class, is a real finding") {
            suppression.classReason(
                ViolationType.LOW_COHESION_CLASS,
                facts(dataHolder = false, frameworkReasons = listOf("annotation:Entity"))
            ) shouldBe null
            suppression.classReason(
                ViolationType.LOW_COHESION_CLASS,
                facts(dataHolder = true, frameworkReasons = listOf("annotation:RestController", "services"))
            ) shouldBe null
            suppression.classReason(ViolationType.LOW_COHESION_CLASS, facts(dataHolder = true)) shouldBe null
        }
    }

    context("High coupling class") {
        test("a synthetic class is expected; every other kind keeps its violation") {
            suppression.classReason(ViolationType.HIGH_COUPLING_CLASS, facts(kind = ClassKind.SYNTHETIC)) shouldBe
                "kind:Synthetic"
            suppression.classReason(ViolationType.HIGH_COUPLING_CLASS, facts(kind = ClassKind.DATA_CLASS)) shouldBe null
        }
    }

    test("a violation type without a class rule is never suppressed by the class rules") {
        suppression.classReason(ViolationType.CIRCULAR_DEPENDENCY, facts(kind = ClassKind.DATA_CLASS)) shouldBe null
        suppression.classReason(ViolationType.HIGH_COMPLEXITY_METHOD, facts(kind = ClassKind.DATA_CLASS)) shouldBe
            null
    }

    context("Method and package") {
        test("a generated method is expected: generated-method") {
            suppression.methodReason(generated = true) shouldBe "generated-method"
            suppression.methodReason(generated = false) shouldBe null
        }

        test("a leaf package has no dependents and a dependency: leaf-package") {
            suppression.packageReason(afferent = 0.0, efferent = 3.0) shouldBe "leaf-package"
            suppression.packageReason(afferent = 1.0, efferent = 3.0) shouldBe null
            suppression.packageReason(afferent = 0.0, efferent = 0.0) shouldBe null
        }
    }

    context("rules that are not set") {
        val off = ViolationSuppression(SuppressionRules())

        test("nothing is suppressed") {
            off.classReason(ViolationType.GOD_CLASS, facts(kind = ClassKind.DATA_CLASS, cbo = 0.0)) shouldBe null
            off.methodReason(generated = true) shouldBe null
            off.packageReason(afferent = 0.0, efferent = 3.0) shouldBe null
        }

        test("an empty list switches one rule off, the others stay") {
            val noGodKinds = ViolationSuppression(
                withCboRule.suppression.copy(godClassKinds = emptySet())
            )

            val dataClass = facts(kind = ClassKind.DATA_CLASS, cbo = 20.0)
            noGodKinds.classReason(ViolationType.GOD_CLASS, dataClass) shouldBe null
            noGodKinds.classReason(ViolationType.GOD_CLASS, facts(kind = ClassKind.DATA_CLASS, cbo = 3.0)) shouldBe
                "rule:wmc-cbo"
        }
    }

    context("through the detector") {
        val detector = ViolationDetector()

        fun godClass(name: String, kind: ClassKind, couplings: Int, frameworkInstantiated: List<String> = emptyList()) =
            aClass(
                name = name,
                methods = (1..7).map { aMethod(name = "method$it", cyclomaticComplexity = 16) },
                outgoingDependencies = (1..couplings).map {
                    aDependency(name, "com.other.Target$it", DependencyType.DEPENDENCY)
                }.toSet(),
                kind = kind,
                frameworkInstantiated = frameworkInstantiated
            )

        fun violations(vararg classes: com.github.chriskn.jarlens.model.code.Class): List<Violation> {
            val result = anAnalysisResult(packages = listOf(aPackage("com.example", classes.toList())))
            return detector.detectAll(result).byCategory.values.flatten()
        }

        test("the same violation is suppressed for a data class and kept for a class of another kind") {
            val found = violations(
                godClass("com.example.Dto", ClassKind.DATA_CLASS, couplings = 20),
                godClass("com.example.Facade", ClassKind.FILE_FACADE, couplings = 2),
                godClass("com.example.Service", ClassKind.CLASS, couplings = 20)
            ).filter { it.type == ViolationType.GOD_CLASS }.associate { it.location.`class` to it.suppressed }

            found shouldBe mapOf(
                "com.example.Dto" to "kind:DataClass",
                "com.example.Facade" to null,
                "com.example.Service" to null
            )
        }

        test("a suppressed violation stays: every violation is still in the catalog") {
            val all = violations(
                godClass("com.example.Dto", ClassKind.DATA_CLASS, couplings = 20),
                godClass("com.example.Service", ClassKind.CLASS, couplings = 20)
            )

            all.filter { it.type == ViolationType.GOD_CLASS } shouldHaveSize 2
            all.filter { it.type == ViolationType.GOD_CLASS }.count { it.suppressed == null } shouldBe 1
        }

        test("a class violation carries the framework reasons of its class, and a method violation too") {
            val found = violations(
                godClass("com.example.Bean", ClassKind.CLASS, couplings = 20, listOf("annotation:Entity", "bean"))
            )

            found.filter { it.type == ViolationType.GOD_CLASS || it.type == ViolationType.HIGH_COMPLEXITY_METHOD }
                .all { it.frameworkInstantiated == listOf("annotation:Entity", "bean") } shouldBe true
        }

        test("a generated method is suppressed, a hand-written one is not") {
            val cls = aClass(
                name = "com.example.Generated",
                methods = listOf(
                    aMethod(name = "copy", cyclomaticComplexity = 16, isGenerated = true),
                    aMethod(name = "work", cyclomaticComplexity = 16)
                )
            )

            violations(cls).filter { it.type == ViolationType.HIGH_COMPLEXITY_METHOD }
                .associate { it.location.method to it.suppressed } shouldBe
                mapOf("copy" to "generated-method", "work" to null)
        }

        test("an unstable leaf package is suppressed, an unstable package with dependents is not") {
            val result = anAnalysisResult(
                packages = listOf(aPackage("com.leaf"), aPackage("com.used")),
                packageMetrics = mapOf(
                    "com.leaf" to aPackageLevelMetrics(afferentCoupling = 0, efferentCoupling = 4, instability = 1.0),
                    "com.used" to aPackageLevelMetrics(afferentCoupling = 2, efferentCoupling = 8, instability = 0.9)
                )
            )

            detector.detectAll(result).byCategory.values.flatten()
                .filter { it.type == ViolationType.UNSTABLE_PACKAGE }
                .associate { it.location.`package` to it.suppressed } shouldBe
                mapOf("com.leaf" to "leaf-package", "com.used" to null)
        }
    }
})
