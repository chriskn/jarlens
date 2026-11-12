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
import com.jarlens.model.PackageDependency
import com.jarlens.model.PackageLevelMetrics
import com.jarlens.model.Visibility
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

class DtoMapperTest : FunSpec({

    // Helper to create Dependency for testing
    fun dependency(from: String, to: String) = Dependency(from, to, DependencyType.DEPENDENCY)

    // Helper to create MethodCall for testing
    fun methodCall(
        fromClass: String,
        fromMethod: String,
        toClass: String,
        toMethod: String
    ) = MethodCall(fromClass, fromMethod, toClass, toMethod, DependencyType.DEPENDENCY)

    context("Method.toDto()") {
        test("maps parameterCount from descriptor") {
            val method = Method("add", "(II)I") // 2 int params
            val dto = method.toDto("com.Example")

            dto.parameterCount shouldBe 2
        }

        test("parameterCount is 0 for no-arg methods") {
            val method = Method("run", "()V")
            val dto = method.toDto("com.Example")

            dto.parameterCount shouldBe 0
        }

        test("preserves name and descriptor") {
            val method = Method("calculate", "(II)I")
            val dto = method.toDto("com.Example")

            dto.name shouldBe "calculate"
            dto.descriptor shouldBe "(II)I"
        }

        test("maps switchCaseCount, distinctCalledClasses, isLambda and declaringClass") {
            val method = Method(
                "lambda\$run\$0",
                "()V",
                outgoingCalls = setOf(
                    methodCall("com.A", "lambda\$run\$0()V", "com.B", "b()V"),
                    methodCall("com.A", "lambda\$run\$0()V", "com.C", "c()V")
                ),
                switchCaseCount = 7
            )
            val dto = method.toDto("com.A")

            dto.switchCaseCount shouldBe 7
            dto.distinctCalledClasses shouldBe 2
            dto.isLambda shouldBe true
            dto.declaringClass shouldBe "com.A"
        }

        test("materializes fanIn and fanOut") {
            val method = Method(
                "target",
                "()V",
                incomingCalls = setOf(
                    methodCall("com.A", "a()V", "com.B", "target()V"),
                    methodCall("com.C", "c()V", "com.B", "target()V")
                ),
                outgoingCalls = setOf(
                    methodCall("com.B", "target()V", "com.D", "d()V")
                )
            )
            val dto = method.toDto("com.Example")

            dto.fanIn shouldBe 2
            dto.fanOut shouldBe 1
        }

        test("converts NaN couplingFactor to null") {
            val method = Method("isolated", "()V")
            val dto = method.toDto("com.Example")

            dto.couplingFactor shouldBe null
        }

        test("preserves non-NaN couplingFactor") {
            val method = Method(
                "balanced",
                "()V",
                incomingCalls = setOf(
                    methodCall("com.A", "a()V", "com.B", "balanced()V")
                ),
                outgoingCalls = setOf(
                    methodCall("com.B", "balanced()V", "com.C", "c()V")
                )
            )
            val dto = method.toDto("com.Example")

            dto.couplingFactor shouldBe 0.5
        }

        test("maps maxStack from method") {
            val method = Method("compute", "()V", maxStack = 7)
            val dto = method.toDto("com.Example")

            dto.maxStack shouldBe 7
        }

        test("maps maxLocals from method") {
            val method = Method("compute", "()V", maxLocals = 4)
            val dto = method.toDto("com.Example")

            dto.maxLocals shouldBe 4
        }
    }

    context("Class.toDto()") {
        test("maps visibility") {
            val clazz = Class(
                "com.example.Service",
                emptyList(),
                emptySet(),
                emptySet(),
                visibility = Visibility.PROTECTED
            )
            val dto = clazz.toDto()

            dto.visibility shouldBe Visibility.PROTECTED
        }

        test("maps isAbstract, isInterface, isEnum flags") {
            val abstractClass = Class("com.A", emptyList(), emptySet(), emptySet(), isAbstract = true)
            val interfaceClass = Class("com.I", emptyList(), emptySet(), emptySet(), isInterface = true)
            val enumClass = Class("com.E", emptyList(), emptySet(), emptySet(), isEnum = true)
            val plainClass = Class("com.P", emptyList(), emptySet(), emptySet())

            abstractClass.toDto().isAbstract shouldBe true
            abstractClass.toDto().isInterface shouldBe false
            abstractClass.toDto().isEnum shouldBe false

            interfaceClass.toDto().isInterface shouldBe true
            interfaceClass.toDto().isAbstract shouldBe false

            enumClass.toDto().isEnum shouldBe true
            plainClass.toDto().isAbstract shouldBe false
            plainClass.toDto().isInterface shouldBe false
            plainClass.toDto().isEnum shouldBe false
        }

        test("materializes publicMethodCount") {
            val methods = listOf(
                Method("pub1", "()V", visibility = Visibility.PUBLIC),
                Method("pub2", "()V", visibility = Visibility.PUBLIC),
                Method("priv", "()V", visibility = Visibility.PRIVATE)
            )
            val clazz = Class("com.example.Service", methods, emptySet(), emptySet())
            val dto = clazz.toDto()

            dto.publicMethodCount shouldBe 2
        }

        test("materializes internalCoupling") {
            val call = MethodCall("com.B", "caller()V", "com.B", "callee()V", DependencyType.DEPENDENCY)
            val method = Method("caller", "()V", outgoingCalls = setOf(call))
            val clazz = Class("com.B", listOf(method), emptySet(), emptySet())
            val dto = clazz.toDto()

            dto.internalCoupling shouldBe 1
        }

        test("maps depthOfInheritance and numberOfChildren") {
            val clazz = Class(
                "com.Child",
                emptyList(),
                emptySet(),
                emptySet(),
                depthOfInheritance = 3,
                numberOfChildren = 2
            )
            val dto = clazz.toDto()

            dto.depthOfInheritance shouldBe 3
            dto.numberOfChildren shouldBe 2
        }

        test("preserves class name") {
            val clazz = Class("com.example.Service", emptyList(), emptySet(), emptySet())
            val dto = clazz.toDto()

            dto.name shouldBe "com.example.Service"
        }

        test("materializes afferentCoupling and efferentCoupling") {
            val clazz = Class(
                "com.B",
                methods = emptyList(),
                incomingDependencies = setOf(
                    dependency("com.A", "com.B"),
                    dependency("com.C", "com.B")
                ),
                outgoingDependencies = setOf(
                    dependency("com.B", "com.D")
                )
            )
            val dto = clazz.toDto()

            dto.afferentCoupling shouldBe 2
            dto.efferentCoupling shouldBe 1
        }

        test("converts NaN instability to null") {
            val clazz = Class("com.Isolated", emptyList(), emptySet(), emptySet())
            val dto = clazz.toDto()

            dto.instability.shouldBeNull()
        }

        test("calculates instability correctly") {
            val clazz = Class(
                "com.B",
                methods = emptyList(),
                incomingDependencies = setOf(dependency("com.A", "com.B")),
                outgoingDependencies = setOf(dependency("com.B", "com.C"))
            )
            val dto = clazz.toDto()

            dto.instability shouldBe 0.5
        }

        test("maps methods to DTOs") {
            val method1 = Method("m1", "()V")
            val method2 = Method("m2", "(I)V")
            val clazz = Class(
                "com.Example",
                methods = listOf(method1, method2),
                incomingDependencies = emptySet(),
                outgoingDependencies = emptySet()
            )
            val dto = clazz.toDto()

            dto.methodCount shouldBe 2
            dto.methods.size shouldBe 2
            dto.methods[0].name shouldBe "m1"
            dto.methods[1].name shouldBe "m2"
        }
    }

    context("Package.toDto()") {
        test("includes publicClassCount") {
            val pkg = Package(
                "com.example",
                listOf(
                    Class("com.example.A", emptyList(), emptySet(), emptySet(), visibility = Visibility.PUBLIC),
                    Class("com.example.B", emptyList(), emptySet(), emptySet(), visibility = Visibility.PUBLIC),
                    Class("com.example.C", emptyList(), emptySet(), emptySet(), visibility = Visibility.PRIVATE)
                )
            )
            val dto = pkg.toDto(emptyMap())

            dto.publicClassCount shouldBe 2
        }

        test("includes class visibility breakdown counts") {
            val pkg = Package(
                "com.example",
                listOf(
                    Class("com.example.A", emptyList(), emptySet(), emptySet(), visibility = Visibility.PUBLIC),
                    Class("com.example.B", emptyList(), emptySet(), emptySet(), visibility = Visibility.PROTECTED),
                    Class(
                        "com.example.C",
                        emptyList(),
                        emptySet(),
                        emptySet(),
                        visibility = Visibility.PACKAGE_PRIVATE
                    ),
                    Class("com.example.D", emptyList(), emptySet(), emptySet(), visibility = Visibility.PRIVATE)
                )
            )
            val dto = pkg.toDto(emptyMap())

            dto.publicClassCount shouldBe 1
            dto.protectedClassCount shouldBe 1
            dto.packagePrivateClassCount shouldBe 1
            dto.privateClassCount shouldBe 1
        }

        test("preserves package name") {
            val pkg = Package("com.example", emptyList())
            val dto = pkg.toDto(emptyMap())

            dto.name shouldBe "com.example"
        }

        test("materializes package-level afferent and efferent coupling") {
            val class1 = Class(
                "com.pkg.A",
                methods = emptyList(),
                incomingDependencies = setOf(dependency("com.other.X", "com.pkg.A")),
                outgoingDependencies = setOf(dependency("com.pkg.A", "com.other.Y"))
            )
            val class2 = Class(
                "com.pkg.B",
                methods = emptyList(),
                incomingDependencies = setOf(dependency("com.other.Z", "com.pkg.B")),
                outgoingDependencies = emptySet()
            )
            val pkg = Package("com.pkg", listOf(class1, class2))
            val dto = pkg.toDto(emptyMap())

            dto.afferentCoupling shouldBe 2 // X->A, Z->B
            dto.efferentCoupling shouldBe 1 // A->Y
        }

        test("converts NaN instability to null for package with no external dependencies") {
            val pkg = Package("com.isolated", emptyList())
            val dto = pkg.toDto(emptyMap())

            dto.instability.shouldBeNull()
        }

        test("includes abstractness and distance from the package metrics, NaN distance as null") {
            val metrics = mapOf(
                "com.a" to PackageLevelMetrics(1, 3, 0.75, 0, 1.0, 0.5, 0.25),
                "com.b" to PackageLevelMetrics(0, 0, Double.NaN, 0, 1.0, 1.0, Double.NaN)
            )

            val a = Package("com.a", emptyList()).toDto(metrics)
            val b = Package("com.b", emptyList()).toDto(metrics)

            a.abstractness shouldBe 0.5
            a.distance shouldBe 0.25
            b.abstractness shouldBe 1.0
            b.distance.shouldBeNull()
        }

        test("maps classes to DTOs") {
            val class1 = Class("com.pkg.A", emptyList(), emptySet(), emptySet())
            val class2 = Class("com.pkg.B", emptyList(), emptySet(), emptySet())
            val pkg = Package("com.pkg", listOf(class1, class2))
            val dto = pkg.toDto(emptyMap())

            dto.classCount shouldBe 2
            dto.classes.size shouldBe 2
            dto.classes[0].name shouldBe "com.pkg.A"
            dto.classes[1].name shouldBe "com.pkg.B"
        }
    }

    context("PackageDependency.toDto()") {
        test("copies all fields") {
            val dep = PackageDependency("com.a", "com.b", 3)
            val dto = dep.toDto()

            dto.from shouldBe "com.a"
            dto.to shouldBe "com.b"
            dto.classCount shouldBe 3
        }
    }

    context("AnalysisResult.Success.toReportDto()") {
        test("calculates summary metrics") {
            val pkg1 = Package(
                "com.a",
                listOf(
                    Class("com.a.A1", emptyList(), emptySet(), emptySet()),
                    Class("com.a.A2", emptyList(), emptySet(), emptySet())
                )
            )
            val pkg2 = Package(
                "com.b",
                listOf(
                    Class("com.b.B1", emptyList(), emptySet(), emptySet())
                )
            )
            val result = AnalysisResult.Success(
                packages = listOf(pkg1, pkg2),
                packageDependencies = emptyList(),
                cycles = listOf(listOf("com.a", "com.b", "com.a")),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val dto = result.toReportDto()

            dto.totalPackages shouldBe 2
            dto.totalClasses shouldBe 3
            dto.cycleCount shouldBe 1
        }

        test("preserves cycles") {
            val cycle = listOf("com.a", "com.b", "com.c", "com.a")
            val result = AnalysisResult.Success(
                packages = emptyList(),
                packageDependencies = emptyList(),
                cycles = listOf(cycle),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val dto = result.toReportDto()

            dto.cycles shouldBe listOf(cycle)
        }

        test("maps packages and dependencies") {
            val pkg = Package("com.a", emptyList())
            val dep = PackageDependency("com.a", "com.b", 1)
            val result = AnalysisResult.Success(
                packages = listOf(pkg),
                packageDependencies = listOf(dep),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val dto = result.toReportDto()

            dto.packages.size shouldBe 1
            dto.packages[0].name shouldBe "com.a"
            dto.packageDependencies.size shouldBe 1
            dto.packageDependencies[0].from shouldBe "com.a"
        }

        test("includes timestamp in ISO format") {
            val result = AnalysisResult.Success(
                packages = emptyList(),
                packageDependencies = emptyList(),
                cycles = emptyList(),
                classCycles = emptyList(),
                packageMetrics = emptyMap()
            )
            val dto = result.toReportDto()

            // Timestamp should be in ISO-8601 format (basic validation)
            dto.timestamp.contains("T") shouldBe true
            dto.timestamp.contains("Z") shouldBe true
        }
    }

    context("method kinds") {
        test("maps the method kind") {
            Method("getA", "()I", kind = MethodKind.GETTER).toDto("com.A").kind shouldBe MethodKind.GETTER
            Method("x", "()V").toDto("com.A").kind shouldBe MethodKind.OTHER
        }

        test("maps class kind counts and ratios") {
            val clazz = Class(
                "com.A",
                listOf(
                    Method("<init>", "()V", instructionCount = 4, kind = MethodKind.CONSTRUCTOR),
                    Method("getA", "()I", instructionCount = 3, kind = MethodKind.GETTER),
                    Method("setA", "(I)V", instructionCount = 3, kind = MethodKind.SETTER),
                    Method("make", "()Lcom/B;", instructionCount = 4, kind = MethodKind.FACTORY),
                    Method("run", "()V", instructionCount = 4, kind = MethodKind.DELEGATE)
                ),
                emptySet(),
                emptySet()
            )
            val dto = clazz.toDto()

            dto.constructorCount shouldBe 1
            dto.getterCount shouldBe 1
            dto.setterCount shouldBe 1
            dto.factoryCount shouldBe 1
            dto.delegateCount shouldBe 1
            dto.accessorRatio shouldBe 0.5
            dto.delegationRatio shouldBe 0.25
        }

        test("undefined ratios are null") {
            val dto = Class("com.Empty", emptyList(), emptySet(), emptySet()).toDto()

            dto.accessorRatio.shouldBeNull()
            dto.delegationRatio.shouldBeNull()
        }
    }

    context("ATFD") {
        val bean = FieldRef("com.Bean", "x")
        val other = FieldRef("com.Other", "y")

        test("maps the method's ATFD") {
            Method("a", "()V", foreignDataAccesses = setOf(bean, other)).toDto("com.A").atfd shouldBe 2
        }

        test("maps the class's ATFD and ATFD classes") {
            val clazz = Class(
                "com.A",
                listOf(
                    Method("a", "()V", foreignDataAccesses = setOf(bean, other)),
                    Method("b", "()V", foreignDataAccesses = setOf(bean))
                ),
                emptySet(),
                emptySet()
            )
            val dto = clazz.toDto()

            dto.atfd shouldBe 2
            dto.atfdClasses shouldBe 2
        }
    }

    context("empty collections") {
        test("handles package with no classes") {
            val pkg = Package("com.empty", emptyList())
            val dto = pkg.toDto(emptyMap())

            dto.classCount shouldBe 0
            dto.classes shouldBe emptyList()
        }

        test("handles class with no methods") {
            val clazz = Class("com.Empty", emptyList(), emptySet(), emptySet())
            val dto = clazz.toDto()

            dto.methodCount shouldBe 0
            dto.methods shouldBe emptyList()
        }
    }
})
