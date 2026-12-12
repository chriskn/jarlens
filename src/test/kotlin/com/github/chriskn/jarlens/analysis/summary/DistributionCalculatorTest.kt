package com.github.chriskn.jarlens.analysis.summary

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.code.MethodKind
import com.github.chriskn.jarlens.model.summary.Distributions
import com.github.chriskn.jarlens.model.summary.MetricDistribution
import com.github.chriskn.jarlens.model.summary.PercentileInterval
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe

/**
 * The distributions of the summary on a small hand-built JAR. The expected numbers were worked out by hand:
 *
 * | class | kind | methods (cc, instructions) | WMC | instructions | Ce | CBO |
 * |---|---|---|---|---|---|---|
 * | A | Class | m1 (4, 40), m2 (6, 60) | 10 | 100 | 2 (B, C) | 2 |
 * | B | Class | constructor (1, 5), run (12, 100) | 13 | 105 | 0 | 1 (A) |
 * | C | FileFacade | run (2, 10), a lambda (3, 30) | 5 | 40 | 1 (D) | 2 (A, D) |
 * | D | DataClass | a getter (1, 5) | 1 | 5 | 0 | 1 (C) |
 * | E | Abstract | an abstract method (1, 0), work (20, 80), a getter (1, 4) | 22 | 84 | 0 | 0 |
 * | F | Interface | an abstract method (1, 0) | 1 | 0 | 0 | 0 |
 *
 * Logic classes (Class, Object, FileFacade, Abstract): A, B, C, E. Methods of the logic classes without lambdas,
 * generated methods, getters, setters and bodiless methods: m1, m2, the constructor, run of B, run of C and work.
 */
