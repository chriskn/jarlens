package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.code.Dependency
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.Field
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.lackOfCohesionOfMethods4
import com.github.chriskn.jarlens.testdata.packageMetrics
import com.github.chriskn.jarlens.testdata.structureOf
import com.github.chriskn.jarlens.testdata.tightClassCohesion
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

class CohesionMetricsTest : FunSpec({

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

    context("package cohesion of an assembled analysis") {
        test("internalDependencies counts intra-package class dependencies") {
            val depInternal = Dependency("com.a.ClassA", "com.a.ClassB", DependencyType.DEPENDENCY)
            val depExternal = Dependency("com.a.ClassA", "com.b.ClassC", DependencyType.DEPENDENCY)

            val classA = aClass("com.a.ClassA", emptyList(), emptySet(), setOf(depInternal, depExternal))
            val classB = aClass("com.a.ClassB", emptyList(), setOf(depInternal), emptySet())
            val classC = aClass("com.b.ClassC", emptyList(), emptySet(), setOf(depExternal))

            val pkgA = Package("com.a", listOf(classA, classB))
            val pkgB = Package("com.b", listOf(classC))

            val packages = listOf(pkgA, pkgB)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // ClassA → ClassB is intra-package; ClassA → ClassC is inter-package
            success.packageMetrics["com.a"]!!.internalDependencies shouldBe 1
        }

        test("relationalCohesion is (internalDeps + 1) divided by classCount") {
            val depInternal = Dependency("com.a.ClassA", "com.a.ClassB", DependencyType.DEPENDENCY)

            val classA = aClass("com.a.ClassA", emptyList(), emptySet(), setOf(depInternal))
            val classB = aClass("com.a.ClassB", emptyList(), setOf(depInternal), emptySet())

            val pkg = Package("com.a", listOf(classA, classB))

            val packages = listOf(pkg)

            val result = structureOf(packages)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // R = 1 internal dep, N = 2 classes → H = (1 + 1) / 2 = 1.0
            success.packageMetrics["com.a"]!!.relationalCohesion shouldBe 1.0
        }
    }
})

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
