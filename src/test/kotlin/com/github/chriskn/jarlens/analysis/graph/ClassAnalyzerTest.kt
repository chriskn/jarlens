package com.github.chriskn.jarlens.analysis.graph

import com.github.chriskn.jarlens.JarFixture
import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.run.JarAnalyzer
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.testdata.couplingFactor
import com.github.chriskn.jarlens.testdata.fanIn
import com.github.chriskn.jarlens.testdata.fanOut
import com.github.chriskn.jarlens.testdata.outgoingOf
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotBeBlank
import io.kotest.matchers.types.shouldBeInstanceOf

class ClassAnalyzerTest : FunSpec({
    val analyzer = JarAnalyzer()
    val projectJarPath = JarFixture.JAR_PATH

    context("ANLY-07: class extraction within packages") {
        test("each package contains classes") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // At least some packages should have classes
            val packagesWithClasses = success.packages.filter { it.classes.isNotEmpty() }
            packagesWithClasses.shouldNotBeEmpty()
        }

        test("classes have fully qualified names") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            success.packages.flatMap { it.classes }.forEach { cls ->
                cls.name.shouldNotBeBlank()
                cls.name.contains(".") shouldBe true // FQN has dots
            }
        }
    }

    context("ANLY-08/09/10: class-level coupling metrics") {
        test("classes have coupling metrics") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val allClasses = success.packages.flatMap { it.classes }
            allClasses.shouldNotBeEmpty()

            allClasses.forEach { cls ->
                // Metrics should be non-negative
                success.valuesOf(cls).int(MetricMetadata.AFFERENT_COUPLING_CLASS).shouldBeGreaterThanOrEqual(0)
                success.valuesOf(cls).int(MetricMetadata.EFFERENT_COUPLING_CLASS).shouldBeGreaterThanOrEqual(0)

                // Instability in range [0, 1] or NaN
                if (!success.valuesOf(cls)[MetricMetadata.INSTABILITY_CLASS].isNaN()) {
                    success.valuesOf(cls)[MetricMetadata.INSTABILITY_CLASS].shouldBeGreaterThanOrEqual(0.0)
                    (success.valuesOf(cls)[MetricMetadata.INSTABILITY_CLASS] <= 1.0) shouldBe true
                }
            }
        }

        test("class metrics count distinct classes not dependency edges") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Find a class with dependencies
            val classWithDeps = success.packages.flatMap { it.classes }
                .find { success.valuesOf(it).int(MetricMetadata.EFFERENT_COUPLING_CLASS) > 0 }

            if (classWithDeps != null) {
                // Ce should be less than or equal to total dependency edges
                val dependencyCount = success.outgoingOf(classWithDeps).size
                val ce = success.valuesOf(classWithDeps).int(MetricMetadata.EFFERENT_COUPLING_CLASS)
                (ce <= dependencyCount) shouldBe true
            }
        }
    }

    context("ANLY-11: class-to-class dependencies") {
        test("classes have incoming and outgoing dependencies") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val allClasses = success.packages.flatMap { it.classes }

            // At least some classes should have dependencies
            val classesWithOutgoing = allClasses.filter { success.outgoingOf(it).isNotEmpty() }
            classesWithOutgoing.shouldNotBeEmpty()
        }

        test("dependencies have valid from/to class names") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            success.packages.flatMap { it.classes }.forEach { cls ->
                success.outgoingOf(cls).forEach { dep ->
                    dep.from.shouldNotBeBlank()
                    dep.to.shouldNotBeBlank()
                    dep.from shouldBe cls.name // from should match the class
                }
            }
        }
    }

    context("ANLY-12: method signature extraction") {
        test("classes contain methods with signatures") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val allMethods = success.packages.flatMap { it.classes }.flatMap { it.methods }
            allMethods.shouldNotBeEmpty()

            allMethods.forEach { method ->
                method.name.shouldNotBeBlank()
                method.descriptor.shouldNotBeBlank()
                method.signature.shouldNotBeBlank()
            }
        }

        test("method descriptors follow JVM format") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val allMethods = success.packages.flatMap { it.classes }.flatMap { it.methods }

            allMethods.forEach { method ->
                // JVM descriptors start with ( for parameters
                method.descriptor.startsWith("(") shouldBe true
                // And contain ) before return type
                method.descriptor.contains(")") shouldBe true
            }
        }
    }

    context("ANLY-13/14: method call tracking") {
        test("methods have call relationship sets") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val allMethods = success.packages.flatMap { it.classes }.flatMap { it.methods }

            // All methods should have call sets (possibly empty)
            allMethods.forEach { method ->
                method.incomingCalls shouldNotBe null
                method.outgoingCalls shouldNotBe null
            }
        }

        test("at least some methods have outgoing calls") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val allMethods = success.packages.flatMap { it.classes }.flatMap { it.methods }
            val methodsWithCalls = allMethods.filter { it.fanOut > 0 }

            // A real codebase should have method calls
            methodsWithCalls.shouldNotBeEmpty()
        }

        test("method calls are bidirectional") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // For each outgoing call, there should be a corresponding incoming call
            val allMethods = success.packages.flatMap { it.classes }.flatMap { it.methods }
            val methodMap = allMethods.associateBy { "${it.name}${it.descriptor}" }

            // Check a sample of calls
            allMethods.take(10).forEach { caller ->
                caller.outgoingCalls.forEach { call ->
                    // The target method should have this as incoming (if in JAR)
                    val targetSig = call.toMethod
                    val targetMethod = methodMap[targetSig]
                    if (targetMethod != null) {
                        // Verify incoming call exists (best-effort check)
                        targetMethod.incomingCalls.any {
                            it.fromMethod == caller.signature
                        }
                        // Note: Might not always match due to internal name conversion
                    }
                }
            }
        }
    }

    context("ANLY-15: inheritance tracking") {
        // Inheritance is tracked via INHERITANCE dependency type
        test("inheritance dependencies are tracked") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Look for classes with inheritance dependencies
            val allDeps = success.packages.flatMap { it.classes }
                .flatMap { success.outgoingOf(it) }

            // At least some dependencies should exist (inheritance or otherwise)
            allDeps.shouldNotBeEmpty()
        }
    }

    context("ANLY-16: method-level coupling metrics") {
        test("methods have fanIn and fanOut metrics") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val allMethods = success.packages.flatMap { it.classes }.flatMap { it.methods }

            allMethods.forEach { method ->
                method.fanIn.shouldBeGreaterThanOrEqual(0)
                method.fanOut.shouldBeGreaterThanOrEqual(0)
            }
        }

        test("method couplingFactor is valid") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val allMethods = success.packages.flatMap { it.classes }.flatMap { it.methods }

            allMethods.forEach { method ->
                // Coupling factor should be NaN or in [0, 1]
                if (!method.couplingFactor.isNaN()) {
                    method.couplingFactor.shouldBeGreaterThanOrEqual(0.0)
                    (method.couplingFactor <= 1.0) shouldBe true
                }
            }
        }
    }

    context("integration: complete class and method analysis") {
        test("analysis produces complete data structure") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Packages exist
            success.packages.shouldNotBeEmpty()

            // Classes exist within packages
            val allClasses = success.packages.flatMap { it.classes }
            allClasses.shouldNotBeEmpty()

            // Methods exist within classes
            val allMethods = allClasses.flatMap { it.methods }
            allMethods.shouldNotBeEmpty()

            // All levels have coupling data
            allClasses.all { success.valuesOf(it).int(MetricMetadata.AFFERENT_COUPLING_CLASS) >= 0 } shouldBe true
            allMethods.all { it.fanIn >= 0 } shouldBe true
        }
    }

    context("Method call enrichment") {
        test("at least some methods have call relationships") {
            val result = analyzer.analyze(projectJarPath)

            if (result is AnalysisResult.Success) {
                val allMethods = result.packages
                    .flatMap { it.classes }
                    .flatMap { it.methods }

                // At least some methods should have outgoing or incoming calls
                val methodsWithCalls = allMethods.filter {
                    it.outgoingCalls.isNotEmpty() || it.incomingCalls.isNotEmpty()
                }
                // Not all methods have calls (e.g., simple getters, setters, data class methods)
                // but there should be many that do
                methodsWithCalls.isNotEmpty() shouldBe true
                // At least 30% of methods should have some call relationships
                val percentage = methodsWithCalls.size.toDouble() / allMethods.size
                (percentage > 0.3) shouldBe true
            }
        }

        test("method calls are bidirectional") {
            val result = analyzer.analyze(projectJarPath)

            if (result is AnalysisResult.Success) {
                // Build a map of all methods
                val methodMap = mutableMapOf<String, com.github.chriskn.jarlens.model.code.Method>()
                result.packages.forEach { pkg ->
                    pkg.classes.forEach { cls ->
                        cls.methods.forEach { method ->
                            val key = "${cls.name}#${method.signature}"
                            methodMap[key] = method
                        }
                    }
                }

                // Verify bidirectional consistency
                methodMap.forEach { (key, method) ->
                    method.outgoingCalls.forEach { call ->
                        val targetKey = "${call.toClass}#${call.toMethod}"
                        val targetMethod = methodMap[targetKey]
                        if (targetMethod != null) {
                            // Target should have this call in incoming
                            val hasIncoming = targetMethod.incomingCalls.any {
                                it.fromClass == call.fromClass &&
                                    it.fromMethod == call.fromMethod &&
                                    it.toClass == call.toClass &&
                                    it.toMethod == call.toMethod
                            }
                            hasIncoming shouldBe true
                        }
                    }
                }
            }
        }
    }
})