class DistributionCalculatorTest : FunSpec({

    fun hand(): List<com.github.chriskn.jarlens.model.code.Package> {
        val a = aClass(
            "app.A",
            listOf(
                aMethod("m1", cyclomaticComplexity = 4, instructionCount = 40),
                aMethod("m2", cyclomaticComplexity = 6, instructionCount = 60)
            ),
            outgoingDependencies = setOf(aDependency("app.A", "app.B"), aDependency("app.A", "app.C"))
        )
        val b = aClass(
            "app.B",
            listOf(
                aMethod("<init>", cyclomaticComplexity = 1, instructionCount = 5, kind = MethodKind.CONSTRUCTOR),
                aMethod("run", cyclomaticComplexity = 12, instructionCount = 100)
            )
        )
        val c = aClass(
            "app.C",
            listOf(
                aMethod("run", cyclomaticComplexity = 2, instructionCount = 10),
                aMethod("lambda\$run\$0", cyclomaticComplexity = 3, instructionCount = 30)
            ),
            kind = ClassKind.FILE_FACADE,
            outgoingDependencies = setOf(aDependency("app.C", "app.D"))
        )
        val d = aClass(
            "app.D",
            listOf(aMethod("getX", "()I", cyclomaticComplexity = 1, instructionCount = 5, kind = MethodKind.GETTER)),
            kind = ClassKind.DATA_CLASS
        )
        val e = aClass(
            "app.E",
            listOf(
                aMethod("abs", cyclomaticComplexity = 1, instructionCount = 0, hasBody = false),
                aMethod("work", cyclomaticComplexity = 20, instructionCount = 80),
                aMethod("getY", "()I", cyclomaticComplexity = 1, instructionCount = 4, kind = MethodKind.GETTER)
            ),
            isAbstract = true,
            kind = ClassKind.ABSTRACT
        )
        val f = aClass(
            "app.F",
            listOf(aMethod("call", cyclomaticComplexity = 1, instructionCount = 0, hasBody = false)),
            isInterface = true,
            kind = ClassKind.INTERFACE
        )
        return listOf(aPackage("app", listOf(a, b, c, d, e, f)))
    }

    fun resultOf(yaml: String? = null): AnalysisResult.Success {
        val packages = hand()
        return if (yaml == null) {
            anAnalysisResult(packages)
        } else {
            anAnalysisResult(
                packages,
                thresholds = ThresholdLoader.defaults().overriddenBy(ThresholdLoader.parse(yaml, "t.yaml"))
            )
        }
    }

    fun distributions(yaml: String? = null): Distributions = DistributionCalculator.calculate(resultOf(yaml))

    fun Distributions.cls(name: String): MetricDistribution = classMetrics.getValue(name)

    fun MetricDistribution.value(name: String): Double = checkNotNull(percentiles.getValue(name)).value

    val tolerance = 1e-9

    context("the population") {
        test("counts the classes and the instructions of all and of the logic classes") {
            val population = distributions().population

            population.classes shouldBe 6
            population.logicClasses shouldBe 4
            population.instructions shouldBe 334
            population.logicInstructions shouldBe 329
        }

        test("names the logic kinds in the order of the kinds") {
            distributions().population.logicKinds shouldBe listOf("FileFacade", "Object", "Abstract", "Class")
        }

        test("counts the methods of the population and states the rule") {
            val population = distributions().population

            population.methods shouldBe 6
            population.methodRule shouldBe
                "methods of the logic classes, without lambda, generated, bodiless, getter, setter"
        }

        test("echoes the settings of the run") {
            val result = distributions()

            result.percentileMethod shouldBe "linear interpolation (type 7)"
            result.confidence shouldBe 0.95
            result.minN shouldBe 30
        }
    }

    context("the class metrics") {
        test("WMC: the percentiles over the logic classes (5, 10, 13, 22)") {
            val wmc = distributions().cls("wmc")

            wmc.n shouldBe 4
            wmc.value("p50") shouldBe (11.5 plusOrMinus tolerance)
            wmc.value("p75") shouldBe (15.25 plusOrMinus tolerance)
            wmc.value("p90") shouldBe (19.3 plusOrMinus tolerance)
            wmc.max shouldBe 22.0
        }

        test("Ce: 2, 0, 1, 0 over the logic classes") {
            val ce = distributions().cls("ce")

            ce.n shouldBe 4
            ce.value("p50") shouldBe (0.5 plusOrMinus tolerance)
            ce.value("p75") shouldBe (1.25 plusOrMinus tolerance)
            ce.value("p90") shouldBe (1.7 plusOrMinus tolerance)
            ce.max shouldBe 2.0
        }

        test("CBO: 2, 1, 2, 0 over the logic classes") {
            val cbo = distributions().cls("cbo")

            cbo.value("p50") shouldBe (1.5 plusOrMinus tolerance)
            cbo.value("p75") shouldBe (2.0 plusOrMinus tolerance)
            cbo.value("p90") shouldBe (2.0 plusOrMinus tolerance)
            cbo.max shouldBe 2.0
        }

        test("only p50, p75 and p90 are reported, in that order") {
            distributions().cls("wmc").percentiles.keys.toList() shouldBe listOf("p50", "p75", "p90")
        }

        test("a percentile carries its interval; four classes cannot bound the median") {
            checkNotNull(distributions().cls("wmc").percentiles["p50"]).interval shouldBe
                PercentileInterval(5.0, 22.0, true, true)
        }

        test("the class metrics are the three of the requirements") {
            distributions().classMetrics.keys.toList() shouldBe listOf("wmc", "cbo", "ce")
        }
    }

    context("the method metric") {
        test("cyclomatic complexity of the methods of the population: 1, 2, 4, 6, 12, 20") {
            val cc = distributions().methodMetrics.getValue("cc")

            cc.n shouldBe 6
            cc.value("p75") shouldBe (10.5 plusOrMinus tolerance)
            cc.value("p90") shouldBe (16.0 plusOrMinus tolerance)
            cc.max shouldBe 20.0
        }

        test("has no p50: it is 1 for nearly every service") {
            distributions().methodMetrics.getValue("cc").percentiles.keys.toList() shouldBe listOf("p75", "p90")
        }

        test("an empty method exclusion keeps every method of the logic classes") {
            val population = distributions("distributions:\n  methodExclude: []\n").population

            population.methods shouldBe 9
            population.methodRule shouldBe "all methods of the logic classes"
        }

        test("excluding only constructors leaves lambdas, getters and bodiless methods in") {
            val result = distributions("distributions:\n  methodExclude: [constructor]\n")

            result.population.methods shouldBe 8
            result.population.methodRule shouldBe "methods of the logic classes, without constructor"
            result.methodMetrics.getValue("cc").n shouldBe 8
        }
    }

    context("the histogram") {
        val bins = distributions().bins

        fun MetricDistribution.counts() = bins.map { it.from }.zip(histogram).filter { it.second > 0 }.toMap()

        test("the bins are fixed: from 0 up, the last one open") {
            bins.map { it.from } shouldBe listOf(0, 1, 2, 3, 5, 10, 15, 20, 30, 50, 100, 200)
            bins.map { it.to } shouldBe listOf(0, 1, 2, 4, 9, 14, 19, 29, 49, 99, 199, null)
            distributions().cls("wmc").histogram.size shouldBe bins.size
        }

        test("WMC of 10, 13, 5 and 22 fall in the bins 10-14 (two), 5-9 and 20-29") {
            distributions().cls("wmc").counts() shouldBe mapOf(5 to 1, 10 to 2, 20 to 1)
        }

        test("method CC of 4, 6, 1, 12, 2 and 20 add up to the six methods") {
            val cc = distributions().methodMetrics.getValue("cc")

            cc.counts() shouldBe mapOf(1 to 1, 2 to 1, 3 to 1, 5 to 1, 10 to 1, 20 to 1)
            cc.histogram.sum() shouldBe cc.n
        }

        test("an empty population has no bins") {
            val result = DistributionCalculator.calculate(anAnalysisResult(emptyList()))

            result.cls("wmc").histogram shouldBe emptyList()
        }
    }

    context("the limits and the shares above them") {
        test("the limits are the acceptable ranges of the thresholds") {
            val result = distributions()

            result.cls("wmc").limit shouldBe 100.0
            result.cls("cbo").limit shouldBe 10.0
            result.methodMetrics.getValue("cc").limit shouldBe 15.0
        }

        test("Ce has no limit, so no shares") {
            val ce = distributions().cls("ce")

            ce.limit shouldBe null
            ce.shareAbove shouldBe null
            ce.instructionShareAbove shouldBe null
        }

        test("no class is above the default WMC limit") {
            val wmc = distributions().cls("wmc")

            wmc.shareAbove shouldBe 0.0
            wmc.instructionShareAbove shouldBe 0.0
        }

        test("method CC above a limit of 10: 12 and 20 are 2 of 6 methods and 180 of 295 instructions") {
            val cc = distributions("cyclomaticComplexity:\n  acceptable: \"<= 10\"\n").methodMetrics.getValue("cc")

            cc.shareAbove!! shouldBe (100.0 * 2 / 6 plusOrMinus tolerance)
            cc.instructionShareAbove!! shouldBe (100.0 * 180 / 295 plusOrMinus tolerance)
        }

        test("a changed limit changes the limit and the shares, and nothing else") {
            val before = distributions()
            val after = distributions("weightedMethodsPerClass:\n  acceptable: \"<= 15\"\n")

            val wmc = after.cls("wmc")
            wmc.limit shouldBe 15.0
            wmc.shareAbove!! shouldBe (25.0 plusOrMinus tolerance)
            wmc.instructionShareAbove!! shouldBe (100.0 * 84 / 329 plusOrMinus tolerance)
            wmc.copy(limit = 100.0, shareAbove = 0.0, instructionShareAbove = 0.0) shouldBe before.cls("wmc")
            after.copy(classMetrics = before.classMetrics) shouldBe before
        }

        test("a limit that is a range uses its lower end, and a value inside the range is not above it") {
            val yaml = "couplingBetweenObjects:\n  acceptable: \"between 0 and 1\"\n"
            val between = ThresholdLoader.parse(yaml, "t.yaml")
            val result = DistributionCalculator.calculate(
                resultOf().copy(thresholds = ThresholdLoader.defaults().overriddenBy(between))
            )

            result.cls("cbo").limit shouldBe 0.0
            result.cls("cbo").shareAbove!! shouldBe (50.0 plusOrMinus tolerance)
        }
    }

    context("the small population flag") {
        test("is set below minN and not at minN") {
            val result = distributions("distributions:\n  minN: 6\n")

            result.minN shouldBe 6
            result.cls("wmc").lowN shouldBe true // 4 classes
            result.methodMetrics.getValue("cc").lowN shouldBe false // 6 methods
        }

        test("the default minN of 30 flags this JAR") {
            distributions().cls("wmc").lowN shouldBe true
        }
    }

    context("the settings of the file") {
        test("other logic kinds change the population and its counts") {
            val result = distributions("distributions:\n  logicKinds: [Class, DataClass]\n")

            result.population.logicClasses shouldBe 3
            result.population.logicInstructions shouldBe 210
            result.population.logicKinds shouldBe listOf("DataClass", "Class")
            result.cls("wmc").n shouldBe 3
        }

        test("a lower confidence level gives narrower intervals") {
            val narrow = checkNotNull(
                distributions("distributions:\n  confidence: 0.1\n").cls("wmc").percentiles["p50"]
            )
            val wide = checkNotNull(distributions().cls("wmc").percentiles["p50"])

            narrow.value shouldBe wide.value
            (narrow.interval.hi - narrow.interval.lo < wide.interval.hi - wide.interval.lo) shouldBe true
        }

        test("a thresholds object without the settings uses the bundled ones") {
            val result = resultOf().copy(thresholds = ThresholdConfig(emptyMap()))

            DistributionCalculator.calculate(result).population.logicClasses shouldBe 4
        }
    }

    context("an empty population") {
        test("gives n 0 and no statistics, never an error") {
            val result = distributions("distributions:\n  logicKinds: [Annotation]\n")

            result.population.logicClasses shouldBe 0
            result.population.logicInstructions shouldBe 0
            result.population.methods shouldBe 0
            result.classMetrics.values.forEach { metric ->
                metric.n shouldBe 0
                metric.lowN shouldBe true
                metric.max shouldBe null
                metric.percentiles.values.forEach { it shouldBe null }
                metric.shareAbove shouldBe null
                metric.instructionShareAbove shouldBe null
            }
            result.methodMetrics.getValue("cc").n shouldBe 0
            result.cls("wmc").limit shouldBe 100.0
        }

        test("a JAR without classes") {
            val result = DistributionCalculator.calculate(anAnalysisResult(emptyList()))

            result.population.classes shouldBe 0
            result.cls("wmc").n shouldBe 0
        }

        test("a population without instructions has no instruction share") {
            val onlyAbstract = anAnalysisResult(
                listOf(
                    aPackage(
                        "app",
                        listOf(
                            aClass(
                                "app.Abs",
                                listOf(aMethod("m", cyclomaticComplexity = 40, instructionCount = 0, hasBody = false)),
                                isAbstract = true,
                                kind = ClassKind.ABSTRACT
                            )
                        )
                    )
                ),
                thresholds = ThresholdLoader.defaults().overriddenBy(
                    ThresholdLoader.parse("weightedMethodsPerClass:\n  acceptable: \"<= 10\"\n", "t.yaml")
                )
            )

            val wmc = DistributionCalculator.calculate(onlyAbstract).cls("wmc")

            wmc.shareAbove shouldBe 100.0
            wmc.instructionShareAbove shouldBe null
        }
    }

    context("every method type can be excluded on its own") {
        val methods = listOf(
            aMethod("<init>", kind = MethodKind.CONSTRUCTOR),
            aMethod("getX", "()I", kind = MethodKind.GETTER),
            aMethod("setX", "(I)V", kind = MethodKind.SETTER),
            aMethod("of", kind = MethodKind.FACTORY),
            aMethod("fwd", kind = MethodKind.DELEGATE),
            aMethod("lambda\$run\$0"),
            aMethod("gen", isGenerated = true),
            aMethod("abs", hasBody = false),
            aMethod("work")
        )
        val packages = listOf(aPackage("app", listOf(aClass("app.K", methods))))

        fun methodsAfterExcluding(type: String): Int = DistributionCalculator.calculate(
            anAnalysisResult(
                packages,
                thresholds = ThresholdLoader.defaults().overriddenBy(
                    ThresholdLoader.parse("distributions:\n  methodExclude: [$type]\n", "t.yaml")
                )
            )
        ).population.methods

        listOf("constructor", "getter", "setter", "factory", "delegate", "lambda", "generated", "bodiless")
            .forEach { type ->
                test("excluding $type removes exactly one of nine methods") {
                    methodsAfterExcluding(type) shouldBe 8
                }
            }
    }

    test("a thresholds object without an acceptable range for a metric has no limit") {
        val result = resultOf().copy(thresholds = ThresholdConfig(emptyMap()))

        val wmc = DistributionCalculator.calculate(result).cls("wmc")

        wmc.limit shouldBe null
        wmc.shareAbove shouldBe null
        wmc.instructionShareAbove shouldBe null
    }

    test("the same input gives the same distributions") {
        distributions() shouldBe distributions()
    }
})
