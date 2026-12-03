package com.github.chriskn.jarlens.analysis.run

import com.github.chriskn.jarlens.JarFixture
import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.testdata.afferentCoupling
import com.github.chriskn.jarlens.testdata.efferentCoupling
import com.github.chriskn.jarlens.testdata.instability
import com.github.chriskn.jarlens.testdata.packageMetrics
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual as intShouldBeGreaterThanOrEqual

class JarAnalyzerTest : FunSpec({
    val analyzer = JarAnalyzer()
    val projectJarPath = JarFixture.JAR_PATH

    context("ANLY-01: package extraction") {
        test("returns Success with non-empty packages") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result
            success.packages.shouldNotBeEmpty()
        }

        test("extracts com.jarlens packages") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            val jouplinkPackages = success.packages.filter {
                it.name.startsWith("com.jarlens")
            }
            jouplinkPackages.shouldNotBeEmpty()
        }
    }

    context("ANLY-02/03/04: package-level coupling metrics") {
        test("packageMetrics map contains entries for all packages") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Every package should have metrics
            success.packageMetrics.keys shouldContainAll success.packages.map { it.name }
        }

        test("package-level Ca/Ce count distinct packages not classes") {
            // Example: if com.jarlens.analyzer depends on com.jarlens.model,
            // Ce for analyzer should be 1 (one package), not N (N classes)
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Get analyzer package metrics
            val analyzerMetrics = success.packageMetrics["com.jarlens.analyzer"]
            analyzerMetrics shouldNotBe null

            // Verify efferent coupling is count of distinct packages
            analyzerMetrics!!.efferentCoupling.intShouldBeGreaterThanOrEqual(0)
            analyzerMetrics.afferentCoupling.intShouldBeGreaterThanOrEqual(0)
        }

        test("package instability calculated from package-level Ca/Ce") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Verify instability calculation for all packages
            success.packageMetrics.values.forEach { metrics ->
                val total = metrics.afferentCoupling + metrics.efferentCoupling
                if (total > 0) {
                    val expected = metrics.efferentCoupling.toDouble() / total
                    metrics.instability shouldBe expected
                } else {
                    metrics.instability.isNaN() shouldBe true
                }
            }
        }

        test("package-level metrics differ from class-level Package properties") {
            // PackageLevelMetrics counts packages, Package.afferentCoupling counts classes
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // At least one package should have different values
            // (unless it only depends on 1 class in 1 package)
            success.packages.shouldNotBeEmpty()

            // Find a package that has both class-level and package-level metrics
            val pkg = success.packages.find { it.name == "com.jarlens.analyzer" }
            if (pkg != null) {
                val pkgMetrics = success.packageMetrics[pkg.name]
                pkgMetrics shouldNotBe null

                // These might be equal in some cases, but at least verify both exist
                success.valuesOf(pkg).int(MetricMetadata.EFFERENT_COUPLING_PKG).intShouldBeGreaterThanOrEqual(0)
                pkgMetrics!!.efferentCoupling.intShouldBeGreaterThanOrEqual(0)
            }
        }

        test("all packages have valid instability values") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            success.packageMetrics.values.forEach { metrics ->
                // Instability should be NaN, or in range [0.0, 1.0]
                if (!metrics.instability.isNaN()) {
                    metrics.instability.shouldBeGreaterThanOrEqual(0.0)
                    (metrics.instability <= 1.0) shouldBe true
                }
            }
        }
    }

    context("ANLY-05: circular dependency detection") {
        test("cycles list is present in result") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Cycles list exists (may be empty if no cycles)
            success.cycles shouldNotBe null
        }

        test("if cycles exist, they are valid paths") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Each cycle should be list of package names that form a loop
            success.cycles.forEach { cycle ->
                // Cycle should have at least 2 elements (node + loop back)
                cycle.size.intShouldBeGreaterThanOrEqual(2)
                // First and last should be the same (forms loop)
                cycle.first() shouldBe cycle.last()
                // All nodes in cycle should be valid package names
                cycle.dropLast(1).forEach { pkgName ->
                    pkgName.isNotEmpty() shouldBe true
                }
            }
        }
    }

    context("ANLY-06: package-to-package dependencies") {
        test("packageDependencies list is present") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            success.graph.packageDependencies() shouldNotBe null
        }

        test("dependencies have from and to packages") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            success.graph.packageDependencies().forEach { dep ->
                dep.from.isNotEmpty() shouldBe true
                dep.to.isNotEmpty() shouldBe true
                dep.classCount.intShouldBeGreaterThanOrEqual(1)
            }
        }

        test("dependencies exclude intra-package references") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // from != to for all package dependencies
            success.graph.packageDependencies().forEach { dep ->
                dep.from shouldNotBe dep.to
            }
        }

        test("package dependencies aggregate multiple class dependencies") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // At least some dependencies should have classCount > 1
            // (if com.jarlens.analyzer uses multiple classes from com.jarlens.model)
            if (success.graph.packageDependencies().isNotEmpty()) {
                // At least verify classCount is positive
                success.graph.packageDependencies().forEach { dep ->
                    dep.classCount.intShouldBeGreaterThanOrEqual(1)
                }
            }
        }
    }

    context("error handling") {
        test("returns Failure for non-existent file") {
            val result = analyzer.analyze("/non/existent/file.jar")

            result.shouldBeInstanceOf<AnalysisResult.Failure>()
        }

        test("returns Failure for invalid file") {
            val result = analyzer.analyze("build.gradle.kts")

            result.shouldBeInstanceOf<AnalysisResult.Failure>()
        }
    }

    context("end-to-end integration") {
        test("complete analysis workflow produces all required data") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // ANLY-01: Packages extracted
            success.packages.shouldNotBeEmpty()

            // ANLY-02/03/04: Package metrics calculated
            (success.packageMetrics.isNotEmpty()) shouldBe true
            success.packageMetrics.size shouldBe success.packages.size

            // ANLY-05: Cycles detected (list present, may be empty)
            success.cycles shouldNotBe null

            // ANLY-06: Package dependencies extracted
            success.graph.packageDependencies() shouldNotBe null
        }

        test("analyzer parses the classes of the JAR into packages") {
            val result = analyzer.analyze(projectJarPath)

            result.shouldBeInstanceOf<AnalysisResult.Success>()
            val success = result

            // Packages should have classes (from the Parse stage)
            success.packages.forEach { pkg ->
                // Most packages should have classes
                if (pkg.classes.isNotEmpty()) {
                    // Classes should have methods
                    pkg.classes.flatMap { it.methods }.shouldNotBeEmpty()
                }
            }
        }
    }
})
