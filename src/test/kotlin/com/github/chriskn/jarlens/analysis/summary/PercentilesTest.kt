package com.github.chriskn.jarlens.analysis.summary

import com.github.chriskn.jarlens.model.summary.PercentileInterval
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe

/**
 * The percentile (type 7, linear interpolation) and its distribution-free interval from order statistics. The ranks
 * of the intervals were computed independently with exact rational arithmetic (the binomial distribution of the
 * number of observations below the percentile), not with the code under test.
 */
class PercentilesTest : FunSpec({

    /** The sample 1.0, 2.0, ... n, so that the order statistic x(i) is i. */
    fun ranked(n: Int): List<Double> = (1..n).map { it.toDouble() }

    context("type 7 percentile") {
        test("interpolates between the closest ranks") {
            val sample = listOf(1.0, 2.0, 3.0, 4.0)

            Percentiles.value(sample, 0.5) shouldBe (2.5 plusOrMinus 1e-12)
            Percentiles.value(sample, 0.75) shouldBe (3.25 plusOrMinus 1e-12)
            Percentiles.value(sample, 0.9) shouldBe (3.7 plusOrMinus 1e-12)
        }

        test("is an observation when the position is whole") {
            Percentiles.value(listOf(1.0, 2.0, 3.0, 4.0, 5.0), 0.5) shouldBe 3.0
            Percentiles.value(listOf(1.0, 2.0, 3.0, 4.0, 5.0), 0.75) shouldBe 4.0
        }

        test("0 is the minimum and 1 is the maximum") {
            Percentiles.value(listOf(2.0, 7.0, 9.0), 0.0) shouldBe 2.0
            Percentiles.value(listOf(2.0, 7.0, 9.0), 1.0) shouldBe 9.0
        }

        test("a single observation and equal observations give that value") {
            Percentiles.value(listOf(6.0), 0.9) shouldBe 6.0
            Percentiles.value(listOf(5.0, 5.0, 5.0), 0.9) shouldBe 5.0
        }

        test("an empty sample has no percentile") {
            Percentiles.value(emptyList(), 0.5) shouldBe null
        }

        test("a percentile outside 0 to 1 is refused") {
            shouldThrow<IllegalArgumentException> { Percentiles.value(listOf(1.0), 1.1) }
            shouldThrow<IllegalArgumentException> { Percentiles.value(listOf(1.0), -0.1) }
        }
    }

    context("interval of the median at 95 percent") {
        test("n = 30 takes the 10th and the 21st observation") {
            Percentiles.interval(ranked(30), 0.5, 0.95) shouldBe PercentileInterval(10.0, 21.0, false, false)
        }

        test("gives the ends and the open flags as fields") {
            val interval = checkNotNull(Percentiles.interval(ranked(10), 0.9, 0.95))

            interval.lo shouldBe 7.0
            interval.hi shouldBe 10.0
            interval.loOpen shouldBe false
            interval.hiOpen shouldBe true
        }

        test("n = 100 takes the 40th and the 61st observation") {
            Percentiles.interval(ranked(100), 0.5, 0.95) shouldBe PercentileInterval(40.0, 61.0, false, false)
        }

        test("n = 10 takes the 2nd and the 9th observation") {
            Percentiles.interval(ranked(10), 0.5, 0.95) shouldBe PercentileInterval(2.0, 9.0, false, false)
        }

        test("up to n = 5 both ends are open: the sample cannot tell") {
            Percentiles.interval(ranked(5), 0.5, 0.95) shouldBe PercentileInterval(1.0, 5.0, true, true)
            Percentiles.interval(ranked(2), 0.5, 0.95) shouldBe PercentileInterval(1.0, 2.0, true, true)
            Percentiles.interval(ranked(1), 0.5, 0.95) shouldBe PercentileInterval(1.0, 1.0, true, true)
        }
    }

    context("interval of the upper percentiles at 95 percent") {
        test("the 90th percentile of 10 observations reaches the maximum, its low end is the 7th") {
            Percentiles.interval(ranked(10), 0.9, 0.95) shouldBe PercentileInterval(7.0, 10.0, false, true)
        }

        test("the 90th percentile of 30 observations reaches the maximum, its low end is the 23rd") {
            Percentiles.interval(ranked(30), 0.9, 0.95) shouldBe PercentileInterval(23.0, 30.0, false, true)
        }

        test("the 90th percentile of 100 observations is closed: the 84th to the 96th") {
            Percentiles.interval(ranked(100), 0.9, 0.95) shouldBe PercentileInterval(84.0, 96.0, false, false)
        }

        test("the 75th percentile of 30 observations is the 18th to the 28th") {
            Percentiles.interval(ranked(30), 0.75, 0.95) shouldBe PercentileInterval(18.0, 28.0, false, false)
        }

        test("a large sample: n = 1000, the 90th percentile is the 881st to the 919th") {
            Percentiles.interval(ranked(1000), 0.9, 0.95) shouldBe PercentileInterval(881.0, 919.0, false, false)
        }
    }

    context("other confidence levels") {
        test("90 percent is narrower: the 11th to the 20th of 30 for the median") {
            Percentiles.interval(ranked(30), 0.5, 0.9) shouldBe PercentileInterval(11.0, 20.0, false, false)
        }

        test("90 percent of 10 observations gives the same ranks as 95 percent") {
            Percentiles.interval(ranked(10), 0.5, 0.9) shouldBe PercentileInterval(2.0, 9.0, false, false)
        }
    }

    context("the values come from the sample, not from the ranks") {
        test("a sample with gaps gives its own order statistics") {
            val sample = (1..30).map { it * it.toDouble() }

            Percentiles.interval(sample, 0.5, 0.95) shouldBe PercentileInterval(100.0, 441.0, false, false)
        }

        test("equal observations give a point interval with the open flags of their ranks") {
            Percentiles.interval(List(30) { 4.0 }, 0.9, 0.95) shouldBe PercentileInterval(4.0, 4.0, false, true)
        }
    }

    context("input") {
        test("an empty sample has no interval") {
            Percentiles.interval(emptyList(), 0.5, 0.95) shouldBe null
        }

        test("a percentile outside 0 to 1, or a confidence outside the open range 0 to 1, is refused") {
            shouldThrow<IllegalArgumentException> { Percentiles.interval(listOf(1.0), 1.5, 0.95) }
            shouldThrow<IllegalArgumentException> { Percentiles.interval(listOf(1.0), 0.0, 0.95) }
            shouldThrow<IllegalArgumentException> { Percentiles.interval(listOf(1.0), 0.5, 0.0) }
            shouldThrow<IllegalArgumentException> { Percentiles.interval(listOf(1.0), 0.5, 1.0) }
        }
    }
})
