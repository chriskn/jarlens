package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.code.Dependency
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.Field
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.MethodCall
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.afferentCoupling
import com.github.chriskn.jarlens.testdata.couplingBetweenObjects
import com.github.chriskn.jarlens.testdata.couplingFactor
import com.github.chriskn.jarlens.testdata.distinctCalledClasses
import com.github.chriskn.jarlens.testdata.efferentCoupling
import com.github.chriskn.jarlens.testdata.fanIn
import com.github.chriskn.jarlens.testdata.fanOut
import com.github.chriskn.jarlens.testdata.instability
import com.github.chriskn.jarlens.testdata.packageMetrics
import com.github.chriskn.jarlens.testdata.responseForClass
import com.github.chriskn.jarlens.testdata.structureOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeNaN
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.math.abs

@Suppress("LargeClass")
class CouplingMetricsTest : FunSpec({

    context("afferentCoupling") {
        test("class with no incoming dependencies has Ca = 0") {
            val cls = classWithDeps(
                name = "com.example.Isolated",
                incoming = emptySet()
            )

            cls.afferentCoupling shouldBe 0
        }

        test("class with one incoming dependency has Ca = 1") {
            val cls = classWithDeps(
                name = "com.example.Target",
                incoming = setOf(
                    Dependency("com.example.Source", "com.example.Target", DependencyType.DEPENDENCY)
                )
            )

            cls.afferentCoupling shouldBe 1
        }

        test("class with multiple dependencies from SAME class still has Ca = 1 (distinct)") {
            val cls = classWithDeps(
                name = "com.example.Target",
                incoming = setOf(
                    Dependency("com.example.Source", "com.example.Target", DependencyType.DEPENDENCY),
                    Dependency("com.example.Source", "com.example.Target", DependencyType.DEPENDENCY),
                    Dependency("com.example.Source", "com.example.Target", DependencyType.INHERITANCE)
                )
            )

            cls.afferentCoupling shouldBe 1
        }

        test("class with multiple dependencies from DIFFERENT classes counts each (Ca = N)") {
            val cls = classWithDeps(
                name = "com.example.Target",
                incoming = setOf(
                    Dependency("com.example.SourceA", "com.example.Target", DependencyType.DEPENDENCY),
                    Dependency("com.example.SourceB", "com.example.Target", DependencyType.DEPENDENCY),
                    Dependency("com.example.SourceC", "com.example.Target", DependencyType.DEPENDENCY)
                )
            )

            cls.afferentCoupling shouldBe 3
        }
    }

    context("efferentCoupling") {
        test("class with no outgoing dependencies has Ce = 0") {
            val cls = classWithDeps(
                name = "com.example.Isolated",
                outgoing = emptySet()
            )

            cls.efferentCoupling shouldBe 0
        }

        test("class with one outgoing dependency has Ce = 1") {
            val cls = classWithDeps(
                name = "com.example.Source",
                outgoing = setOf(
                    Dependency("com.example.Source", "com.example.Target", DependencyType.DEPENDENCY)
                )
            )

            cls.efferentCoupling shouldBe 1
        }

        test("class with multiple dependencies to SAME class still has Ce = 1 (distinct)") {
            val cls = classWithDeps(
                name = "com.example.Source",
                outgoing = setOf(
                    Dependency("com.example.Source", "com.example.Target", DependencyType.DEPENDENCY),
                    Dependency("com.example.Source", "com.example.Target", DependencyType.DEPENDENCY),
                    Dependency("com.example.Source", "com.example.Target", DependencyType.INHERITANCE)
                )
            )

            cls.efferentCoupling shouldBe 1
        }

        test("class with multiple dependencies to DIFFERENT classes counts each (Ce = N)") {
            val cls = classWithDeps(
                name = "com.example.Source",
                outgoing = setOf(
                    Dependency("com.example.Source", "com.example.TargetA", DependencyType.DEPENDENCY),
                    Dependency("com.example.Source", "com.example.TargetB", DependencyType.DEPENDENCY),
                    Dependency("com.example.Source", "com.example.TargetC", DependencyType.DEPENDENCY)
                )
            )

            cls.efferentCoupling shouldBe 3
        }
    }

    context("instability") {
        test("class with no dependencies has NaN instability (isolated)") {
            val cls = classWithDeps(
                name = "com.example.Isolated",
                incoming = emptySet(),
                outgoing = emptySet()
            )

            cls.instability.shouldBeNaN()
        }

        test("class with only incoming dependencies has instability 0.0 (stable)") {
            val cls = classWithDeps(
                name = "com.example.Stable",
                incoming = setOf(
                    Dependency("com.example.SourceA", "com.example.Stable", DependencyType.DEPENDENCY),
                    Dependency("com.example.SourceB", "com.example.Stable", DependencyType.DEPENDENCY)
                ),
                outgoing = emptySet()
            )

            cls.instability shouldBe 0.0
        }

        test("class with only outgoing dependencies has instability 1.0 (unstable)") {
            val cls = classWithDeps(
                name = "com.example.Unstable",
                incoming = emptySet(),
                outgoing = setOf(
                    Dependency("com.example.Unstable", "com.example.TargetA", DependencyType.DEPENDENCY),
                    Dependency("com.example.Unstable", "com.example.TargetB", DependencyType.DEPENDENCY)
                )
            )

            cls.instability shouldBe 1.0
        }

        test("class with equal Ca and Ce has instability 0.5") {
            val cls = classWithDeps(
                name = "com.example.Balanced",
                incoming = setOf(
                    Dependency("com.example.SourceA", "com.example.Balanced", DependencyType.DEPENDENCY),
                    Dependency("com.example.SourceB", "com.example.Balanced", DependencyType.DEPENDENCY)
                ),
                outgoing = setOf(
                    Dependency("com.example.Balanced", "com.example.TargetA", DependencyType.DEPENDENCY),
                    Dependency("com.example.Balanced", "com.example.TargetB", DependencyType.DEPENDENCY)
                )
            )

            cls.instability shouldBe 0.5
        }
    }

    context("responseForClass") {
        test("empty class has RFC 0") {
            val cls = classWithMethods("com.example.Empty", emptyList(), emptyList())
            cls.responseForClass shouldBe 0
        }

        test("class with N methods and no outgoing calls has RFC equal to method count") {
            val cls = classWithMethods(
                "com.example.Simple",
                emptyList(),
                listOf(
                    Method("method1", "()V"),
                    Method("method2", "()V")
                )
            )
            cls.responseForClass shouldBe 2
        }

        test("two methods calling distinct external methods each add to RFC") {
            val call1 =
                MethodCall(
                    "com.example.Simple",
                    "method1()V",
                    "com.other.Service",
                    "doWork()V",
                    DependencyType.DEPENDENCY
                )
            val call2 =
                MethodCall(
                    "com.example.Simple",
                    "method2()V",
                    "com.other.Service",
                    "helper()V",
                    DependencyType.DEPENDENCY
                )
            val cls = classWithMethods(
                "com.example.Simple",
                emptyList(),
                listOf(
                    Method("method1", "()V", outgoingCalls = setOf(call1)),
                    Method("method2", "()V", outgoingCalls = setOf(call2))
                )
            )
            // RFC = 2 methods + 2 distinct external calls
            cls.responseForClass shouldBe 4
        }

        test("same external method called by multiple methods counts once") {
            val call1 =
                MethodCall("com.example.Caller", "m1()V", "com.other.Repo", "save()V", DependencyType.DEPENDENCY)
            val call2 =
                MethodCall("com.example.Caller", "m2()V", "com.other.Repo", "save()V", DependencyType.DEPENDENCY)
            val cls = classWithMethods(
                "com.example.Caller",
                emptyList(),
                listOf(
                    Method("m1", "()V", outgoingCalls = setOf(call1)),
                    Method("m2", "()V", outgoingCalls = setOf(call2))
                )
            )
            // RFC = 2 methods + 1 distinct external call (save() counted once)
            cls.responseForClass shouldBe 3
        }

        test("calls to own class methods are not counted as external") {
            val selfCall =
                MethodCall("com.example.Self", "caller()V", "com.example.Self", "helper()V", DependencyType.DEPENDENCY)
            val cls = classWithMethods(
                "com.example.Self",
                emptyList(),
                listOf(
                    Method("caller", "()V", outgoingCalls = setOf(selfCall)),
                    Method("helper", "()V")
                )
            )
            // RFC = 2 methods + 0 external calls (helper is in the same class)
            cls.responseForClass shouldBe 2
        }
    }

    context("couplingBetweenObjects") {
        test("class with no dependencies has CBO 0") {
            val cls = classWithDeps("com.example.Isolated")
            cls.couplingBetweenObjects shouldBe 0
        }

        test("distinct incoming and outgoing partner classes each count toward CBO") {
            val cls = classWithDeps(
                "com.example.B",
                incoming = setOf(Dependency("com.example.A", "com.example.B", DependencyType.DEPENDENCY)),
                outgoing = setOf(Dependency("com.example.B", "com.example.C", DependencyType.DEPENDENCY))
            )
            cls.couplingBetweenObjects shouldBe 2 // com.example.A + com.example.C
        }

        test("class appearing in both incoming and outgoing is counted once") {
            val cls = classWithDeps(
                "com.example.B",
                incoming = setOf(Dependency("com.example.A", "com.example.B", DependencyType.DEPENDENCY)),
                outgoing = setOf(Dependency("com.example.B", "com.example.A", DependencyType.DEPENDENCY))
            )
            // com.example.A appears in both directions → counted once
            cls.couplingBetweenObjects shouldBe 1
        }

        test("multiple deps from same partner class count as one") {
            val cls = classWithDeps(
                "com.example.B",
                incoming = setOf(
                    Dependency("com.example.A", "com.example.B", DependencyType.DEPENDENCY),
                    Dependency("com.example.A", "com.example.B", DependencyType.INHERITANCE)
                ),
                outgoing = emptySet()
            )
            cls.couplingBetweenObjects shouldBe 1
        }
    }
    // Helper to create MethodCall for testing
    fun methodCall(
        fromClass: String = "com.example.Caller",
        fromMethod: String = "caller()V",
        toClass: String = "com.example.Callee",
        toMethod: String = "callee()V"
    ) = MethodCall(fromClass, fromMethod, toClass, toMethod, DependencyType.DEPENDENCY)

    context("distinctCalledClasses") {
        test("is 0 without outgoing calls") {
            Method("m", "()V").distinctCalledClasses shouldBe 0
        }

        test("counts each called class once however many of its methods are called") {
            val method = Method(
                "m",
                "()V",
                outgoingCalls = setOf(
                    methodCall(toClass = "com.example.A", toMethod = "x()V"),
                    methodCall(toClass = "com.example.A", toMethod = "y()V"),
                    methodCall(toClass = "com.example.B", toMethod = "z()V")
                )
            )
            method.distinctCalledClasses shouldBe 2
        }

        test("does not count calls into the own class") {
            val method = Method(
                "m",
                "()V",
                outgoingCalls = setOf(
                    methodCall(fromClass = "com.example.Self", toClass = "com.example.Self", toMethod = "x()V"),
                    methodCall(fromClass = "com.example.Self", toClass = "com.example.Other", toMethod = "y()V")
                )
            )
            method.distinctCalledClasses shouldBe 1
        }
    }

    context("fanIn") {
        test("method with no incoming calls has fanIn 0") {
            val method = Method("isolated", "()V", emptySet(), emptySet())
            method.fanIn shouldBe 0
        }

        test("method with one caller has fanIn 1") {
            val method = Method(
                "target",
                "()V",
                incomingCalls = setOf(methodCall(toMethod = "target()V")),
                outgoingCalls = emptySet()
            )
            method.fanIn shouldBe 1
        }

        test("method with multiple callers counts each") {
            val method = Method(
                "popular",
                "()V",
                incomingCalls = setOf(
                    methodCall(fromMethod = "caller1()V", toMethod = "popular()V"),
                    methodCall(fromMethod = "caller2()V", toMethod = "popular()V"),
                    methodCall(fromMethod = "caller3()V", toMethod = "popular()V")
                ),
                outgoingCalls = emptySet()
            )
            method.fanIn shouldBe 3
        }
    }

    context("fanOut") {
        test("method with no outgoing calls has fanOut 0") {
            val method = Method("leaf", "()V", emptySet(), emptySet())
            method.fanOut shouldBe 0
        }

        test("method with one callee has fanOut 1") {
            val method = Method(
                "caller",
                "()V",
                incomingCalls = emptySet(),
                outgoingCalls = setOf(methodCall(fromMethod = "caller()V"))
            )
            method.fanOut shouldBe 1
        }

        test("method with multiple callees counts each") {
            val method = Method(
                "orchestrator",
                "()V",
                incomingCalls = emptySet(),
                outgoingCalls = setOf(
                    methodCall(fromMethod = "orchestrator()V", toMethod = "step1()V"),
                    methodCall(fromMethod = "orchestrator()V", toMethod = "step2()V"),
                    methodCall(fromMethod = "orchestrator()V", toMethod = "step3()V")
                )
            )
            method.fanOut shouldBe 3
        }
    }

    context("couplingFactor") {
        test("method with no calls has NaN couplingFactor") {
            val method = Method("isolated", "()V", emptySet(), emptySet())
            method.couplingFactor.isNaN() shouldBe true
        }

        test("method with only incoming calls has couplingFactor 0.0") {
            val method = Method(
                "sink",
                "()V",
                incomingCalls = setOf(methodCall(toMethod = "sink()V")),
                outgoingCalls = emptySet()
            )
            method.couplingFactor shouldBe 0.0
        }

        test("method with only outgoing calls has couplingFactor 1.0") {
            val method = Method(
                "source",
                "()V",
                incomingCalls = emptySet(),
                outgoingCalls = setOf(methodCall(fromMethod = "source()V"))
            )
            method.couplingFactor shouldBe 1.0
        }

        test("method with equal fanIn and fanOut has couplingFactor 0.5") {
            val method = Method(
                "balanced",
                "()V",
                incomingCalls = setOf(
                    methodCall(fromMethod = "caller1()V", toMethod = "balanced()V"),
                    methodCall(fromMethod = "caller2()V", toMethod = "balanced()V")
                ),
                outgoingCalls = setOf(
                    methodCall(fromMethod = "balanced()V", toMethod = "callee1()V"),
                    methodCall(fromMethod = "balanced()V", toMethod = "callee2()V")
                )
            )
            method.couplingFactor shouldBe 0.5
        }
    }

    test("empty package has zero coupling") {
        val pkg = Package(
            name = "com.example.empty",
            classes = emptyList()
        )

        pkg.afferentCoupling shouldBe 0
        pkg.efferentCoupling shouldBe 0
    }

    test("package with no dependencies has NaN instability") {
        val pkg = Package(
            name = "com.example.isolated",
            classes = listOf(
                aClass(
                    name = "com.example.isolated.Utility",
                    methods = emptyList(),
                    incomingDependencies = emptySet(),
                    outgoingDependencies = emptySet()
                )
            )
        )

        pkg.instability.shouldBeNaN()
    }

    test("package with only outgoing dependencies has instability 1.0") {
        val pkg = Package(
            name = "com.example.unstable",
            classes = listOf(
                aClass(
                    name = "com.example.unstable.Consumer",
                    methods = emptyList(),
                    incomingDependencies = emptySet(),
                    outgoingDependencies = setOf(
                        Dependency("com.example.unstable.Consumer", "com.other.Provider", DependencyType.DEPENDENCY)
                    )
                )
            )
        )

        pkg.afferentCoupling shouldBe 0
        pkg.efferentCoupling shouldBe 1
        pkg.instability shouldBe 1.0
    }

    test("package with only incoming dependencies has instability 0.0") {
        val pkg = Package(
            name = "com.example.stable",
            classes = listOf(
                aClass(
                    name = "com.example.stable.Foundation",
                    methods = emptyList(),
                    incomingDependencies = setOf(
                        Dependency("com.other.Consumer", "com.example.stable.Foundation", DependencyType.INHERITANCE)
                    ),
                    outgoingDependencies = emptySet()
                )
            )
        )

        pkg.afferentCoupling shouldBe 1
        pkg.efferentCoupling shouldBe 0
        pkg.instability shouldBe 0.0
    }

    test("package with balanced coupling has instability around 0.5") {
        val pkg = Package(
            name = "com.example.balanced",
            classes = listOf(
                aClass(
                    name = "com.example.balanced.Service",
                    methods = emptyList(),
                    incomingDependencies = setOf(
                        Dependency("com.other.Controller", "com.example.balanced.Service", DependencyType.DEPENDENCY),
                        Dependency("com.other.Handler", "com.example.balanced.Service", DependencyType.DEPENDENCY)
                    ),
                    outgoingDependencies = setOf(
                        Dependency("com.example.balanced.Service", "com.other.Repository", DependencyType.DEPENDENCY),
                        Dependency("com.example.balanced.Service", "com.other.Cache", DependencyType.DEPENDENCY)
                    )
                )
            )
        )

        pkg.afferentCoupling shouldBe 2
        pkg.efferentCoupling shouldBe 2
        pkg.instability shouldBe 0.5
    }

    context("package with multiple classes") {
        val multiClassPkg = Package(
            name = "com.example.multi",
            classes = listOf(
                aClass(
                    name = "com.example.multi.ClassA",
                    methods = listOf(Method("doWork", "()V")),
                    incomingDependencies = setOf(
                        Dependency("com.external.Caller", "com.example.multi.ClassA", DependencyType.DEPENDENCY)
                    ),
                    outgoingDependencies = emptySet()
                ),
                aClass(
                    name = "com.example.multi.ClassB",
                    methods = listOf(Method("process", "(I)I")),
                    incomingDependencies = emptySet(),
                    outgoingDependencies = setOf(
                        Dependency("com.example.multi.ClassB", "com.external.Helper", DependencyType.DEPENDENCY),
                        Dependency("com.example.multi.ClassB", "com.external.Logger", DependencyType.DEPENDENCY)
                    )
                )
            )
        )

        test("sums afferent coupling across all classes") {
            multiClassPkg.afferentCoupling shouldBe 1
        }

        test("sums efferent coupling across all classes") {
            multiClassPkg.efferentCoupling shouldBe 2
        }

        test("calculates instability from aggregate coupling") {
            // I = Ce / (Ca + Ce) = 2 / (1 + 2) = 0.666...
            val expected = 2.0 / 3.0
            abs(multiClassPkg.instability - expected) shouldBe 0.0
        }
    }

    context("package coupling of an assembled analysis") {
        test("calculates correct afferent and efferent coupling") {
            val dep1 = Dependency("com.a.ClassA", "com.b.ClassB", DependencyType.DEPENDENCY)
            val dep2 = Dependency("com.c.ClassC", "com.b.ClassB", DependencyType.DEPENDENCY)

            val classA = aClass("com.a.ClassA", emptyList(), emptySet(), setOf(dep1))
            val classB = aClass("com.b.ClassB", emptyList(), setOf(dep1, dep2), emptySet())
            val classC = aClass("com.c.ClassC", emptyList(), emptySet(), setOf(dep2))

            val pkgA = Package("com.a", listOf(classA))
            val pkgB = Package("com.b", listOf(classB))
            val pkgC = Package("com.c", listOf(classC))

            val packages = listOf(pkgA, pkgB, pkgC)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Package B should have Ca=2 (from A and C), Ce=0
            val metricsB = success.packageMetrics["com.b"]!!
            metricsB.afferentCoupling shouldBe 2
            metricsB.efferentCoupling shouldBe 0

            // Package A should have Ca=0, Ce=1 (to B)
            val metricsA = success.packageMetrics["com.a"]!!
            metricsA.afferentCoupling shouldBe 0
            metricsA.efferentCoupling shouldBe 1
        }

        test("calculates NaN instability for isolated packages") {
            val classA = aClass("com.a.ClassA", emptyList(), emptySet(), emptySet())
            val pkgA = Package("com.a", listOf(classA))

            val packages = listOf(pkgA)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Package with no dependencies should have NaN instability
            val metricsA = success.packageMetrics["com.a"]!!
            metricsA.instability.isNaN() shouldBe true
        }

        test("calculates correct instability values") {
            val dep1 = Dependency("com.a.ClassA", "com.b.ClassB", DependencyType.DEPENDENCY)

            val classA = aClass("com.a.ClassA", emptyList(), emptySet(), setOf(dep1))
            val classB = aClass("com.b.ClassB", emptyList(), setOf(dep1), emptySet())

            val pkgA = Package("com.a", listOf(classA))
            val pkgB = Package("com.b", listOf(classB))

            val packages = listOf(pkgA, pkgB)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Package A: Ca=0, Ce=1 -> I = 1/(0+1) = 1.0
            val metricsA = success.packageMetrics["com.a"]!!
            metricsA.instability shouldBe 1.0

            // Package B: Ca=1, Ce=0 -> I = 0/(1+0) = 0.0
            val metricsB = success.packageMetrics["com.b"]!!
            metricsB.instability shouldBe 0.0
        }
    }
})

private fun classWithDeps(
    name: String,
    incoming: Set<Dependency> = emptySet(),
    outgoing: Set<Dependency> = emptySet()
) = aClass(name, emptyList(), incoming, outgoing)

private fun classWithMethods(
    name: String,
    fields: List<Field>,
    methods: List<Method>
) = aClass(
    name = name,
    methods = methods,
    incomingDependencies = emptySet(),
    outgoingDependencies = emptySet(),
    fields = fields
)
