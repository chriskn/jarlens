package com.jarlens.export

import com.jarlens.model.AnalysisResult
import com.jarlens.model.Class
import com.jarlens.model.Dependency
import com.jarlens.model.DependencyType
import com.jarlens.model.FieldRef
import com.jarlens.model.Method
import com.jarlens.model.MethodCall
import com.jarlens.model.MethodKind
import com.jarlens.model.Package
import com.jarlens.model.Visibility
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class LlmReportBuilderTest : FunSpec({

    fun dependency(from: String, to: String) = Dependency(from, to, DependencyType.DEPENDENCY)
    fun methodCall(fromClass: String, fromMethod: String, toClass: String, toMethod: String) =
        MethodCall(fromClass, fromMethod, toClass, toMethod, DependencyType.DEPENDENCY)

    fun buildReport(vararg packages: Package): com.jarlens.model.llm.LlmAnalysisReport {
        val result = AnalysisResult.Success(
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
            val result = AnalysisResult.Success(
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
                com.jarlens.model.llm.Severity.LOW,
                com.jarlens.model.llm.Severity.MEDIUM
            )
        }
    }

    context("ClassMetrics completeness") {
        test("includes wmc, lcom4, cbo, rfc, methodCount, Ca, Ce, instability, tcc") {
            val cls = Class("com.A", emptyList(), emptySet(), emptySet())
            val report = buildReport(Package("com.pkg", listOf(cls)))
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
            val cls = Class("com.A", emptyList(), emptySet(), emptySet())
            val report = buildReport(Package("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.averageMethodComplexity shouldBe 0.0
            metrics.maxMethodComplexity shouldBe 0
        }

        test("includes averageMethodParameterCount and maxMethodParameterCount") {
            val cls = Class("com.A", emptyList(), emptySet(), emptySet())
            val report = buildReport(Package("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.averageMethodParameterCount shouldBe 0.0
            metrics.maxMethodParameterCount shouldBe 0
        }

        test("includes totalInstructionCount") {
            val cls = Class("com.A", emptyList(), emptySet(), emptySet())
            val report = buildReport(Package("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.totalInstructionCount shouldBe 0
        }

        test("includes maxMethodStack and maxMethodLocals") {
            val methods = listOf(
                Method("a", "()V", maxStack = 5, maxLocals = 2),
                Method("b", "()V", maxStack = 3, maxLocals = 4)
            )
            val cls = Class("com.A", methods, emptySet(), emptySet())
            val report = buildReport(Package("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.maxMethodStack shouldBe 5
            metrics.maxMethodLocals shouldBe 4
        }

        test("includes publicMethodCount") {
            val methods = listOf(
                Method("pub", "()V", visibility = Visibility.PUBLIC),
                Method("priv", "()V", visibility = Visibility.PRIVATE)
            )
            val cls = Class("com.A", methods, emptySet(), emptySet())
            val report = buildReport(Package("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.publicMethodCount shouldBe 1
        }

        test("includes internalCoupling") {
            val call = methodCall("com.A", "caller()V", "com.A", "callee()V")
            val method = Method("caller", "()V", outgoingCalls = setOf(call))
            val cls = Class("com.A", listOf(method), emptySet(), emptySet())
            val report = buildReport(Package("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.internalCoupling shouldBe 1
        }

        test("includes dit and noc") {
            val cls = Class(
                "com.Child",
                emptyList(),
                emptySet(),
                emptySet(),
                depthOfInheritance = 3,
                numberOfChildren = 2
            )
            val report = buildReport(Package("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            metrics.dit shouldBe 3
            metrics.noc shouldBe 2
        }

        test("rfc counts methods plus distinct external method calls") {
            val call1 = methodCall("com.A", "m1()V", "com.Other", "doWork()V")
            val call2 = methodCall("com.A", "m2()V", "com.Other", "doWork()V") // same external method
            val method1 = Method("m1", "()V", outgoingCalls = setOf(call1))
            val method2 = Method("m2", "()V", outgoingCalls = setOf(call2))
            val cls = Class("com.A", listOf(method1, method2), emptySet(), emptySet())
            val report = buildReport(Package("com.pkg", listOf(cls)))
            val metrics = report.packages[0].classes[0].metrics

            // RFC = 2 methods + 1 distinct external call (doWork deduplicated)
            metrics.rfc shouldBe 3
        }

        test("cbo counts distinct coupled classes from both directions") {
            val cls = Class(
                "com.B",
                methods = emptyList(),
                incomingDependencies = setOf(dependency("com.A", "com.B")),
                outgoingDependencies = setOf(dependency("com.B", "com.C"))
            )
            val report = buildReport(Package("com.pkg", listOf(cls)))

            report.packages[0].classes[0].metrics.cbo shouldBe 2 // com.A + com.C
        }

        test("cbo counts shared partner once when in both incoming and outgoing") {
            val cls = Class(
                "com.B",
                methods = emptyList(),
                incomingDependencies = setOf(dependency("com.A", "com.B")),
                outgoingDependencies = setOf(dependency("com.B", "com.A"))
            )
            val report = buildReport(Package("com.pkg", listOf(cls)))

            // com.A appears in both directions → counted once
            report.packages[0].classes[0].metrics.cbo shouldBe 1
        }
    }

    context("MethodMetrics completeness") {
        test("includes switchCaseCount, distinctCalledClasses and isLambda") {
            val method = Method(
                "lambda\$run\$0",
                "()V",
                outgoingCalls = setOf(
                    methodCall("com.A", "lambda\$run\$0()V", "com.B", "b()V"),
                    methodCall("com.A", "lambda\$run\$0()V", "com.B", "c()V"),
                    methodCall("com.A", "lambda\$run\$0()V", "com.C", "d()V")
                ),
                switchCaseCount = 5
            )
            val cls = Class("com.A", listOf(method), emptySet(), emptySet())
            val report = buildReport(Package("com.pkg", listOf(cls)))
            val methodReport = report.packages[0].classes[0].methods.single()

            methodReport.metrics.switchCaseCount shouldBe 5
            methodReport.metrics.distinctCalledClasses shouldBe 2
            methodReport.isLambda shouldBe true
        }
    }

    context("method kinds") {
        test("method report carries the kind") {
            val method = Method("getA", "()I", kind = MethodKind.GETTER)
            val cls = Class("com.A", listOf(method), emptySet(), emptySet())
            val report = buildReport(Package("com.pkg", listOf(cls)))

            report.packages[0].classes[0].methods.single().kind shouldBe "GETTER"
        }

        test("class metrics carry kind counts and ratios, null when undefined") {
            val methods = listOf(
                Method("getA", "()I", instructionCount = 3, kind = MethodKind.GETTER),
                Method("run", "()V", instructionCount = 4, kind = MethodKind.DELEGATE),
                Method("compute", "()V", instructionCount = 9, kind = MethodKind.OTHER),
                Method("other", "()V", instructionCount = 9, kind = MethodKind.OTHER)
            )
            val cls = Class("com.A", methods, emptySet(), emptySet())
            val empty = Class("com.B", emptyList(), emptySet(), emptySet())
            val classes = buildReport(Package("com.pkg", listOf(cls, empty))).packages[0].classes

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
            val bean = FieldRef("com.Bean", "x")
            val other = FieldRef("com.Other", "y")
            val methods = listOf(
                Method("a", "()V", foreignDataAccesses = setOf(bean, other)),
                Method("b", "()V", foreignDataAccesses = setOf(bean))
            )
            val classReport = buildReport(Package("com.pkg", listOf(Class("com.A", methods, emptySet(), emptySet()))))
                .packages[0].classes[0]

            classReport.methods.single { it.name == "a" }.metrics.atfd shouldBe 2
            classReport.metrics.atfd shouldBe 2
            classReport.metrics.atfdClasses shouldBe 2
        }
    }

    context("PackageMetrics completeness") {
        test("includes internalDependencies") {
            val report = buildReport(Package("com.pkg", emptyList()))
            val metrics = report.packages[0].metrics

            metrics.internalDependencies shouldBe 0
        }

        test("includes averageClassWMC and maxClassWMC") {
            val report = buildReport(Package("com.pkg", emptyList()))
            val metrics = report.packages[0].metrics

            metrics.averageClassWMC shouldBe 0.0
            metrics.maxClassWMC shouldBe 0
        }

        test("includes averageClassLCOM4") {
            val report = buildReport(Package("com.pkg", emptyList()))
            val metrics = report.packages[0].metrics

            metrics.averageClassLCOM4 shouldBe 0.0
        }

        test("includes maxMethodComplexity") {
            val report = buildReport(Package("com.pkg", emptyList()))
            val metrics = report.packages[0].metrics

            metrics.maxMethodComplexity shouldBe 0
        }

        test("includes totalInstructionCount, averageInstructionCount, maxInstructionCount") {
            val report = buildReport(Package("com.pkg", emptyList()))
            val metrics = report.packages[0].metrics

            metrics.totalInstructionCount shouldBe 0
            metrics.averageInstructionCount shouldBe 0.0
            metrics.maxInstructionCount shouldBe 0
        }

        test("includes publicClassCount") {
            val pkg = Package(
                "com.pkg",
                listOf(
                    Class("com.pkg.A", emptyList(), emptySet(), emptySet(), visibility = Visibility.PUBLIC),
                    Class("com.pkg.B", emptyList(), emptySet(), emptySet(), visibility = Visibility.PRIVATE)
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
            val method = Method("target", "()V", incomingCalls = setOf(call))
            val cls = Class("com.A", listOf(method), emptySet(), emptySet())
            val report = buildReport(Package("com.pkg", listOf(cls)))
            val methodMetrics = report.packages[0].classes[0].methods[0].metrics

            methodMetrics.fanIn shouldBe 1
            methodMetrics.fanOut shouldBe 0
        }

        test("includes couplingFactor as null when no calls") {
            val method = Method("isolated", "()V")
            val cls = Class("com.A", listOf(method), emptySet(), emptySet())
            val report = buildReport(Package("com.pkg", listOf(cls)))
            val methodMetrics = report.packages[0].classes[0].methods[0].metrics

            methodMetrics.couplingFactor shouldBe null
        }

        test("includes couplingFactor as non-null when calls exist") {
            val inCall = methodCall("com.Other", "caller()V", "com.A", "target()V")
            val outCall = methodCall("com.A", "target()V", "com.Third", "helper()V")
            val method = Method(
                "target",
                "()V",
                incomingCalls = setOf(inCall),
                outgoingCalls = setOf(outCall)
            )
            val cls = Class("com.A", listOf(method), emptySet(), emptySet())
            val report = buildReport(Package("com.pkg", listOf(cls)))
            val methodMetrics = report.packages[0].classes[0].methods[0].metrics

            methodMetrics.couplingFactor shouldNotBe null
        }

        test("includes maxStack and maxLocals in method metrics") {
            val method = Method("compute", "()V", maxStack = 6, maxLocals = 3)
            val cls = Class("com.A", listOf(method), emptySet(), emptySet())
            val report = buildReport(Package("com.pkg", listOf(cls)))
            val methodMetrics = report.packages[0].classes[0].methods[0].metrics

            methodMetrics.maxStack shouldBe 6
            methodMetrics.maxLocals shouldBe 3
        }
    }
})
