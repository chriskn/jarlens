package com.github.chriskn.jarlens.analysis.summary

import com.github.chriskn.jarlens.analysis.thresholds.ThresholdLoader
import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.summary.ReviewCandidate
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

/** The review candidates: classes that deserve a human look, picked by the rules of the thresholds, never a verdict. */
class ReviewCandidateCalculatorTest : FunSpec({

    fun method(name: String, cc: Int, locals: Int = 0, line: Int? = null): Method =
        aMethod(name, cyclomaticComplexity = cc, maxLocals = locals, firstLine = line, instructionCount = cc * 10)

    /** A class with one method of complexity [cc] and [locals] slots, and two small ones. */
    fun cls(
        name: String,
        cc: Int,
        locals: Int,
        kind: ClassKind = ClassKind.CLASS,
        usedBy: Int = 0
    ): Class = aClass(
        name,
        listOf(method("hot", cc, locals, line = 12)) + (1..2).map { method("small$it", 1) },
        incomingDependencies = (1..usedBy).map { aDependency("com.user.U$it", name) }.toSet(),
        kind = kind
    )

    fun candidates(vararg classes: Class, thresholds: ThresholdConfig? = null): List<ReviewCandidate> {
        val result = anAnalysisResult(packages = listOf(aPackage("com.example", classes.toList())))
        return ReviewCandidateCalculator.calculate(thresholds?.let { result.copy(thresholds = it) } ?: result)
    }

    context("a dominant method") {
        test("a method of CC 20 or more that is a hotspot (CC 15, 16 local slots) makes the class a candidate") {
            val found = candidates(cls("com.example.Selector", cc = 34, locals = 22)).single()

            found.className shouldBe "com.example.Selector"
            found.type shouldBe "dominant method"
            found.reasons shouldBe listOf("maxCc=34", "topMethodMaxLocals=22")
        }

        test("the hotspot filter: a method with few local variables is a flat switch, not a candidate") {
            candidates(cls("com.example.Flat", cc = 34, locals = 10)).shouldBeEmpty()
            candidates(cls("com.example.Edge", cc = 34, locals = 15)).shouldBeEmpty()
            candidates(cls("com.example.Hot", cc = 34, locals = 16)).size shouldBe 1
        }

        test("a complexity under 20 is not enough") {
            candidates(cls("com.example.Small", cc = 19, locals = 40)).shouldBeEmpty()
            candidates(cls("com.example.Limit", cc = 20, locals = 16)).size shouldBe 1
        }
    }

    context("a broad class") {
        fun broad(name: String, methods: Int, ccEach: Int, kind: ClassKind = ClassKind.CLASS) =
            aClass(name, (1..methods).map { method("m$it", ccEach, locals = 2) }, kind = kind)

        test("WMC of 100 with 40 methods, without a hotspot: broad") {
            val found = candidates(broad("com.example.CheckUtil", methods = 45, ccEach = 3)).single()

            found.type shouldBe "broad"
            found.reasons shouldBe listOf("wmc=135", "methodCount=45")
        }

        test("both limits are needed") {
            candidates(broad("com.example.Few", methods = 39, ccEach = 3)).shouldBeEmpty() // WMC 117, 39 methods
            candidates(broad("com.example.Light", methods = 45, ccEach = 2)).shouldBeEmpty() // WMC 90
        }

        test("a class that is broad and has a dominant method is both") {
            val methods = listOf(method("hot", 30, locals = 20)) + (1..44).map { method("m$it", 3, locals = 2) }

            val found = candidates(aClass("com.example.Both", methods)).single()

            found.type shouldBe "both"
            found.reasons shouldBe listOf("maxCc=30", "topMethodMaxLocals=20", "wmc=162", "methodCount=45")
        }
    }

    context("what a candidate says about the class") {
        val selector = aClass(
            "com.example.Selector",
            listOf(method("hot", 34, 22, line = 12), method("small", 1)),
            incomingDependencies = (1..3).map { aDependency("com.user.U$it", "com.example.Selector") }.toSet(),
            frameworkInstantiated = listOf("annotation:Entity")
        )
        val found = candidates(selector).single()

        test("package, kind and the top method with its first line and locals") {
            found.packageName shouldBe "com.example"
            found.kind shouldBe "Class"
            found.topMethod.name shouldBe "hot"
            found.topMethod.descriptor shouldBe "()V"
            found.topMethod.cyclomaticComplexity shouldBe 34
            found.topMethod.firstLine shouldBe 12
            found.topMethod.maxLocals shouldBe 22
        }

        test("Ca, CBO, LCOM4 and how a framework creates the class, to join with classes.csv") {
            found.afferent shouldBe 3
            found.frameworkInstantiated shouldBe listOf("annotation:Entity")
            (found.cbo >= 0) shouldBe true
            (found.lcom4 >= 0) shouldBe true
        }

        test("the impact is the complexity weighted by the users of the class") {
            found.impact shouldBe 34 * (1 + 3)
        }
    }

    context("which classes are skipped, and the order") {
        test("a class of a kind whose God class violation is expected is skipped") {
            candidates(cls("com.example.Dto", cc = 34, locals = 22, kind = ClassKind.DATA_CLASS)).shouldBeEmpty()
            candidates(cls("com.example.Color", cc = 34, locals = 22, kind = ClassKind.ENUM)).shouldBeEmpty()
        }

        test("a class that is big but not coupled stays a candidate: that is what the list is for") {
            candidates(cls("com.example.Big", cc = 34, locals = 22)).size shouldBe 1
        }

        test("the heavily used classes come first: complexity times (1 + Ca), then by name") {
            val found = candidates(
                cls("com.example.Quiet", cc = 40, locals = 20), // 40
                cls("com.example.Used", cc = 25, locals = 20, usedBy = 4), // 125
                cls("com.example.AlsoQuiet", cc = 40, locals = 20) // 40, after Quiet by name
            )

            found.map { it.className } shouldBe listOf("com.example.Used", "com.example.AlsoQuiet", "com.example.Quiet")
        }

        test("broad classes are ranked by WMC, after the dominant ones, which are ranked by impact") {
            fun broad(name: String, methods: Int, ccEach: Int) =
                aClass(name, (1..methods).map { method("m$it", ccEach, locals = 2) })

            val found = candidates(
                broad("com.example.Wide", methods = 40, ccEach = 3), // WMC 120
                cls("com.example.Quiet", cc = 30, locals = 20), // impact 30
                broad("com.example.Widest", methods = 50, ccEach = 4), // WMC 200
                cls("com.example.Used", cc = 25, locals = 20, usedBy = 4) // impact 125
            )

            found.map { it.className } shouldBe listOf(
                "com.example.Used", "com.example.Quiet", "com.example.Widest", "com.example.Wide"
            )
            found.map { it.type } shouldBe listOf("dominant method", "dominant method", "broad", "broad")
            found.last().wmc shouldBe 120
        }

        test("a class that is both belongs to the dominant group and is ranked by impact") {
            val methods = listOf(method("hot", 30, locals = 20)) + (1..44).map { method("m$it", 3, locals = 2) }
            val found = candidates(
                aClass("com.example.Both", methods),
                aClass("com.example.Wide", (1..60).map { method("m$it", 4, locals = 2) }) // WMC 240, broad
            )

            found.map { it.className to it.type } shouldBe
                listOf("com.example.Both" to "both", "com.example.Wide" to "broad")
        }

        test("the number of rows applies to each group, so many broad classes cannot push out the dominant ones") {
            val one = ThresholdLoader.defaults()
                .overriddenBy(ThresholdLoader.parse("reviewCandidates:\n  rows: 2\n", "t.yaml"))
            val wide = (1..5).map { i ->
                aClass("com.example.Wide$i", (1..(40 + i)).map { method("m$it", 3, locals = 2) })
            }

            val found = candidates(
                *wide.toTypedArray(),
                cls("com.example.A", cc = 30, locals = 20),
                cls("com.example.B", cc = 31, locals = 20),
                cls("com.example.C", cc = 32, locals = 20),
                thresholds = one
            )

            found.map { it.className } shouldBe
                listOf("com.example.C", "com.example.B", "com.example.Wide5", "com.example.Wide4")
        }
        test("the list has the number of rows of the thresholds") {
            val one = ThresholdLoader.defaults()
                .overriddenBy(ThresholdLoader.parse("reviewCandidates:\n  rows: 1\n", "t.yaml"))

            candidates(
                cls("com.example.A", cc = 30, locals = 20),
                cls("com.example.B", cc = 31, locals = 20),
                thresholds = one
            ).map { it.className } shouldBe listOf("com.example.B")
        }

        test("a config without review rules lists no candidate") {
            candidates(cls("com.example.A", cc = 30, locals = 20), thresholds = ThresholdConfig(emptyMap()))
                .shouldBeEmpty()
        }

        context("the counts before the list is cut") {
            fun broad(name: String) = aClass(name, (1..45).map { method("m$it", 3, locals = 2) })

            val counted = anAnalysisResult(
                packages = listOf(
                    aPackage(
                        "com.example",
                        listOf(
                            cls("com.example.D1", cc = 30, locals = 20),
                            cls("com.example.D2", cc = 30, locals = 20),
                            broad("com.example.B1"),
                            aClass(
                                "com.example.Both",
                                listOf(method("hot", 30, locals = 20)) + (1..44).map { method("m$it", 3, locals = 2) }
                            ),
                            cls(
                                "com.example.Flat1",
                                cc = 90,
                                locals = 3
                            ), // a flat switch: dropped by the hotspot filter
                            cls("com.example.Flat2", cc = 25, locals = 15), // locals one short: dropped
                            cls("com.example.Small", cc = 19, locals = 30), // under the complexity: not even a method
                            cls("com.example.Dto", cc = 90, locals = 3, kind = ClassKind.DATA_CLASS) // skipped kind
                        )
                    )
                )
            )

            test("how many classes are dominant, broad and both") {
                val counts = ReviewCandidateCalculator.counts(counted)

                counts.dominant shouldBe 2
                counts.broad shouldBe 1
                counts.both shouldBe 1
            }

            test("how many classes the hotspot filter dropped: a flat method and no other reason to be listed") {
                ReviewCandidateCalculator.counts(counted).droppedByHotspotFilter shouldBe 2
            }

            test("a broad class with a flat top method is listed, so the filter did not drop it") {
                val flatBroad = aClass(
                    "com.example.FlatBroad",
                    listOf(method("hot", 90, locals = 3)) + (1..44).map { method("m$it", 3, locals = 2) }
                )
                val result = anAnalysisResult(packages = listOf(aPackage("com.example", listOf(flatBroad))))

                ReviewCandidateCalculator.counts(result).droppedByHotspotFilter shouldBe 0
                ReviewCandidateCalculator.calculate(result).single().type shouldBe "broad"
            }
        }
        test("a project without classes has no candidates") {
            ReviewCandidateCalculator.calculate(anAnalysisResult()).shouldBeEmpty()
        }
    }
})
