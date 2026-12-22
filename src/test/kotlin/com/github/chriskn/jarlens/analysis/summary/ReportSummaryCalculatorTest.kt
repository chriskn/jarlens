package com.github.chriskn.jarlens.analysis.summary

import com.github.chriskn.jarlens.analysis.RunInfo
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.findings.Location
import com.github.chriskn.jarlens.model.findings.MetricViolation
import com.github.chriskn.jarlens.model.findings.Severity
import com.github.chriskn.jarlens.model.findings.Violation
import com.github.chriskn.jarlens.model.findings.ViolationCatalog
import com.github.chriskn.jarlens.model.findings.ViolationCategory
import com.github.chriskn.jarlens.model.findings.ViolationSummary
import com.github.chriskn.jarlens.model.findings.ViolationType
import com.github.chriskn.jarlens.model.structure.CycleLevel
import com.github.chriskn.jarlens.model.structure.Tangle
import com.github.chriskn.jarlens.model.structure.Tangles
import com.github.chriskn.jarlens.model.summary.RunOptions
import com.github.chriskn.jarlens.model.thresholds.Condition
import com.github.chriskn.jarlens.model.thresholds.Threshold
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.aPackageLevelMetrics
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeSortedBy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotBeBlank

class ReportSummaryCalculatorTest : FunSpec({

    val service = aClass(
        "app.Service",
        listOf(
            aMethod("small", "()V", cyclomaticComplexity = 2, instructionCount = 10),
            aMethod("big", "(I)V", cyclomaticComplexity = 30, instructionCount = 200, firstLine = 40),
            aMethod("medium", "()I", cyclomaticComplexity = 9, instructionCount = 50)
        ),
        frameworkInstantiated = listOf("bean")
    )
    val dto = aClass(
        "app.Dto",
        listOf(aMethod("getX", "()I", cyclomaticComplexity = 1)),
        kind = ClassKind.DATA_CLASS,
        generatedMethodCount = 4
    )
    val api = aClass(
        "lib.Api",
        listOf(aMethod("call", "()V", cyclomaticComplexity = 30, instructionCount = 5)),
        isInterface = true,
        kind = ClassKind.INTERFACE
    )
    val result = anAnalysisResult(
        packages = listOf(aPackage("app", listOf(service, dto)), aPackage("lib", listOf(api))),
        warnings = listOf("skipped a/Broken.class")
    )
    val options = RunOptions(true, listOf("app.gen"), listOf("*Builder"), "extra.txt", "limits.yaml", 2)

    fun summary(top: Int = 2) =
        ReportSummaryCalculator.calculate(result, RunInfo("9.9.9", "extra.txt", "limits.yaml", top), options, 3)

    test("provenance carries the JAR, the version, the options and what was left out") {
        val provenance = summary().provenance

        provenance.jarName shouldBe result.summary.jarName
        provenance.jarlensVersion shouldBe "9.9.9"
        provenance.analysisDate shouldBe result.summary.analysisDate
        provenance.options shouldBe options
        provenance.dataQuality.excludedClasses shouldBe 3
        provenance.dataQuality.skippedClasses shouldBe 1
        provenance.dataQuality.warnings shouldBe listOf("skipped a/Broken.class")
    }

    test("the root package is the longest path all packages share, never a package itself") {
        ReportSummaryCalculator.rootPackage(
            listOf("org.acme.web", "org.acme.web.api", "org.acme.core")
        ) shouldBe "org.acme"
        ReportSummaryCalculator.rootPackage(listOf("org.acme", "org.acme.web")) shouldBe "org"
        ReportSummaryCalculator.rootPackage(listOf("org.acme.web")) shouldBe "org.acme"
        ReportSummaryCalculator.rootPackage(listOf("web", "core")) shouldBe ""
        ReportSummaryCalculator.rootPackage(listOf("org.acme.web", "com.acme.web")) shouldBe ""
        ReportSummaryCalculator.rootPackage(emptyList()) shouldBe ""
    }

    test("the distributions are those the calculator gives for the result") {
        summary().distributions shouldBe DistributionCalculator.calculate(result)
    }

    test("the effective thresholds are listed by id with their acceptable range") {
        val entries = summary().provenance.thresholds

        entries.shouldBeSortedBy { it.id }
        entries.forEach { it.acceptable.shouldNotBeBlank() }
        entries.map { it.id }.filterNot {
            it.startsWith("suppression.") || it.startsWith("reviewCandidates.") ||
                it.startsWith("distributions.") || it.startsWith("summaryLists.")
        }
            .toSet() shouldBe result.thresholds.ids.filter { result.thresholds[it]?.acceptable != null }.toSet()
    }

    test("the rules of the suppression and of the review candidates are echoed with their values") {
        val entries = summary().provenance.thresholds.associate { it.id to it.acceptable }

        entries["suppression.godClass.kinds"] shouldBe "DataClass;Record;Enum;Annotation;Synthetic;Companion"
        entries["suppression.godClass.maxCbo"] shouldBe "<= -1"
        entries["suppression.unstablePackage.afferent"] shouldBe "= 0"
        entries["suppression.dataPackage.share"] shouldBe ">= 0.5"
        entries["suppression.highComplexityMethod.generatedMethods"] shouldBe "true"
        entries["reviewCandidates.maxMethodCc"] shouldBe ">= 20"
        entries["reviewCandidates.topMethodMaxLocals"] shouldBe ">= 16"
        entries["reviewCandidates.wmc"] shouldBe ">= 100"
        entries["distributions.logicKinds"] shouldBe "Class;Object;FileFacade;Abstract"
        entries["distributions.methodExclude"] shouldBe "lambda;generated;getter;setter;bodiless"
        entries["distributions.minN"] shouldBe "30"
        entries["distributions.confidence"] shouldBe "0.95"
        entries["summaryLists.zoneOfPainMinClasses"] shouldBe "5"
        entries["summaryLists.mostDependentMinClasses"] shouldBe "3"
        entries["summaryLists.topCriticalCount"] shouldBe "10"
        entries["summaryLists.complexAndWidelyUsedMinWmc"] shouldBe "0"
        entries["summaryLists.complexAndWidelyUsedTangleFactor"] shouldBe "2"
    }

    test("a custom config echoes only the rules it sets") {
        val custom = ThresholdLoader.parse(
            "suppression:\n  godClass:\n    maxCbo: \"<= 20\"\nreviewCandidates:\n  wmc: \">= 150\"\n" +
                "distributions:\n  minN: 40\n",
            "t.yaml"
        )

        val entries = ReportSummaryCalculator
            .calculate(result.copy(thresholds = custom), RunInfo(), options, 0).provenance.thresholds

        entries.map { it.id to it.acceptable } shouldBe
            listOf(
                "distributions.minN" to "40",
                "reviewCandidates.wmc" to ">= 150",
                "suppression.godClass.maxCbo" to "<= 20"
            )
    }

    test("every kind of acceptable range is written as text") {
        val config = ThresholdConfig(
            mapOf(
                "a" to Threshold(acceptable = Condition.GreaterThan(1.0)),
                "b" to Threshold(acceptable = Condition.GreaterOrEqual(2.0)),
                "c" to Threshold(acceptable = Condition.LessThan(0.5)),
                "d" to Threshold(acceptable = Condition.LessOrEqual(100.0)),
                "e" to Threshold(acceptable = Condition.Between(1.0, 1.5)),
                "f" to Threshold(acceptable = Condition.Equals(3.0)),
                "g" to Threshold(acceptable = Condition.Else),
                "h" to Threshold()
            )
        )

        val entries = ReportSummaryCalculator
            .calculate(result.copy(thresholds = config), RunInfo(), options, 0).provenance.thresholds

        entries.map { it.id to it.acceptable } shouldBe listOf(
            "a" to "> 1", "b" to ">= 2", "c" to "< 0.5", "d" to "<= 100", "e" to "1 to 1.5", "f" to "= 3", "g" to "any"
        )
    }

    test("violation counts add up by type and by severity, and every type and severity is present") {
        val counts = summary().violations

        counts.total shouldBe result.violations.summary.total
        counts.byType.keys shouldBe ViolationType.entries.toSet()
        counts.bySeverity.keys shouldBe Severity.entries.toSet()
        counts.byType.values.sum() shouldBe counts.total
        counts.bySeverity.values.sum() shouldBe counts.total
    }

    test("the counts after the filter leave out the suppressed violations; the counts by type keep them") {
        fun violation(id: String, type: ViolationType, suppressed: String?) = Violation(
            id, type, Severity.HIGH, ViolationCategory.COMPLEXITY, "title", "description", Location("app"),
            MetricViolation("WMC", 60.0, 50.0), "impact", suppressed = suppressed
        )
        val catalog = ViolationCatalog(
            ViolationSummary(3, 0, 3, 0, 0),
            mapOf(
                "COMPLEXITY" to listOf(
                    violation("a", ViolationType.GOD_CLASS, null),
                    violation("b", ViolationType.GOD_CLASS, "kind:DataClass"),
                    violation("c", ViolationType.LOW_COHESION_CLASS, "rule:entity-accessors")
                )
            ),
            emptyMap(),
            emptyList()
        )
        val judged = anAnalysisResult(packages = listOf(aPackage("app", listOf(service))), violations = catalog)

        val counts = ReportSummaryCalculator.calculate(judged, RunInfo("1"), options, 0).violations

        counts.byType[ViolationType.GOD_CLASS] shouldBe 2
        counts.afterFilterByType[ViolationType.GOD_CLASS] shouldBe 1
        counts.byType[ViolationType.LOW_COHESION_CLASS] shouldBe 1
        counts.afterFilterByType[ViolationType.LOW_COHESION_CLASS] shouldBe 0
        counts.afterFilterByType[ViolationType.HIGH_COUPLING_CLASS] shouldBe 0
        counts.afterFilterByType.keys shouldBe ViolationType.entries.toSet()
    }

    test("a suppressed class or method is skipped in the top lists, and the skipped ones are counted") {
        fun violation(id: String, type: ViolationType, location: Location, suppressed: String?) = Violation(
            id, type, Severity.HIGH, ViolationCategory.COMPLEXITY, "title", "description", location,
            MetricViolation("WMC", 60.0, 50.0), "impact", suppressed = suppressed
        )
        val catalog = ViolationCatalog(
            ViolationSummary(3, 0, 3, 0, 0),
            mapOf(
                "COMPLEXITY" to listOf(
                    violation("a", ViolationType.GOD_CLASS, Location("app", "app.Service"), "rule:wmc-cbo"),
                    violation(
                        "b",
                        ViolationType.HIGH_COMPLEXITY_METHOD,
                        Location("app", "app.Service", "big", "(I)V"),
                        "generated-method"
                    ),
                    violation(
                        "c",
                        ViolationType.HIGH_COMPLEXITY_METHOD,
                        Location("lib", "lib.Api", "call", "()V"),
                        null
                    )
                )
            ),
            emptyMap(),
            emptyList()
        )
        val judged = anAnalysisResult(
            packages = listOf(aPackage("app", listOf(service, dto)), aPackage("lib", listOf(api))),
            violations = catalog
        )

        val summary = ReportSummaryCalculator.calculate(judged, RunInfo("9.9.9", top = 2), options, 0)

        summary.topMethods.map { it.methodName } shouldBe listOf("call", "medium")
        summary.skipped.topMethods shouldBe 1
    }

    test("a suppressed method does not hide the method of the same signature of another declaring class") {
        // --merge-nested: the generated equals of a nested data class and the hand-written one of its outer class
        val signature = "(Ljava/lang/Object;)Z"
        val outer = aClass(
            "app.Outer",
            listOf(
                aMethod("equals", signature, cyclomaticComplexity = 30, declaringClass = "app.Outer"),
                aMethod(
                    "equals",
                    signature,
                    cyclomaticComplexity = 40,
                    isGenerated = true,
                    declaringClass = "app.Outer\$Data"
                )
            )
        )
        val judged = anAnalysisResult(packages = listOf(aPackage("app", listOf(outer))))

        val summary = ReportSummaryCalculator.calculate(judged, RunInfo("9.9.9"), options, 0)

        summary.topMethods.map { it.declaringClass } shouldBe listOf("app.Outer")
        summary.skipped.topMethods shouldBe 1
    }

    test("without suppressed violations nothing is skipped") {
        summary().skipped.topMethods shouldBe 0
    }

    test("every list states its order and its filter") {
        val definitions = summary(top = 4).listDefinitions.associateBy { it.list }

        definitions.keys.toList() shouldBe listOf(
            "Top Methods", "Dominant Method", "Broad Classes", "Cycle Hubs", "Zone of Pain", "Complex And Widely Used",
            "Most Dependent"
        )
        definitions.values.forEach {
            it.order.shouldNotBeBlank()
            it.filter.shouldNotBeBlank()
        }
        definitions.getValue("Top Methods").order shouldBe
            "Cyclomatic Complexity desc, then Instructions desc, then class, method, descriptor"
        definitions.getValue("Top Methods").filter shouldBe
            "methods with a suppressed complexity violation (generated methods) are skipped. The first 4"
        definitions.getValue("Most Dependent").filter shouldBe "at least 3 classes and Ce above 0. The first 4"
    }

    test("the filters of the dominant methods and the broad classes name the rules of the thresholds, and --top") {
        val definitions = summary().listDefinitions.associateBy { it.list }

        definitions.getValue("Dominant Method").filter shouldBe
            "a dominant method (Max Method CC >= 20, Top Method CC >= 15 and Max Locals >= 16). " +
            "Classes of the kinds DataClass, Record, Enum, Annotation, Synthetic, Companion are skipped. The first 2"
        definitions.getValue("Dominant Method").order shouldBe
            "Impact desc (Impact = Top Method CC x (1 + Ca)), then class"
        definitions.getValue("Broad Classes").filter shouldBe
            "a broad class (WMC >= 100 with Method Count >= 40). Classes of the kinds DataClass, Record, Enum, " +
            "Annotation, Synthetic, Companion are skipped. The first 2"
        definitions.getValue("Broad Classes").order shouldBe "WMC desc, then class"
    }

    test("a changed rule changes the filter text") {
        val custom = ThresholdLoader.defaults()
            .overriddenBy(ThresholdLoader.parse("reviewCandidates:\n  maxMethodCc: \">= 30\"\n", "t.yaml"))

        val filter = ReportSummaryCalculator.calculate(result.copy(thresholds = custom), RunInfo(), options, 0)
            .listDefinitions.first { it.list == "Dominant Method" }.filter

        filter.contains("Max Method CC >= 30") shouldBe true
        filter.endsWith("The first 10") shouldBe true
    }

    test("classes are counted by kind, in the order of the kinds, with the framework and generated counts") {
        val counts = summary().classes

        counts.byKind shouldBe mapOf("Interface" to 1, "DataClass" to 1, "Class" to 1)
        counts.byKind.keys.toList() shouldBe listOf("Interface", "DataClass", "Class")
        counts.frameworkInstantiated shouldBe 1
        counts.generatedMethods shouldBe 4
    }

    test("the top methods are the most complex, ties broken by instructions, then by name; --top cuts the list") {
        val top = summary(top = 3).topMethods

        top.map { "${it.className}.${it.methodName}" } shouldBe
            listOf("app.Service.big", "lib.Api.call", "app.Service.medium")
        top.first().cyclomaticComplexity shouldBe 30
        top.first().instructions shouldBe 200
        top.first().descriptor shouldBe "(I)V"
        summary(top = 1).topMethods shouldHaveSize 1
        summary(top = 100).topMethods shouldHaveSize 5
    }

    test("a top method carries its first line and the kind of its class, and the class is the join key") {
        val top = summary(top = 3).topMethods

        top.first().firstLine shouldBe 40
        top.first().kind shouldBe "Class"
        top.first().className shouldBe "app.Service"
        top[1].methodName shouldBe "call"
        top[1].kind shouldBe "Interface"
        top[1].firstLine shouldBe null // no debug info: no line
        top.first().declaringClass shouldBe "app.Service"
    }

    test("a method of a merged class names the class it was compiled into") {
        val merged = aClass(
            "app.Host",
            listOf(aMethod("run", cyclomaticComplexity = 99, declaringClass = "app.Host\$1"))
        )
        val judged = anAnalysisResult(packages = listOf(aPackage("app", listOf(merged))))

        ReportSummaryCalculator.calculate(judged, RunInfo(), options, 0).topMethods.first().declaringClass shouldBe
            "app.Host\$1"
    }

    context("the complex and widely used classes") {
        fun cls(name: String, complexity: Int, kind: ClassKind = ClassKind.CLASS, uses: String? = null) =
            aClass(
                name,
                listOf(aMethod("m", cyclomaticComplexity = complexity)),
                incomingDependencies = uses?.let { setOf(aDependency(it, name)) }.orEmpty(),
                outgoingDependencies = uses?.let { setOf(aDependency(name, it)) }.orEmpty(),
                kind = kind
            )

        val risky = anAnalysisResult(
            packages = listOf(
                aPackage(
                    "p",
                    listOf(
                        cls("p.Big", 20),
                        cls("p.Mid", 11, uses = "p.Small"),
                        cls("p.Small", 5, uses = "p.Mid"),
                        cls("p.Data", 50, ClassKind.DATA_CLASS)
                    )
                )
            ),
            classCycles = listOf(listOf("p.Small", "p.Mid", "p.Small"))
        )

        fun hotspots(top: Int = 10) = ReportSummaryCalculator
            .calculate(risky, RunInfo("1", top = top), options, 0).complexAndWidelyUsed

        test("the impact is WMC x (1 + Ca), doubled in a class tangle, and data classes are left out") {
            val list = hotspots()

            list.map { it.className } shouldBe listOf("p.Mid", "p.Big", "p.Small")
            list.map { it.inTangle } shouldBe listOf(true, false, true)
            list.forEach {
                val factor = if (it.inTangle) 2L else 1L
                it.impact shouldBe it.wmc * (1 + it.afferent) * factor
            }
        }

        test("the list is cut to the top length") {
            hotspots(top = 2).map { it.className } shouldBe listOf("p.Mid", "p.Big")
        }

        test("an outer class with only its nested class is no tangle and is not weighted") {
            val nested = anAnalysisResult(
                packages = listOf(
                    aPackage(
                        "p",
                        listOf(cls("p.Outer", 20, uses = "p.Outer\$Inner"), cls("p.Outer\$Inner", 5, uses = "p.Outer"))
                    )
                ),
                classCycles = listOf(listOf("p.Outer", "p.Outer\$Inner", "p.Outer")),
                tangles = Tangles(
                    emptyList(),
                    listOf(
                        Tangle(
                            "CLSSCC_001",
                            CycleLevel.CLASS,
                            listOf("p.Outer", "p.Outer\$Inner"),
                            1,
                            true,
                            emptyList(),
                            emptyList()
                        )
                    )
                )
            )

            val list = ReportSummaryCalculator.calculate(nested, RunInfo("1"), options, 0).complexAndWidelyUsed

            list.map { it.inTangle } shouldBe listOf(false, false)
            list.forEach { it.impact shouldBe it.wmc * (1 + it.afferent).toLong() }
        }

        fun hotspotsWith(yaml: String) = ReportSummaryCalculator.calculate(
            anAnalysisResult(
                packages = risky.packages,
                classCycles = listOf(listOf("p.Small", "p.Mid", "p.Small")),
                thresholds = ThresholdLoader.defaults().overriddenBy(ThresholdLoader.parse(yaml, "t.yaml"))
            ),
            RunInfo("1"),
            options,
            0
        )

        test("a minimum WMC leaves the smaller classes out") {
            hotspotsWith("summaryLists:\n  complexAndWidelyUsedMinWmc: 11\n").complexAndWidelyUsed
                .map { it.className } shouldBe listOf("p.Mid", "p.Big")
        }

        test("a tangle factor of 1 switches the doubling off, a higher one weighs the tangle more") {
            val plain = hotspotsWith("summaryLists:\n  complexAndWidelyUsedTangleFactor: 1\n").complexAndWidelyUsed
            plain.map { it.className } shouldBe listOf("p.Mid", "p.Big", "p.Small")
            plain.first { it.className == "p.Mid" }.impact shouldBe 11L * 2
            hotspotsWith("summaryLists:\n  complexAndWidelyUsedTangleFactor: 5\n").complexAndWidelyUsed.first()
                .impact shouldBe 11L * 2 * 5
        }

        test("the definition names the minimum WMC and the tangle factor of the run") {
            val definition = hotspotsWith(
                "summaryLists:\n  complexAndWidelyUsedMinWmc: 6\n  complexAndWidelyUsedTangleFactor: 3\n"
            )
                .listDefinitions.first { it.list == "Complex And Widely Used" }

            definition.order shouldBe
                "Impact desc, then class (Impact = WMC x (1 + Ca), times 3 for a class in a class tangle)"
            definition.filter shouldBe
                "classes of the kinds FileFacade, Object, Abstract, Class with WMC of at least 6. The first 10"
        }

        test("the list states its order and filter") {
            val definition = ReportSummaryCalculator
                .calculate(
                    risky,
                    RunInfo("1"),
                    options,
                    0
                ).listDefinitions.first { it.list == "Complex And Widely Used" }

            definition.order shouldBe
                "Impact desc, then class (Impact = WMC x (1 + Ca), times 2 for a class in a class tangle)"
            definition.filter shouldBe "classes of the kinds FileFacade, Object, Abstract, Class. The first 10"
        }
    }

    context("the package lists") {
        fun pkg(name: String, classes: Int) = aPackage(name, (1..classes).map { aClass("$name.C$it") })

        val packages = listOf(
            pkg("a.found", 6), // stable, concrete, used: the zone of pain
            pkg("b.tiny", 2), // too small for the zone of pain and for most dependent
            pkg("c.dto", 6), // a data package
            pkg("d.orch", 5), // many outgoing dependencies, no dependents
            pkg("e.cyc1", 0),
            pkg("f.cyc2", 0),
            pkg("g.x", 0),
            pkg("h.ndef", 6), // undefined instability
            pkg("i.core", 5),
            pkg("j.twin", 5), // the same score as a.found: ties by distance, then by name
            pkg("k.alt", 5)
        )
        val metrics = mapOf(
            "a.found" to aPackageLevelMetrics(10, 1, 0.1, abstractness = 0.0, distance = 0.9),
            "b.tiny" to aPackageLevelMetrics(5, 9, 0.6, abstractness = 0.0, distance = 1.0),
            "c.dto" to aPackageLevelMetrics(20, 2, 0.1, abstractness = 0.0, distance = 0.8, dataClassShare = 0.7),
            "d.orch" to aPackageLevelMetrics(0, 50, 1.0, abstractness = 0.0, distance = 0.2),
            "h.ndef" to aPackageLevelMetrics(3, 0, Double.NaN, abstractness = 0.0, distance = 0.9),
            "i.core" to aPackageLevelMetrics(2, 3, 0.6, abstractness = 0.0, distance = 0.9),
            "j.twin" to aPackageLevelMetrics(10, 0, 0.1, abstractness = 0.0, distance = 0.9),
            "k.alt" to aPackageLevelMetrics(18, 0, 0.1, abstractness = 0.0, distance = 0.5)
        )
        val result = anAnalysisResult(
            packages = packages,
            cycles = listOf(
                listOf("e.cyc1", "f.cyc2", "e.cyc1"),
                listOf("e.cyc1", "g.x", "e.cyc1")
            ),
            packageMetrics = metrics
        )

        fun lists(top: Int = 10) = ReportSummaryCalculator
            .calculate(result, RunInfo("1", top = top), options, 0)

        test("cycle hubs are the packages in cycles, the most cycles first, ties by name") {
            val hubs = lists().cycleHubs

            hubs.map { it.packageName to it.cycles } shouldBe listOf("e.cyc1" to 2, "f.cyc2" to 1, "g.x" to 1)
            lists(top = 2).cycleHubs.map { it.packageName } shouldBe listOf("e.cyc1", "f.cyc2")
        }

        test("a project without cycles has no cycle hubs") {
            val quiet = anAnalysisResult(packages = packages, packageMetrics = metrics)

            ReportSummaryCalculator.calculate(quiet, RunInfo("1"), options, 0).cycleHubs shouldBe emptyList()
        }

        test("the zone of pain leaves out tiny packages, data packages, undefined instability and unused ones") {
            val zone = lists().zoneOfPain

            zone.map { it.packageName } shouldBe listOf("a.found", "j.twin", "k.alt", "i.core")
            zone.first().distance shouldBe 0.9
            zone.first().afferent shouldBe 10
            zone.first().classes shouldBe 6
        }

        test("the data package limit is a threshold: a package under a raised limit is not a data package") {
            val raised = ThresholdLoader.parse("suppression:\n  dataPackage:\n    share: \">= 0.8\"\n", "t.yaml")
            val lenient = anAnalysisResult(
                packages = packages,
                packageMetrics = metrics,
                thresholds = ThresholdLoader.defaults().overriddenBy(raised)
            )

            ReportSummaryCalculator.calculate(lenient, RunInfo("1"), options, 0)
                .zoneOfPain.map { it.packageName } shouldContain "c.dto"
        }

        test("most dependent ranks by Ce among packages of at least three classes, with the cycles beside it") {
            val dependent = lists().mostDependent

            dependent.map { it.packageName to it.efferent } shouldBe
                listOf("d.orch" to 50, "i.core" to 3, "c.dto" to 2, "a.found" to 1)
            dependent.first().cycles shouldBe 0
            dependent.first().classes shouldBe 5
        }
    }
})
