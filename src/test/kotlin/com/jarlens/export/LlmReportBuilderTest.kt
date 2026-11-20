package com.jarlens.export

import com.jarlens.model.DependencyType
import com.jarlens.model.MethodKind
import com.jarlens.model.Package
import com.jarlens.model.Visibility
import com.jarlens.testdata.aClass
import com.jarlens.testdata.aDependency
import com.jarlens.testdata.aFieldRef
import com.jarlens.testdata.aMethod
import com.jarlens.testdata.aMethodCall
import com.jarlens.testdata.aPackage
import com.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class LlmReportBuilderTest : FunSpec({

    fun dependency(from: String, to: String) = aDependency(from, to, DependencyType.DEPENDENCY)
    fun methodCall(fromClass: String, fromMethod: String, toClass: String, toMethod: String) =
        aMethodCall(fromClass, fromMethod, toClass, toMethod, DependencyType.DEPENDENCY)

    fun buildReport(vararg packages: Package): com.jarlens.export.llm.LlmAnalysisReport {
        val result = anAnalysisResult(
            packages = packages.toList(),
            packageDependencies = emptyList(),
            cycles = emptyList(),
            classCycles = emptyList(),
            packageMetrics = emptyMap()
        )
        return LlmReportBuilder().build(result, "test.jar")
    }

    context("cycle severity (B18)") {
        test("class cycle severity uses the number of distinct classes, not the closed path size") {
            val result = anAnalysisResult(
                packages = emptyList(),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = listOf(
                    listOf("A", "B", "A"), // 2 classes -> LOW
                    listOf("A", "B", "C", "D", "A") // 4 classes -> MEDIUM
                ),
                packageMetrics = emptyMap()
            )

            val cycles = LlmReportBuilder().build(result, "test.jar").cycles.classCycles

            cycles.map { it.severity } shouldBe listOf(
                com.jarlens.model.findings.Severity.LOW,
                com.jarlens.model.findings.Severity.MEDIUM
            )
        }
    }

    context("ClassMetrics completeness") {
        test("includes wmc, lcom4, cbo, rfc, methodCount, Ca, Ce, instability, tcc") {
            val cls = aClass("com.A", emptyList(), emptySet(), emptySet())
            val report = buildReport(aPackage("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.wmc shouldBe 0
            metrics.lcom4 shouldBe 1
            metrics.cbo shouldBe 0
            metrics.rfc shouldBe 0
            metrics.methodCount shouldBe 0
            metrics.afferentCoupling shouldBe 0
            metrics.efferentCoupling shouldBe 0
            metrics.instability shouldBe null
            metrics.tcc shouldBe null // no instance fields: TCC undefined
        }

        test("includes averageMethodComplexity and maxMethodComplexity") {
            val cls = aClass("com.A", emptyList(), emptySet(), emptySet())
            val report = buildReport(aPackage("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.averageMethodComplexity shouldBe 0.0
            metrics.maxMethodComplexity shouldBe 0
        }

        test("includes averageMethodParameterCount and maxMethodParameterCount") {
            val cls = aClass("com.A", emptyList(), emptySet(), emptySet())
            val report = buildReport(aPackage("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.averageMethodParameterCount shouldBe 0.0
            metrics.maxMethodParameterCount shouldBe 0
        }

        test("includes totalInstructionCount") {
            val cls = aClass("com.A", emptyList(), emptySet(), emptySet())
            val report = buildReport(aPackage("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.totalInstructionCount shouldBe 0
        }

        test("includes maxMethodStack and maxMethodLocals") {
            val methods = listOf(
                aMethod("a", "()V", maxStack = 5, maxLocals = 2),
                aMethod("b", "()V", maxStack = 3, maxLocals = 4)
            )
            val cls = aClass("com.A", methods, emptySet(), emptySet())
            val report = buildReport(aPackage("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.maxMethodStack shouldBe 5
            metrics.maxMethodLocals shouldBe 4
        }

        test("includes publicMethodCount") {
            val methods = listOf(
                aMethod("pub", "()V", visibility = Visibility.PUBLIC),
                aMethod("priv", "()V", visibility = Visibility.PRIVATE)
            )
            val cls = aClass("com.A", methods, emptySet(), emptySet())
            val report = buildReport(aPackage("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.publicMethodCount shouldBe 1
        }

        test("includes internalCoupling") {
            val call = methodCall("com.A", "caller()V", "com.A", "callee()V")
            val method = aMethod("caller", "()V", outgoingCalls = setOf(call))
            val cls = aClass("com.A", listOf(method), emptySet(), emptySet())
            val report = buildReport(aPackage("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.internalCoupling shouldBe 1
        }

        test("includes dit and noc") {
            val cls = aClass(
                "com.Child",
                emptyList(),
                emptySet(),
                emptySet(),
                depthOfInheritance = 3,
                numberOfChildren = 2
            )
            val report = buildReport(aPackage("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.dit shouldBe 3
            metrics.noc shouldBe 2
        }

        test("rfc counts methods plus distinct external method calls") {
            val call1 = methodCall("com.A", "m1()V", "com.Other", "doWork()V")
            val call2 = methodCall("com.A", "m2()V", "com.Other", "doWork()V") // same external method
            val method1 = aMethod("m1", "()V", outgoingCalls = setOf(call1))
            val method2 = aMethod("m2", "()V", outgoingCalls = setOf(call2))
            val cls = aClass("com.A", listOf(method1, method2), emptySet(), emptySet())
            val report = buildReport(aPackage("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            // RFC = 2 methods + 1 distinct external call (doWork deduplicated)
            metrics.rfc shouldBe 3
        }

        test("cbo counts distinct coupled classes from both directions") {
            val cls = aClass(
                "com.B",
                methods = emptyList(),
                incomingDependencies = setOf(dependency("com.A", "com.B")),
                outgoingDependencies = setOf(dependency("com.B", "com.C"))
            )
            val report = buildReport(aPackage("com.pkg", listOf(cls)))

            report.packages[0].classes[0].metrics.cbo shouldBe 2 // com.A + com.C
        }

        test("cbo counts shared partner once when in both incoming and outgoing") {
            val cls = aClass(
                "com.B",
                methods = emptyList(),
                incomingDependencies = setOf(dependency("com.A", "com.B")),
                outgoingDependencies = setOf(dependency("com.B", "com.A"))
            )
            val report = buildReport(aPackage("com.pkg", listOf(cls)))

            // com.A appears in both directions → counted once
            report.packages[0].classes[0].metrics.cbo shouldBe 1
        }
    }

    context("MethodMetrics completeness") {
        test("includes switchCaseCount, distinctCalledClasses and isLambda") {
            val method = aMethod(
                "lambda\$run\$0",
                "()V",
                outgoingCalls = setOf(
                    methodCall("com.A", "lambda\$run\$0()V", "com.B", "b()V"),
                    methodCall("com.A", "lambda\$run\$0()V", "com.B", "c()V"),
                    methodCall("com.A", "lambda\$run\$0()V", "com.C", "d()V")
                ),
                switchCaseCount = 5
            )
            val cls = aClass("com.A", listOf(method), emptySet(), emptySet())
            val report = buildReport(aPackage("com.pkg", listOf(cls)))
            val methodReport = report.packages[0].classes[0].methods.single()

            methodReport.metrics.switchCaseCount shouldBe 5
            methodReport.metrics.distinctCalledClasses shouldBe 2
            methodReport.isLambda shouldBe true
        }
    }

    context("method kinds") {
        test("method report carries the kind") {
            val method = aMethod("getA", "()I", kind = MethodKind.GETTER)
            val cls = aClass("com.A", listOf(method), emptySet(), emptySet())
            val report = buildReport(aPackage("com.pkg", listOf(cls)))

            report.packages[0].classes[0].methods.single().kind shouldBe "GETTER"
        }

        test("class metrics carry kind counts and ratios, null when undefined") {
            val methods = listOf(
                aMethod("getA", "()I", instructionCount = 3, kind = MethodKind.GETTER),
                aMethod("run", "()V", instructionCount = 4, kind = MethodKind.DELEGATE),
                aMethod("compute", "()V", instructionCount = 9, kind = MethodKind.OTHER),
                aMethod("other", "()V", instructionCount = 9, kind = MethodKind.OTHER)
            )
            val cls = aClass("com.A", methods, emptySet(), emptySet())
            val empty = aClass("com.B", emptyList(), emptySet(), emptySet())
            val classes = buildReport(aPackage("com.pkg", listOf(cls, empty))).packages[0].classes

            val metrics = classes.single { it.name == "com.A" }.metrics
            metrics.getterCount shouldBe 1
            metrics.delegateCount shouldBe 1
            metrics.setterCount shouldBe 0
            metrics.factoryCount shouldBe 0
            metrics.constructorCount shouldBe 0
            metrics.accessorRatio shouldBe 0.25
            metrics.delegationRatio shouldBe 0.25
            classes.single { it.name == "com.B" }.metrics.accessorRatio shouldBe null
        }
    }

    context("ATFD") {
        test("method and class metrics carry ATFD") {
            val bean = aFieldRef("com.Bean", "x")
            val other = aFieldRef("com.Other", "y")
            val methods = listOf(
                aMethod("a", "()V", foreignDataAccesses = setOf(bean, other)),
                aMethod("b", "()V", foreignDataAccesses = setOf(bean))
            )
            val classReport = buildReport(aPackage("com.pkg", listOf(aClass("com.A", methods, emptySet(), emptySet()))))
                .packages[0].classes[0]

            classReport.methods.single { it.name == "a" }.metrics.atfd shouldBe 2
            classReport.metrics.atfd shouldBe 2
            classReport.metrics.atfdClasses shouldBe 2
        }
    }

    context("PackageMetrics completeness") {
        test("includes internalDependencies") {
            val report = buildReport(aPackage("com.pkg", emptyList()))
            val metrics = report.packages[0].metrics

            metrics.internalDependencies shouldBe 0
        }

        test("includes averageClassWMC and maxClassWMC") {
            val report = buildReport(aPackage("com.pkg", emptyList()))
            val metrics = report.packages[0].metrics

            metrics.averageClassWMC shouldBe 0.0
            metrics.maxClassWMC shouldBe 0
        }

        test("includes averageClassLCOM4") {
            val report = buildReport(aPackage("com.pkg", emptyList()))
            val metrics = report.packages[0].metrics

            metrics.averageClassLCOM4 shouldBe 0.0
        }

        test("includes maxMethodComplexity") {
            val report = buildReport(aPackage("com.pkg", emptyList()))
            val metrics = report.packages[0].metrics

            metrics.maxMethodComplexity shouldBe 0
        }

        test("includes totalInstructionCount, averageInstructionCount, maxInstructionCount") {
            val report = buildReport(aPackage("com.pkg", emptyList()))
            val metrics = report.packages[0].metrics

            metrics.totalInstructionCount shouldBe 0
            metrics.averageInstructionCount shouldBe 0.0
            metrics.maxInstructionCount shouldBe 0
        }

        test("includes publicClassCount") {
            val pkg = aPackage(
                "com.pkg",
                listOf(
                    aClass("com.pkg.A", emptyList(), emptySet(), emptySet(), visibility = Visibility.PUBLIC),
                    aClass("com.pkg.B", emptyList(), emptySet(), emptySet(), visibility = Visibility.PRIVATE)
                )
            )
            val report = buildReport(pkg)
            val metrics = report.packages[0].metrics

            metrics.publicClassCount shouldBe 1
        }
    }

    context("MethodMetrics completeness") {
        test("includes fanIn and fanOut") {
            val call = methodCall("com.Other", "caller()V", "com.A", "target()V")
            val method = aMethod("target", "()V", incomingCalls = setOf(call))
            val cls = aClass("com.A", listOf(method), emptySet(), emptySet())
            val report = buildReport(aPackage("com.pkg", listOf(cls)))
            val methodMetrics = report.packages[0].classes[0].methods[0].metrics

            methodMetrics.fanIn shouldBe 1
            methodMetrics.fanOut shouldBe 0
        }

        test("includes couplingFactor as null when no calls") {
            val method = aMethod("isolated", "()V")
            val cls = aClass("com.A", listOf(method), emptySet(), emptySet())
            val report = buildReport(aPackage("com.pkg", listOf(cls)))
            val methodMetrics = report.packages[0].classes[0].methods[0].metrics

            methodMetrics.couplingFactor shouldBe null
        }

        test("includes couplingFactor as non-null when calls exist") {
            val inCall = methodCall("com.Other", "caller()V", "com.A", "target()V")
            val outCall = methodCall("com.A", "target()V", "com.Third", "helper()V")
            val method = aMethod(
                "target",
                "()V",
                incomingCalls = setOf(inCall),
                outgoingCalls = setOf(outCall)
            )
            val cls = aClass("com.A", listOf(method), emptySet(), emptySet())
            val report = buildReport(aPackage("com.pkg", listOf(cls)))
            val methodMetrics = report.packages[0].classes[0].methods[0].metrics

            methodMetrics.couplingFactor shouldNotBe null
        }

        test("includes maxStack and maxLocals in method metrics") {
            val method = aMethod("compute", "()V", maxStack = 6, maxLocals = 3)
            val cls = aClass("com.A", listOf(method), emptySet(), emptySet())
            val report = buildReport(aPackage("com.pkg", listOf(cls)))
            val methodMetrics = report.packages[0].classes[0].methods[0].metrics

            methodMetrics.maxStack shouldBe 6
            methodMetrics.maxLocals shouldBe 3
        }
    }
})
