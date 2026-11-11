package com.jarlens.model

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeNaN
import io.kotest.matchers.shouldBe

@Suppress("LargeClass")
class ClassTest : FunSpec({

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

    context("visibility") {
        test("class defaults to PUBLIC visibility when not specified") {
            val cls = Class(
                name = "com.example.DefaultClass",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.visibility shouldBe Visibility.PUBLIC
        }

        test("class can be created with specific visibility") {
            val cls = Class(
                name = "com.example.PackageClass",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet(),
                visibility = Visibility.PACKAGE_PRIVATE
            )

            cls.visibility shouldBe Visibility.PACKAGE_PRIVATE
        }
    }

    context("fields") {
        test("class defaults to empty fields list when not specified") {
            val cls = Class(
                name = "com.example.NoFields",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.fields shouldBe emptyList()
        }

        test("class can be created with fields") {
            val field = Field("userId", "Ljava/lang/String;", Visibility.PRIVATE)
            val cls = Class(
                name = "com.example.WithFields",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet(),
                fields = listOf(field)
            )

            cls.fields shouldBe listOf(field)
        }
    }

    context("nonPrivateMethodCount") {
        test("counts methods that are not private") {
            val cls = Class(
                name = "com.example.MixedVisibility",
                methods = listOf(
                    Method("publicMethod", "()V", visibility = Visibility.PUBLIC),
                    Method("protectedMethod", "()V", visibility = Visibility.PROTECTED),
                    Method("packageMethod", "()V", visibility = Visibility.PACKAGE_PRIVATE),
                    Method("privateMethod", "()V", visibility = Visibility.PRIVATE),
                    Method("anotherPrivate", "()V", visibility = Visibility.PRIVATE)
                ),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.nonPrivateMethodCount shouldBe 3
        }

        test("returns 0 when all methods are private") {
            val cls = Class(
                name = "com.example.AllPrivate",
                methods = listOf(
                    Method("private1", "()V", visibility = Visibility.PRIVATE),
                    Method("private2", "()V", visibility = Visibility.PRIVATE)
                ),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.nonPrivateMethodCount shouldBe 0
        }

        test("returns count when no methods are private") {
            val cls = Class(
                name = "com.example.AllPublic",
                methods = listOf(
                    Method("public1", "()V", visibility = Visibility.PUBLIC),
                    Method("public2", "()V", visibility = Visibility.PUBLIC),
                    Method("protected1", "()V", visibility = Visibility.PROTECTED)
                ),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.nonPrivateMethodCount shouldBe 3
        }
    }

    context("publicMethodCount") {
        test("counts only public methods") {
            val cls = Class(
                name = "com.example.MixedVisibility",
                methods = listOf(
                    Method("publicMethod1", "()V", visibility = Visibility.PUBLIC),
                    Method("protectedMethod", "()V", visibility = Visibility.PROTECTED),
                    Method("packageMethod", "()V", visibility = Visibility.PACKAGE_PRIVATE),
                    Method("publicMethod2", "()V", visibility = Visibility.PUBLIC),
                    Method("privateMethod", "()V", visibility = Visibility.PRIVATE)
                ),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.publicMethodCount shouldBe 2
        }

        test("returns 0 when no public methods") {
            val cls = Class(
                name = "com.example.NoPublic",
                methods = listOf(
                    Method("private1", "()V", visibility = Visibility.PRIVATE),
                    Method("protected1", "()V", visibility = Visibility.PROTECTED)
                ),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.publicMethodCount shouldBe 0
        }
    }

    context("constructors") {
        test("class defaults to empty constructors list when not specified") {
            val cls = Class(
                name = "com.example.NoConstructors",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )

            cls.constructors shouldBe emptyList()
        }

        test("class can be created with constructors") {
            val constructor = Constructor("(Ljava/lang/String;)V", Visibility.PUBLIC)
            val cls = Class(
                name = "com.example.WithConstructor",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet(),
                constructors = listOf(constructor)
            )

            cls.constructors shouldBe listOf(constructor)
        }

        test("class can store constructors with different visibilities") {
            val publicCtor = Constructor("()V", Visibility.PUBLIC)
            val privateCtor = Constructor("(I)V", Visibility.PRIVATE)
            val protectedCtor = Constructor("(Ljava/lang/String;)V", Visibility.PROTECTED)

            val cls = Class(
                name = "com.example.MultipleConstructors",
                methods = emptyList(),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet(),
                constructors = listOf(publicCtor, privateCtor, protectedCtor)
            )

            cls.constructors.size shouldBe 3
            cls.constructors shouldBe listOf(publicCtor, privateCtor, protectedCtor)
        }
    }

    context("lackOfCohesionOfMethods4") {
        test("returns 1 when class has no fields") {
            val cls = classWithMethods(
                "com.example.NoFields",
                fields = emptyList(),
                methods = listOf(
                    Method("foo", "()V", selfFieldAccesses = setOf("x")),
                    Method("bar", "()V", selfFieldAccesses = setOf("y"))
                )
            )
            cls.lackOfCohesionOfMethods4 shouldBe 1
        }

        test("returns 1 when class has no methods") {
            val cls = classWithMethods(
                "com.example.NoMethods",
                fields = listOf(Field("x", "I", Visibility.PRIVATE)),
                methods = emptyList()
            )
            cls.lackOfCohesionOfMethods4 shouldBe 1
        }

        test("returns 1 for single cohesive group — all methods share a field") {
            val cls = classWithMethods(
                "com.example.Cohesive",
                fields = listOf(Field("x", "I", Visibility.PRIVATE)),
                methods = listOf(
                    Method("getX", "()I", selfFieldAccesses = setOf("x")),
                    Method("setX", "(I)V", selfFieldAccesses = setOf("x")),
                    Method("isXPositive", "()Z", selfFieldAccesses = setOf("x"))
                )
            )
            cls.lackOfCohesionOfMethods4 shouldBe 1
        }

        test("returns 2 for two disconnected groups") {
            val cls = classWithMethods(
                "com.example.TwoGroups",
                fields = listOf(
                    Field("x", "I", Visibility.PRIVATE),
                    Field("y", "I", Visibility.PRIVATE)
                ),
                methods = listOf(
                    Method("getX", "()I", selfFieldAccesses = setOf("x")),
                    Method("setX", "(I)V", selfFieldAccesses = setOf("x")),
                    Method("getY", "()I", selfFieldAccesses = setOf("y")),
                    Method("setY", "(I)V", selfFieldAccesses = setOf("y"))
                )
            )
            cls.lackOfCohesionOfMethods4 shouldBe 2
        }

        test("methods sharing ≥1 field are connected even if each also accesses unique fields") {
            val cls = classWithMethods(
                "com.example.OverlapConnect",
                fields = listOf(
                    Field("shared", "I", Visibility.PRIVATE),
                    Field("onlyA", "I", Visibility.PRIVATE),
                    Field("onlyB", "I", Visibility.PRIVATE)
                ),
                methods = listOf(
                    Method("methodA", "()V", selfFieldAccesses = setOf("shared", "onlyA")),
                    Method("methodB", "()V", selfFieldAccesses = setOf("shared", "onlyB"))
                )
            )
            cls.lackOfCohesionOfMethods4 shouldBe 1
        }

        test("method with no selfFieldAccesses is an isolated component") {
            val cls = classWithMethods(
                "com.example.IsolatedMethod",
                fields = listOf(Field("x", "I", Visibility.PRIVATE)),
                methods = listOf(
                    Method("getX", "()I", selfFieldAccesses = setOf("x")),
                    Method("noFields", "()V", selfFieldAccesses = emptySet())
                )
            )
            cls.lackOfCohesionOfMethods4 shouldBe 2
        }

        test("filters componentN and copy from LCOM4 graph") {
            val cls = classWithMethods(
                "com.example.DataClass",
                fields = listOf(
                    Field("x", "I", Visibility.PRIVATE),
                    Field("y", "I", Visibility.PRIVATE)
                ),
                methods = listOf(
                    Method("getX", "()I", selfFieldAccesses = setOf("x")),
                    Method("getY", "()I", selfFieldAccesses = setOf("y")),
                    // Kotlin data class generated — should be excluded from LCOM4
                    Method("component1", "()I", selfFieldAccesses = setOf("x")),
                    Method("component2", "()I", selfFieldAccesses = setOf("y")),
                    Method("copy", "(II)Lcom/example/DataClass;", selfFieldAccesses = setOf("x", "y")),
                    Method(
                        "copy\$default",
                        "(IIILjava/lang/Object;)Lcom/example/DataClass;",
                        selfFieldAccesses = setOf("x", "y"),
                    )
                )
            )
            // Without filtering: copy connects x and y → LCOM4=1
            // With filtering: getX and getY are disconnected → LCOM4=2
            cls.lackOfCohesionOfMethods4 shouldBe 2
        }

        test("keeps toString hashCode equals in LCOM4 graph") {
            val cls = classWithMethods(
                "com.example.DataClass",
                fields = listOf(
                    Field("x", "I", Visibility.PRIVATE),
                    Field("y", "I", Visibility.PRIVATE)
                ),
                methods = listOf(
                    Method("getX", "()I", selfFieldAccesses = setOf("x")),
                    Method("getY", "()I", selfFieldAccesses = setOf("y")),
                    // toString accesses all fields → connects getX and getY
                    Method("toString", "()Ljava/lang/String;", selfFieldAccesses = setOf("x", "y"))
                )
            )
            cls.lackOfCohesionOfMethods4 shouldBe 1
        }

        test("excludes constructor <init> from LCOM4 graph") {
            // Constructor accesses both fields but should not act as a bridge between methods
            val cls = classWithMethods(
                "com.example.TwoFields",
                fields = listOf(
                    Field("x", "I", Visibility.PRIVATE),
                    Field("y", "I", Visibility.PRIVATE)
                ),
                methods = listOf(
                    Method("<init>", "(II)V", selfFieldAccesses = setOf("x", "y"), visibility = Visibility.PUBLIC),
                    Method("getX", "()I", selfFieldAccesses = setOf("x")),
                    Method("getY", "()I", selfFieldAccesses = setOf("y"))
                )
            )
            // getX and getY share no fields → 2 isolated components
            // constructor must NOT connect them
            cls.lackOfCohesionOfMethods4 shouldBe 2
        }
    }

    context("tightClassCohesion") {
        test("excludes constructor <init> from TCC method pairs") {
            // Constructor accesses both fields — if counted, it would create connected pairs
            // with both getX and getY, inflating cohesion to 1.0
            val cls = classWithMethods(
                "com.example.TwoFields",
                fields = listOf(
                    Field("x", "I", Visibility.PRIVATE),
                    Field("y", "I", Visibility.PRIVATE)
                ),
                methods = listOf(
                    Method("<init>", "(II)V", selfFieldAccesses = setOf("x", "y"), visibility = Visibility.PUBLIC),
                    Method("getX", "()I", selfFieldAccesses = setOf("x")),
                    Method("getY", "()I", selfFieldAccesses = setOf("y"))
                )
            )
            // Only getX and getY are eligible: they share no field → TCC = 0.0
            // If <init> were included: (init,getX) + (init,getY) connected → TCC = 2/3 ≈ 0.667
            cls.tightClassCohesion shouldBe 0.0
        }

        test("two methods sharing a field have TCC 1.0") {
            val cls = classWithMethods(
                "com.example.Cohesive",
                fields = listOf(Field("x", "I", Visibility.PRIVATE)),
                methods = listOf(
                    Method("getX", "()I", selfFieldAccesses = setOf("x")),
                    Method("setX", "(I)V", selfFieldAccesses = setOf("x"))
                )
            )
            cls.tightClassCohesion shouldBe 1.0
        }

        test("two methods sharing no fields have TCC 0.0") {
            val cls = classWithMethods(
                "com.example.NotCohesive",
                fields = listOf(
                    Field("x", "I", Visibility.PRIVATE),
                    Field("y", "I", Visibility.PRIVATE)
                ),
                methods = listOf(
                    Method("getX", "()I", selfFieldAccesses = setOf("x")),
                    Method("getY", "()I", selfFieldAccesses = setOf("y"))
                )
            )
            cls.tightClassCohesion shouldBe 0.0
        }

        test("3 methods with 1 connected pair out of 3 total pairs has TCC 1/3") {
            val cls = classWithMethods(
                "com.example.Partial",
                fields = listOf(
                    Field("x", "I", Visibility.PRIVATE),
                    Field("y", "I", Visibility.PRIVATE)
                ),
                methods = listOf(
                    Method("getX1", "()I", selfFieldAccesses = setOf("x")),
                    Method("getX2", "()I", selfFieldAccesses = setOf("x")),
                    Method("getY", "()I", selfFieldAccesses = setOf("y"))
                )
            )
            // pairs: (getX1,getX2) share x → connected; (getX1,getY) no share; (getX2,getY) no share
            // connectedPairs = 1, totalPairs = 3 → TCC = 1/3
            cls.tightClassCohesion shouldBe (1.0 / 3.0)
        }

        test("fewer than 2 methods returns TCC N/A (no method pair)") {
            val cls = classWithMethods(
                "com.example.SingleMethod",
                fields = listOf(Field("x", "I", Visibility.PRIVATE)),
                methods = listOf(Method("getX", "()I", selfFieldAccesses = setOf("x")))
            )
            cls.tightClassCohesion.isNaN() shouldBe true
        }

        test("no fields returns TCC N/A (no instance state)") {
            val cls = classWithMethods(
                "com.example.NoFields",
                fields = emptyList(),
                methods = listOf(
                    Method("action1", "()V"),
                    Method("action2", "()V")
                )
            )
            cls.tightClassCohesion.isNaN() shouldBe true
        }
    }

    context("publicMethodCount includes non-synthetic constructors") {
        test("public constructor counted in publicMethodCount") {
            val cls = classWithMethods(
                "com.example.MyClass",
                fields = emptyList(),
                methods = listOf(
                    Method("<init>", "()V", visibility = Visibility.PUBLIC),
                    Method("work", "()V", visibility = Visibility.PRIVATE)
                )
            )
            cls.publicMethodCount shouldBe 1
        }

        test("private constructor not counted in publicMethodCount") {
            val cls = classWithMethods(
                "com.example.MyClass",
                fields = emptyList(),
                methods = listOf(
                    Method("<init>", "()V", visibility = Visibility.PRIVATE),
                    Method("work", "()V", visibility = Visibility.PUBLIC)
                )
            )
            cls.publicMethodCount shouldBe 1
        }
    }

    context("weightedMethodsPerClass and totalInstructionCount include constructors") {
        test("constructor CC counted in WMC") {
            val cls = classWithMethods(
                "com.example.MyClass",
                fields = emptyList(),
                methods = listOf(
                    Method("<init>", "()V", cyclomaticComplexity = 2),
                    Method("work", "()V", cyclomaticComplexity = 3)
                )
            )
            cls.weightedMethodsPerClass shouldBe 5
        }

        test("constructor instruction count included in totalInstructionCount") {
            val cls = classWithMethods(
                "com.example.MyClass",
                fields = emptyList(),
                methods = listOf(
                    Method("<init>", "()V", instructionCount = 10),
                    Method("work", "()V", instructionCount = 20)
                )
            )
            cls.totalInstructionCount shouldBe 30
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
})

private fun classWithDeps(
    name: String,
    incoming: Set<Dependency> = emptySet(),
    outgoing: Set<Dependency> = emptySet()
) = Class(name, emptyList(), incoming, outgoing)

private fun classWithMethods(
    name: String,
    fields: List<Field>,
    methods: List<Method>
) = Class(
    name = name,
    methods = methods,
    incomingDependencies = emptySet(),
    outgoingDependencies = emptySet(),
    fields = fields
)
