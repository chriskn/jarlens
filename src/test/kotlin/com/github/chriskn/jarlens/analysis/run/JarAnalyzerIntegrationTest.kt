package com.github.chriskn.jarlens.analysis.run

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.JarFixture
import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.testdata.afferentCoupling
import com.github.chriskn.jarlens.testdata.couplingFactor
import com.github.chriskn.jarlens.testdata.efferentCoupling
import com.github.chriskn.jarlens.testdata.fanIn
import com.github.chriskn.jarlens.testdata.fanOut
import com.github.chriskn.jarlens.testdata.incomingOf
import com.github.chriskn.jarlens.testdata.instability
import com.github.chriskn.jarlens.testdata.outgoingOf
import com.github.chriskn.jarlens.testdata.packageMetrics
import com.github.chriskn.jarlens.testdata.publicMethodCount
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotBeBlank
import io.kotest.matchers.types.shouldBeInstanceOf
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes
import java.io.File
import java.util.jar.JarEntry
import java.util.jar.JarFile
import java.util.jar.JarOutputStream

private val ANONYMOUS_NAME = Regex(".*\\$\\d+$")
private const val VISIBILITIES = "fixtures/visibility/Visibilities.class"

/** Analyses the JAR of the visibility fixture (one class) with one more class file, made from the fixture class. */
private fun analyzeWith(entry: String, content: (fixtureClass: ByteArray) -> ByteArray): AnalysisResult.Success {
    val fixture = JarFile(FixtureJar.build("fixtures/visibility")).use { jar ->
        jar.getInputStream(jar.getEntry(VISIBILITIES)).use { it.readBytes() }
    }
    val jar = File.createTempFile("class-files", ".jar").apply { deleteOnExit() }
    JarOutputStream(jar.outputStream()).use { out ->
        mapOf(VISIBILITIES to fixture, entry to content(fixture)).forEach { (name, bytes) ->
            out.putNextEntry(JarEntry(name))
            out.write(bytes)
            out.closeEntry()
        }
    }
    val result = JarAnalyzer().analyze(jar.path)
    result.shouldBeInstanceOf<AnalysisResult.Success>()
    return result
}

private fun moduleInfo(): ByteArray = ClassWriter(0).apply {
    visit(Opcodes.V21, Opcodes.ACC_MODULE, "module-info", null, null, null)
    visitModule("fixtures.visibility", 0, null).visitEnd()
    visitEnd()
}.toByteArray()

/** As javac writes it: a synthetic interface without members. */
private fun packageInfo(): ByteArray = ClassWriter(0).apply {
    val access = Opcodes.ACC_INTERFACE or Opcodes.ACC_ABSTRACT or Opcodes.ACC_SYNTHETIC
    visit(Opcodes.V21, access, "fixtures/visibility/package-info", null, "java/lang/Object", null)
    visitEnd()
}.toByteArray()

/**
 * The old JAR (`src/test/resources/jarlens.jar`) through the whole analysis: reader, parser, resolve, graph, metrics
 * and structure. The JAR is analysed once; the tests state invariants that hold for any JAR (names, ranges, both
 * directions of a relation) and the exact shape of a few classes of this one. What the old JAR does not hold (a
 * multi-release variant, module-info, package-info) comes from a small JAR made for the test.
 */
