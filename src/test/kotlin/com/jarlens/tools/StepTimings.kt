package com.jarlens.tools

import com.jarlens.analyzer.PackageAnalyzer
import com.jarlens.model.AnalysisResult
import com.jarlens.pipeline.Stage
import com.jarlens.pipeline.Step
import com.jarlens.pipeline.StepListener
import kotlin.time.Duration

/**
 * Measures how long each step of the analysis pipeline takes (18-02 step 6; the basis for the parallel stages of
 * 18-06). Analyses the JAR `args[0]` `args[1]` times in one JVM and prints the duration of every step per run, in
 * milliseconds, as a tab-separated table. The first run includes JIT warm-up.
 *
 * Run via the `stepTimings` Gradle task; never invoked by a normal test run.
 */
fun main(args: Array<String>) {
    val jar = args.getOrElse(0) { "hibernate-core-7.3.0.CR2.jar" }
    val runs = args.getOrElse(1) { "3" }.toInt()
    val timings = List(runs) { LinkedHashMap<String, Duration>() }

    timings.forEach { run ->
        val listener = object : StepListener {
            override fun stepFinished(stage: Stage, step: Step<*>, duration: Duration) {
                run["${stage.name}\t${step.name}"] = duration
            }
        }
        val result = PackageAnalyzer(listener = listener).analyze(jar)
        check(result is AnalysisResult.Success) { "Analysis of $jar failed: $result" }
    }

    println("stage\tstep\t" + (1..runs).joinToString("\t") { "run $it (ms)" })
    timings.first().keys.forEach { step ->
        println("$step\t" + timings.joinToString("\t") { it.getValue(step).inWholeMilliseconds.toString() })
    }
    println("total\t\t" + timings.joinToString("\t") { run -> run.values.sumOf { it.inWholeMilliseconds }.toString() })
}
