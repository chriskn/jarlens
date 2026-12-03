package com.github.chriskn.jarlens.reader

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.pipeline.Pipeline
import com.github.chriskn.jarlens.pipeline.PipelineInput
import com.github.chriskn.jarlens.pipeline.PipelineRun
import com.github.chriskn.jarlens.pipeline.PipelineRunner
import com.github.chriskn.jarlens.pipeline.Stage
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.File

private fun read(jarPath: String): PipelineRun = PipelineRunner().run(
    Pipeline(
        listOf(Stage("Read", listOf(ReadJarStep()))),
        PipelineInput.Builder().with(ReadJarStep.JAR_PATH, jarPath).build()
    )
)

class ReadJarStepTest : FunSpec({

    test("produces the class files in JAR entry order and the service entries") {
        val jar = FixtureJar.build(
            listOf("fixtures/cycles/zeta", "fixtures/cycles/alpha"),
            mapOf("META-INF/services/fixtures.Plugin" to "# comment\nfixtures.cycles.zeta.Z\n")
        )

        val contents = read(jar.path).shouldBeInstanceOf<PipelineRun.Completed>().results[ReadJarStep.JAR_CONTENTS]

        contents.classes.keys.toList() shouldBe JarReader().readClasses(jar.path)
            .shouldBeInstanceOf<JarReadResult.Success>().classes.keys.toList()
        contents.classes.keys.first() shouldStartWith "fixtures/cycles/zeta/"
        contents.serviceEntries shouldBe setOf("fixtures/cycles/zeta/Z")
    }

    test("a JAR that cannot be read stops the run with the reader's message") {
        val missing = File("does-not-exist.jar").absolutePath

        val failed = read(missing).shouldBeInstanceOf<PipelineRun.Failed>()

        failed.step shouldBe "ReadJar"
        failed.message shouldBe JarReader().readClasses(missing).shouldBeInstanceOf<JarReadResult.Failure>().error
    }
})
