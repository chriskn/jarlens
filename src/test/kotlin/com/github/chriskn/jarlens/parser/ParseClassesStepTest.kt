package com.github.chriskn.jarlens.parser

import com.github.chriskn.jarlens.model.jar.JarContents
import com.github.chriskn.jarlens.pipeline.Pipeline
import com.github.chriskn.jarlens.pipeline.PipelineInput
import com.github.chriskn.jarlens.pipeline.PipelineRun
import com.github.chriskn.jarlens.pipeline.PipelineRunner
import com.github.chriskn.jarlens.pipeline.ResultKey
import com.github.chriskn.jarlens.pipeline.Stage
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private val CONTENTS = ResultKey<JarContents>("contents")

private fun classBytes(className: String): ByteArray =
    checkNotNull(
        ParseClassesStepTest::class.java.classLoader.getResourceAsStream("$className.class")
    ).use { it.readBytes() }

private fun parse(classes: Map<String, ByteArray>): ParsedJar {
    val input = PipelineInput.Builder().with(CONTENTS, JarContents(classes, emptySet())).build()
    val run = PipelineRunner().run(Pipeline(listOf(Stage("Parse", listOf(ParseClassesStep(CONTENTS)))), input))
    return run.shouldBeInstanceOf<PipelineRun.Completed>().results[ParseClassesStep.PARSED_JAR]
}

class ParseClassesStepTest : FunSpec({

    test("parses the classes of the contents it is given, in their order") {
        val parsed = parse(
            linkedMapOf(
                "fixtures/cycles/zeta/Z.class" to classBytes("fixtures/cycles/zeta/Z"),
                "fixtures/cycles/alpha/A.class" to classBytes("fixtures/cycles/alpha/A")
            )
        )

        parsed.classes.map { it.name } shouldBe listOf("fixtures/cycles/zeta/Z", "fixtures/cycles/alpha/A")
        parsed.warnings shouldBe emptyList()
    }

    test("skips a class file that cannot be parsed, with a warning") {
        val parsed = parse(
            linkedMapOf(
                "com/example/Corrupt.class" to byteArrayOf(0, 1, 2, 3, 4, 5),
                "fixtures/cycles/zeta/Z.class" to classBytes("fixtures/cycles/zeta/Z")
            )
        )

        parsed.classes.map { it.name } shouldBe listOf("fixtures/cycles/zeta/Z")
        parsed.warnings.size shouldBe 1
        parsed.warnings.first().startsWith("skipping 'com/example/Corrupt.class': ") shouldBe true
    }

    test("a class file of an unsupported version is skipped with ASM's message") {
        val future = classBytes("fixtures/cycles/zeta/Z").also {
            it[6] = 0x7F
            it[7] = 0x7F
        }

        val parsed = parse(linkedMapOf("fixtures/cycles/zeta/Z.class" to future))

        parsed.classes shouldBe emptyList()
        parsed.warnings.single() shouldBe
            "skipping 'fixtures/cycles/zeta/Z.class': Unsupported class file version 32639.0"
    }

    test("a truncated class file is reported as truncated") {
        val truncated = classBytes("fixtures/cycles/zeta/Z").copyOf(16)

        val parsed = parse(linkedMapOf("fixtures/cycles/zeta/Z.class" to truncated))

        parsed.classes shouldBe emptyList()
        parsed.warnings.single().startsWith("skipping 'fixtures/cycles/zeta/Z.class': truncated class file") shouldBe
            true
    }
})