class JarAnalyzerIntegrationTest : FunSpec({

    val success: AnalysisResult.Success by lazy {
        JarAnalyzer().analyze(JarFixture.JAR_PATH).also { it.shouldBeInstanceOf<AnalysisResult.Success>() }
            as AnalysisResult.Success
    }
    val classes by lazy { success.packages.flatMap { it.classes } }
    val methods: List<Method> by lazy { classes.flatMap { it.methods } }

    context("packages and classes") {
        test("the packages of the JAR hold its classes under their fully qualified names") {
            success.packages.map { it.name }.filter { it.startsWith("com.jarlens") }.shouldNotBeEmpty()
            classes.forEach { cls ->
                cls.name.shouldNotBeBlank()
                cls.name.contains(".") shouldBe true
            }
        }

        test("a class lies in the package of its name") {
            success.packages.forEach { pkg -> pkg.classes.forEach { it.name.startsWith(pkg.name) shouldBe true } }
        }

        test("module-info, anonymous classes and the standard library are not classes of the result") {
            classes.none { it.name.contains("module-info") } shouldBe true
            classes.none { it.name.matches(ANONYMOUS_NAME) } shouldBe true
        }
    }

    context("class files that are no classes of their own") {
        test("the variant of a class under META-INF/versions is not a second class") {
            val result = analyzeWith("META-INF/versions/17/$VISIBILITIES") { it }

            result.packages.flatMap { it.classes }.map { it.name } shouldBe listOf("fixtures.visibility.Visibilities")
        }

        test("module-info is no class and makes no default package") {
            val result = analyzeWith("module-info.class") { moduleInfo() }

            result.packages.map { it.name } shouldBe listOf("fixtures.visibility")
        }

        test("package-info is no interface and does not raise the abstractness") {
            val result = analyzeWith("fixtures/visibility/package-info.class") { packageInfo() }

            result.valuesOf(result.packages.single())[MetricMetadata.ABSTRACTNESS] shouldBe 0.0
        }
    }

    context("class dependencies") {
        test("every dependency of a class starts at that class and ends at a class of the JAR") {
            val names = classes.map { it.name }.toSet()
            classes.forEach { cls ->
                success.outgoingOf(cls).forEach { dep ->
                    dep.from shouldBe cls.name
                    names.contains(dep.to) shouldBe true
                }
                success.incomingOf(cls).forEach { dep ->
                    dep.to shouldBe cls.name
                    names.contains(dep.from) shouldBe true
                }
            }
        }

        test("an outgoing dependency is an incoming dependency of its target") {
            val byName = classes.associateBy { it.name }
            classes.forEach { cls ->
                success.outgoingOf(cls).forEach { dep ->
                    val target = byName.getValue(dep.to)
                    success.incomingOf(target).any { it.from == cls.name && it.to == dep.to } shouldBe true
                }
            }
        }

        test("no dependency names the standard library") {
            val all = classes.flatMap { success.outgoingOf(it) + success.incomingOf(it) }
            all.shouldNotBeEmpty()
            listOf("java.", "kotlin.").forEach { prefix ->
                all.none { it.from.startsWith(prefix) || it.to.startsWith(prefix) } shouldBe true
            }
        }

        test("Ce and Ca of a class are in range and count classes, not dependency edges") {
            classes.forEach { cls ->
                val values = success.valuesOf(cls)
                val ce = values.int(MetricMetadata.EFFERENT_COUPLING_CLASS)
                (ce >= 0 && values.int(MetricMetadata.AFFERENT_COUPLING_CLASS) >= 0) shouldBe true
                (ce <= success.outgoingOf(cls).size) shouldBe true
                val instability = values[MetricMetadata.INSTABILITY_CLASS]
                (instability.isNaN() || instability in 0.0..1.0) shouldBe true
            }
        }
    }

    context("package dependencies and cycles") {
        test("a package dependency connects two different packages through at least one class dependency") {
            val dependencies = success.graph.packageDependencies()
            dependencies.shouldNotBeEmpty()
            dependencies.forEach { dep ->
                dep.from.isNotEmpty() shouldBe true
                dep.to.isNotEmpty() shouldBe true
                dep.from shouldNotBe dep.to
                (dep.classCount >= 1) shouldBe true
            }
        }

        test("a cycle is a closed path of package names") {
            success.cycles.forEach { cycle ->
                (cycle.size >= 2) shouldBe true
                cycle.first() shouldBe cycle.last()
                cycle.forEach { it.isNotEmpty() shouldBe true }
            }
        }

        test("every package has package values; Ca and Ce are counts and instability is Ce over Ca + Ce") {
            success.packageMetrics.keys shouldContainAll success.packages.map { it.name }
            success.packageMetrics.values.forEach { metrics ->
                (metrics.afferentCoupling >= 0 && metrics.efferentCoupling >= 0) shouldBe true
                val total = metrics.afferentCoupling + metrics.efferentCoupling
                if (total > 0) {
                    metrics.instability shouldBe metrics.efferentCoupling.toDouble() / total
                } else {
                    metrics.instability.isNaN() shouldBe true
                }
            }
        }
    }

    context("methods") {
        test("a method has a name, a JVM descriptor and a signature") {
            methods.shouldNotBeEmpty()
            methods.forEach { method ->
                method.name.shouldNotBeBlank()
                method.descriptor.startsWith("(") shouldBe true
                method.descriptor.contains(")") shouldBe true
                method.signature.shouldNotBeBlank()
            }
        }

        test("stack and locals are read from the bytecode") {
            methods.all { it.maxStack >= 0 && it.maxLocals >= 0 } shouldBe true
            methods.any { it.maxStack > 0 } shouldBe true
            methods.any { it.maxLocals > 0 } shouldBe true
        }

        test("fan in and fan out are counts and the coupling factor is NaN or a ratio") {
            methods.forEach { method ->
                (method.fanIn >= 0 && method.fanOut >= 0) shouldBe true
                (method.couplingFactor.isNaN() || method.couplingFactor in 0.0..1.0) shouldBe true
            }
        }

        test("most methods call or are called, and every call is listed at both ends") {
            val withCalls = methods.filter { it.outgoingCalls.isNotEmpty() || it.incomingCalls.isNotEmpty() }
            (withCalls.size.toDouble() / methods.size > 0.3) shouldBe true

            // a merged class can hold several methods of one signature: the declaring class tells them apart
            val byKey = classes
                .flatMap { cls -> cls.methods.map { "${cls.declaringClassOf(it)}#${it.signature}" to it } }
                .toMap()
            byKey.size shouldBe methods.size
            byKey.values.forEach { method ->
                method.outgoingCalls.forEach { call ->
                    val target = byKey["${call.toDeclaringClass}#${call.toMethod}"]
                    if (target != null) {
                        target.incomingCalls.contains(call) shouldBe true
                    }
                }
            }
        }
    }

    context("constructors") {
        val cycleDetector by lazy { classes.single { it.name == "com.jarlens.analyzer.CycleDetector" } }

        test("a constructor is a method of its class and counts as a public method") {
            cycleDetector.methods.any { it.name == "<init>" } shouldBe true
            // detectCycles() and the public <init>()
            cycleDetector.publicMethodCount shouldBe 2
        }

        test("the synthetic Kotlin constructor with a default constructor marker is not a method") {
            val analyzer = classes.single { it.name == "com.jarlens.analyzer.PackageAnalyzer" }

            analyzer.methods.none { it.name == "<init>" && it.descriptor.contains("DefaultConstructorMarker") } shouldBe
                true
        }
    }
})
