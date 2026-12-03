package com.github.chriskn.jarlens.model.metrics

import com.github.chriskn.jarlens.testdata.metricsOfLevel
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class MetricValuesTest : FunSpec({

    fun methodValues(): MetricValues {
        val builder = MetricValues.Builder(MetricLevel.METHOD)
        metricsOfLevel(MetricLevel.METHOD).forEach { builder[it] = 1 }
        return builder
            .also { it[MetricMetadata.COUPLING_FACTOR] = Double.NaN }
            .also { it[MetricMetadata.INSTRUCTION_COUNT] = 42 }
            .build()
    }

    test("a value is read back by its metric") {
        val values = methodValues()

        values[MetricMetadata.INSTRUCTION_COUNT] shouldBe 42.0
        values.int(MetricMetadata.INSTRUCTION_COUNT) shouldBe 42
        values[MetricMetadata.COUPLING_FACTOR].isNaN() shouldBe true
        values.level shouldBe MetricLevel.METHOD
    }

    test("NaN is no count") {
        shouldThrow<IllegalStateException> { methodValues().int(MetricMetadata.COUPLING_FACTOR) }
            .message shouldContain "couplingFactor"
    }

    test("a builder without a value for every metric of its level does not build") {
        val builder = MetricValues.Builder(MetricLevel.METHOD)
        builder[MetricMetadata.INSTRUCTION_COUNT] = 1

        shouldThrow<IllegalStateException> { builder.build() }.message shouldContain "No value for"
    }

    test("a metric of another level is refused, when set and when read") {
        shouldThrow<IllegalArgumentException> {
            MetricValues.Builder(MetricLevel.METHOD)[MetricMetadata.LCOM4] = 1
        }
        shouldThrow<IllegalArgumentException> { methodValues()[MetricMetadata.LCOM4] }
    }
})
