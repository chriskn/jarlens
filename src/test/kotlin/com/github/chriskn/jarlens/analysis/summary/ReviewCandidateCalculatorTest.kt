package com.github.chriskn.jarlens.analysis.summary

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

/**
 * The two lists of classes that are hard to read inside, the dominant methods and the broad classes: classes that
 * deserve a human look, picked by the rules of the thresholds, never a verdict.
 */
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

    fun resultOf(vararg classes: Class, thresholds: ThresholdConfig? = null) =
        anAnalysisResult(packages = listOf(aPackage("com.example", classes.toList())))
            .let { result -> thresholds?.let { result.copy(thresholds = it) } ?: result }

    /** The classes with a dominant method. */
    fun dominant(vararg classes: Class, thresholds: ThresholdConfig? = null, top: Int = 10): List<ReviewCandidate> =
        ReviewCandidateCalculator.dominantMethod(resultOf(*classes, thresholds = thresholds), top)

    /** The broad classes. */
    fun broadOf(vararg classes: Class, thresholds: ThresholdConfig? = null, top: Int = 10): List<ReviewCandidate> =
        ReviewCandidateCalculator.broad(resultOf(*classes, thresholds = thresholds), top)

    fun broad(name: String, methods: Int, ccEach: Int, kind: ClassKind = ClassKind.CLASS) =
        aClass(name, (1..methods).map { method("m$it", ccEach, locals = 2) }, kind = kind)

    context("a dominant method") {
        test("a method of CC 20 or more that passes the flat switch filter makes the class a candidate") {
            val found = dominant(cls("com.example.Selector", cc = 34, locals = 22)).single()

            found.className shouldBe "com.example.Selector"
            found.reasons shouldBe listOf("maxCc=34", "topMethodMaxLocals=22")
        }

        test("the flat switch filter: a method with few local variables is a flat switch, not a candidate") {
            dominant(cls("com.example.Flat", cc = 34, locals = 10)).shouldBeEmpty()
            dominant(cls("com.example.Edge", cc = 34, locals = 15)).shouldBeEmpty()
            dominant(cls("com.example.Hot", cc = 34, locals = 16)).size shouldBe 1
        }

        test("a complexity under 20 is not enough") {
            dominant(cls("com.example.Small", cc = 19, locals = 40)).shouldBeEmpty()
            dominant(cls("com.example.Limit", cc = 20, locals = 16)).size shouldBe 1
        }
    }

    context("a broad class") {
        test("WMC of 100 with 40 methods, without a dominant method: broad, and not dominant") {
            val classes = broad("com.example.CheckUtil", methods = 45, ccEach = 3)

            val found = broadOf(classes).single()

            found.reasons shouldBe listOf("wmc=135", "methodCount=45")
            dominant(classes).shouldBeEmpty()
        }

        test("both limits are needed") {
            broadOf(broad("com.example.Few", methods = 39, ccEach = 3)).shouldBeEmpty() // WMC 117, 39 methods
            broadOf(broad("com.example.Light", methods = 45, ccEach = 2)).shouldBeEmpty() // WMC 90
        }

        test("a class that is broad and has a dominant method is in both lists, with the reasons of each") {
            val methods = listOf(method("hot", 30, locals = 20)) + (1..44).map { method("m$it", 3, locals = 2) }
            val both = aClass("com.example.Both", methods)

            dominant(both).single().reasons shouldBe listOf("maxCc=30", "topMethodMaxLocals=20")
            broadOf(both).single().reasons shouldBe listOf("wmc=162", "methodCount=45")
        }
    }

    context("what a candidate says about the class") {
        val selector = aClass(
            "com.example.Selector",
            listOf(method("hot", 34, 22, line = 12), method("small", 1)),
            incomingDependencies = (1..3).map { aDependency("com.user.U$it", "com.example.Selector") }.toSet(),
            frameworkInstantiated = listOf("annotation:Entity")
        )
        val found = dominant(selector).single()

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
            dominant(cls("com.example.Dto", cc = 34, locals = 22, kind = ClassKind.DATA_CLASS)).shouldBeEmpty()
            dominant(cls("com.example.Color", cc = 34, locals = 22, kind = ClassKind.ENUM)).shouldBeEmpty()
            broadOf(broad("com.example.Wide", methods = 50, ccEach = 4, kind = ClassKind.DATA_CLASS)).shouldBeEmpty()
        }

        test("a class that is big but not coupled stays a candidate: that is what the list is for") {
            dominant(cls("com.example.Big", cc = 34, locals = 22)).size shouldBe 1
        }

        test("the dominant methods: the heavily used classes come first, complexity times (1 + Ca), then by name") {
            val found = dominant(
                cls("com.example.Quiet", cc = 40, locals = 20), // 40
                cls("com.example.Used", cc = 25, locals = 20, usedBy = 4), // 125
                cls("com.example.AlsoQuiet", cc = 40, locals = 20) // 40, after Quiet by name
            )

            found.map { it.className } shouldBe listOf("com.example.Used", "com.example.AlsoQuiet", "com.example.Quiet")
        }

        test("the broad classes are ranked by WMC") {
            val found = broadOf(
                broad("com.example.Wide", methods = 40, ccEach = 3), // WMC 120
                broad("com.example.Widest", methods = 50, ccEach = 4) // WMC 200
            )

            found.map { it.className } shouldBe listOf("com.example.Widest", "com.example.Wide")
            found.last().wmc shouldBe 120
        }

        test("top applies to each list, so many broad classes cannot push out the dominant ones") {
            val wide = (1..5).map { i ->
                aClass("com.example.Wide$i", (1..(40 + i)).map { method("m$it", 3, locals = 2) })
            }
            val classes = arrayOf(
                *wide.toTypedArray(),
                cls("com.example.A", cc = 30, locals = 20),
                cls("com.example.B", cc = 31, locals = 20),
                cls("com.example.C", cc = 32, locals = 20)
            )

            dominant(*classes, top = 2).map { it.className } shouldBe listOf("com.example.C", "com.example.B")
            broadOf(*classes, top = 2).map { it.className } shouldBe listOf("com.example.Wide5", "com.example.Wide4")
        }

        test("a list has the length of top") {
            dominant(
                cls("com.example.A", cc = 30, locals = 20),
                cls("com.example.B", cc = 31, locals = 20),
                top = 1
            ).map { it.className } shouldBe listOf("com.example.B")
        }

        test("a config without review rules lists no candidate") {
            val classes = arrayOf(cls("com.example.A", cc = 30, locals = 20), broad("com.example.B", 50, 4))

            dominant(*classes, thresholds = ThresholdConfig(emptyMap())).shouldBeEmpty()
            broadOf(*classes, thresholds = ThresholdConfig(emptyMap())).shouldBeEmpty()
        }

        context("the counts before the lists are cut") {
            val counted = anAnalysisResult(
                packages = listOf(
                    aPackage(
                        "com.example",
                        listOf(
                            cls("com.example.D1", cc = 30, locals = 20),
                            cls("com.example.D2", cc = 30, locals = 20),
                            broad("com.example.B1", 45, 3),
                            aClass(
                                "com.example.Both",
                                listOf(method("hot", 30, locals = 20)) + (1..44).map { method("m$it", 3, locals = 2) }
                            ),
                            cls(
                                "com.example.Flat1",
                                cc = 90,
                                locals = 3
                            ), // a flat switch: dropped as a flat switch
                            cls("com.example.Flat2", cc = 25, locals = 15), // locals one short: dropped
                            cls("com.example.Small", cc = 19, locals = 30), // under the complexity: not even a method
                            cls("com.example.Dto", cc = 90, locals = 3, kind = ClassKind.DATA_CLASS) // skipped kind
                        )
                    )
                )
            )

            test("how many classes are in each list: one that is both counts in both") {
                val counts = ReviewCandidateCalculator.counts(counted)

                counts.dominantMethod shouldBe 3 // D1, D2, Both
                counts.broad shouldBe 2 // B1, Both
            }

            test("how many classes the flat switch filter dropped: a flat method and no other reason to be listed") {
                ReviewCandidateCalculator.counts(counted).droppedAsFlatSwitch shouldBe 2
            }

            test("a broad class with a flat top method is listed, so the filter did not drop it") {
                val flatBroad = aClass(
                    "com.example.FlatBroad",
                    listOf(method("hot", 90, locals = 3)) + (1..44).map { method("m$it", 3, locals = 2) }
                )
                val result = resultOf(flatBroad)

                ReviewCandidateCalculator.counts(result).droppedAsFlatSwitch shouldBe 0
                ReviewCandidateCalculator.broad(result, 10).single().className shouldBe "com.example.FlatBroad"
                ReviewCandidateCalculator.dominantMethod(result, 10).shouldBeEmpty()
            }
        }

        test("a project without classes has no candidates") {
            ReviewCandidateCalculator.dominantMethod(anAnalysisResult(), 10).shouldBeEmpty()
            ReviewCandidateCalculator.broad(anAnalysisResult(), 10).shouldBeEmpty()
        }
    }
})
