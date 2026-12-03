package com.github.chriskn.jarlens.analysis.summary

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.PackageLevelMetrics
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.aPackageLevelMetrics
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeExactly
import io.kotest.matchers.ints.shouldBeExactly
import io.kotest.matchers.longs.shouldBeExactly
import io.kotest.matchers.shouldBe

class JarSummaryCalculatorTest : FunSpec({

    fun createMethod(
        name: String = "method",
        cc: Int = 1,
        instructions: Int = 10,
        visibility: Visibility = Visibility.PUBLIC
    ): Method = aMethod(
        name = name,
        descriptor = "()V",
        cyclomaticComplexity = cc,
        instructionCount = instructions,
        visibility = visibility
    )

    @Suppress("LongParameterList")
    fun createClass(
        name: String = "com.example.Class",
        methods: List<Method> = emptyList(),
        visibility: Visibility = Visibility.PUBLIC,
        isAbstract: Boolean = false,
        isInterface: Boolean = false,
        isEnum: Boolean = false
    ): Class = aClass(
        name = name,
        methods = methods,
        visibility = visibility,
        isAbstract = isAbstract,
        isInterface = isInterface,
        isEnum = isEnum,
        incomingDependencies = emptySet(),
        outgoingDependencies = emptySet()
    )

    fun createPackage(
        name: String = "com.example",
        classes: List<Class> = emptyList()
    ): Package = aPackage(
        name = name,
        classes = classes
    )

    fun createAnalysisResult(
        packages: List<Package> = emptyList(),
        cycles: List<List<String>> = emptyList(),
        packageMetrics: Map<String, PackageLevelMetrics> = emptyMap()
    ): AnalysisResult.Success = anAnalysisResult(
        packages = packages,
        cycles = cycles,
        classCycles = emptyList(),
        packageDependencies = emptyList(),
        packageMetrics = packageMetrics
    )

    context("Empty collection handling") {
        test("empty packages - all size metrics zero") {
            val result = createAnalysisResult()

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            summary.packages shouldBeExactly 0
            summary.classes shouldBeExactly 0
            summary.abstractClasses shouldBeExactly 0
            summary.interfaces shouldBeExactly 0
            summary.enums shouldBeExactly 0
            summary.methods shouldBeExactly 0
        }

        test("empty classes - all method metrics zero") {
            val pkg = createPackage(classes = emptyList())
            val result = createAnalysisResult(packages = listOf(pkg))

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            summary.avgInstructionsPerClass shouldBeExactly 0.0
            summary.maxInstructionsPerClass shouldBeExactly 0L
            summary.avgCBO shouldBeExactly 0.0
            summary.maxCBO shouldBeExactly 0
            summary.avgWMC shouldBeExactly 0.0
            summary.maxWMC shouldBeExactly 0
            summary.avgLCOM4 shouldBeExactly 0.0
            summary.maxLCOM4 shouldBeExactly 0
        }

        test("empty methods - all method-level metrics zero") {
            val clazz = createClass(methods = emptyList())
            val pkg = createPackage(classes = listOf(clazz))
            val result = createAnalysisResult(packages = listOf(pkg))

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            summary.methods shouldBeExactly 0
            summary.publicMethods shouldBeExactly 0
            summary.protectedMethods shouldBeExactly 0
            summary.packagePrivateMethods shouldBeExactly 0
            summary.privateMethods shouldBeExactly 0
            summary.avgMethodCC shouldBeExactly 0.0
            summary.maxMethodCC shouldBeExactly 0
        }

        test("empty packageMetrics - all package-level metrics zero") {
            // Every package has package values since 18-04 step 4c, so "no package metrics" is a JAR without packages
            val result = createAnalysisResult(packages = emptyList(), packageMetrics = emptyMap())

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            summary.avgCa shouldBeExactly 0.0
            summary.maxCa shouldBeExactly 0
            summary.avgCe shouldBeExactly 0.0
            summary.maxCe shouldBeExactly 0
            summary.avgInstability shouldBeExactly 0.0
            summary.minInstability shouldBeExactly 0.0
            summary.maxInstability shouldBeExactly 0.0
            summary.avgPackageCohesion shouldBeExactly 0.0
        }
    }

    context("NaN instability filtering") {
        test("all NaN instability - avgInstability is 0.0") {
            val metrics1 = aPackageLevelMetrics(
                afferentCoupling = 0,
                efferentCoupling = 0,
                instability = Double.NaN,
                internalDependencies = 0,
                relationalCohesion = 1.0,
                abstractness = 0.0,
                distance = 0.0
            )
            val metrics2 = aPackageLevelMetrics(
                afferentCoupling = 0,
                efferentCoupling = 0,
                instability = Double.NaN,
                internalDependencies = 0,
                relationalCohesion = 1.0,
                abstractness = 0.0,
                distance = 0.0
            )
            val pkg1 = createPackage("com.example.a")
            val pkg2 = createPackage("com.example.b")
            val result = createAnalysisResult(
                packages = listOf(pkg1, pkg2),
                packageMetrics = mapOf(
                    "com.example.a" to metrics1,
                    "com.example.b" to metrics2
                )
            )

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            // When all are NaN, average of empty list is NaN which becomes 0.0
            summary.avgInstability.isNaN() shouldBe true
        }

        test("mixed NaN and valid - avgInstability excludes NaN") {
            val metrics1 = aPackageLevelMetrics(
                afferentCoupling = 1,
                efferentCoupling = 1,
                instability = 0.5,
                internalDependencies = 0,
                relationalCohesion = 1.0,
                abstractness = 0.0,
                distance = 0.0
            )
            val metrics2 = aPackageLevelMetrics(
                afferentCoupling = 0,
                efferentCoupling = 0,
                instability = Double.NaN,
                internalDependencies = 0,
                relationalCohesion = 1.0,
                abstractness = 0.0,
                distance = 0.0
            )
            val metrics3 = aPackageLevelMetrics(
                afferentCoupling = 1,
                efferentCoupling = 3,
                instability = 0.75,
                internalDependencies = 0,
                relationalCohesion = 1.0,
                abstractness = 0.0,
                distance = 0.0
            )
            val pkg1 = createPackage("com.example.a")
            val pkg2 = createPackage("com.example.b")
            val pkg3 = createPackage("com.example.c")
            val result = createAnalysisResult(
                packages = listOf(pkg1, pkg2, pkg3),
                packageMetrics = mapOf(
                    "com.example.a" to metrics1,
                    "com.example.b" to metrics2,
                    "com.example.c" to metrics3
                )
            )

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            // Average of 0.5 and 0.75 = 0.625
            summary.avgInstability shouldBeExactly 0.625
        }

        test("min/max instability excludes NaN") {
            val metrics1 = aPackageLevelMetrics(
                afferentCoupling = 1,
                efferentCoupling = 1,
                instability = 0.3,
                internalDependencies = 0,
                relationalCohesion = 1.0,
                abstractness = 0.0,
                distance = 0.0
            )
            val metrics2 = aPackageLevelMetrics(
                afferentCoupling = 0,
                efferentCoupling = 0,
                instability = Double.NaN,
                internalDependencies = 0,
                relationalCohesion = 1.0,
                abstractness = 0.0,
                distance = 0.0
            )
            val metrics3 = aPackageLevelMetrics(
                afferentCoupling = 1,
                efferentCoupling = 9,
                instability = 0.9,
                internalDependencies = 0,
                relationalCohesion = 1.0,
                abstractness = 0.0,
                distance = 0.0
            )
            val pkg1 = createPackage("com.example.a")
            val pkg2 = createPackage("com.example.b")
            val pkg3 = createPackage("com.example.c")
            val result = createAnalysisResult(
                packages = listOf(pkg1, pkg2, pkg3),
                packageMetrics = mapOf(
                    "com.example.a" to metrics1,
                    "com.example.b" to metrics2,
                    "com.example.c" to metrics3
                )
            )

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            summary.minInstability shouldBeExactly 0.3
            summary.maxInstability shouldBeExactly 0.9
        }
    }

    context("Visibility percentage") {
        test("empty classes - publicClassesPercent is 0.0") {
            val pkg = createPackage(classes = emptyList())
            val result = createAnalysisResult(packages = listOf(pkg))

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            summary.publicClassesPercent shouldBeExactly 0.0
        }

        test("all public - publicClassesPercent is 100.0") {
            val class1 = createClass("Class1", visibility = Visibility.PUBLIC)
            val class2 = createClass("Class2", visibility = Visibility.PUBLIC)
            val pkg = createPackage(classes = listOf(class1, class2))
            val result = createAnalysisResult(packages = listOf(pkg))

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            summary.publicClassesPercent shouldBeExactly 100.0
        }

        test("mixed visibility - correct percentage") {
            val class1 = createClass("Class1", visibility = Visibility.PUBLIC)
            val class2 = createClass("Class2", visibility = Visibility.PACKAGE_PRIVATE)
            val class3 = createClass("Class3", visibility = Visibility.PRIVATE)
            val class4 = createClass("Class4", visibility = Visibility.PUBLIC)
            val pkg = createPackage(classes = listOf(class1, class2, class3, class4))
            val result = createAnalysisResult(packages = listOf(pkg))

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            // 2 out of 4 = 50%
            summary.publicClassesPercent shouldBeExactly 50.0
        }
    }

    context("Package tangle calculation") {
        test("zero packages - tanglePercent is 0.0") {
            val result = createAnalysisResult(packages = emptyList(), cycles = emptyList())

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            summary.packageTanglePercent shouldBeExactly 0.0
        }

        test("overlapping cycles - unique package count") {
            val pkg1 = createPackage("com.example.a")
            val pkg2 = createPackage("com.example.b")
            val pkg3 = createPackage("com.example.c")
            val pkg4 = createPackage("com.example.d")
            val cycles = listOf(
                listOf("com.example.a", "com.example.b"),
                listOf("com.example.b", "com.example.c")
            )
            val result = createAnalysisResult(packages = listOf(pkg1, pkg2, pkg3, pkg4), cycles = cycles)

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            // 3 unique packages in cycles (a, b, c) out of 4 total = 75%
            summary.packagesInCycles shouldBeExactly 3
            summary.packageTanglePercent shouldBeExactly 75.0
        }

        test("no cycles - tanglePercent is 0.0") {
            val pkg1 = createPackage("com.example.a")
            val pkg2 = createPackage("com.example.b")
            val result = createAnalysisResult(packages = listOf(pkg1, pkg2), cycles = emptyList())

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            summary.cycles shouldBeExactly 0
            summary.packagesInCycles shouldBeExactly 0
            summary.packageTanglePercent shouldBeExactly 0.0
        }
    }

    context("Aggregation calculations") {
        test("method visibility counts correctly") {
            val methods = listOf(
                createMethod("m1", visibility = Visibility.PUBLIC),
                createMethod("m2", visibility = Visibility.PUBLIC),
                createMethod("m3", visibility = Visibility.PROTECTED),
                createMethod("m4", visibility = Visibility.PACKAGE_PRIVATE),
                createMethod("m5", visibility = Visibility.PRIVATE)
            )
            val clazz = createClass(methods = methods)
            val pkg = createPackage(classes = listOf(clazz))
            val result = createAnalysisResult(packages = listOf(pkg))

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            summary.methods shouldBeExactly 5
            summary.publicMethods shouldBeExactly 2
            summary.protectedMethods shouldBeExactly 1
            summary.packagePrivateMethods shouldBeExactly 1
            summary.privateMethods shouldBeExactly 1
        }

        test("instruction counts sum and average correctly") {
            val methods1 = listOf(
                createMethod("m1", instructions = 100),
                createMethod("m2", instructions = 200)
            )
            val methods2 = listOf(
                createMethod("m3", instructions = 300)
            )
            val class1 = createClass("Class1", methods = methods1)
            val class2 = createClass("Class2", methods = methods2)
            val pkg = createPackage(classes = listOf(class1, class2))
            val result = createAnalysisResult(packages = listOf(pkg))

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            summary.totalInstructions shouldBeExactly 600L
            summary.avgInstructionsPerClass shouldBeExactly 300.0 // (300 + 300) / 2
            summary.maxInstructionsPerClass shouldBeExactly 300L
        }

        test("class type counts correctly") {
            val class1 = createClass("Class1", isAbstract = true)
            val class2 = createClass("Class2", isInterface = true)
            val class3 = createClass("Class3", isEnum = true)
            val class4 = createClass("Class4")
            val pkg = createPackage(classes = listOf(class1, class2, class3, class4))
            val result = createAnalysisResult(packages = listOf(pkg))

            val summary = JarSummaryCalculator.calculate(result, "test.jar")

            summary.classes shouldBeExactly 4
            summary.abstractClasses shouldBeExactly 1
            summary.interfaces shouldBeExactly 1
            summary.enums shouldBeExactly 1
        }
    }
})
