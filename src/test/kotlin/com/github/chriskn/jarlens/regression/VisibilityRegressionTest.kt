package com.github.chriskn.jarlens.regression

import com.github.chriskn.jarlens.FixtureJar
import com.github.chriskn.jarlens.classNamed
import com.github.chriskn.jarlens.model.code.Visibility
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/** The visibility of a method is read from the access flags of the bytecode, through the whole pipeline. */
class VisibilityRegressionTest : FunSpec({

    val visibilities = FixtureJar.analyze("fixtures/visibility")
        .classNamed("fixtures.visibility.Visibilities")
        .methods.associate { it.name to it.visibility }

    test("a method has the visibility it is declared with") {
        visibilities shouldBe mapOf(
            "<init>" to Visibility.PUBLIC,
            "open" to Visibility.PUBLIC,
            "family" to Visibility.PROTECTED,
            "packageLocal" to Visibility.PACKAGE_PRIVATE,
            "hidden" to Visibility.PRIVATE
        )
    }
})
