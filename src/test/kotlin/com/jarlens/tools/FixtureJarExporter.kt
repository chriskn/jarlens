package com.jarlens.tools

import com.jarlens.FixtureJar
import java.io.File

/**
 * Every Java fixture package under `src/test/java/fixtures`, plus the external annotation stub packages
 * the fixtures reference (`import ...`), so `FrameworkResolver` and the Kotlin/Java fixtures resolve as
 * they do in the individual regression tests. Packages are shared between Java and Kotlin sources where
 * both exist (e.g. `fixtures/atfd` has `Account.java` and `KAccount.kt`); `FixtureJar.build` merges both
 * compiler outputs for the same package path, as every existing regression test already relies on.
 * `regression/GoldenOutputTest` builds its Java fixture JAR from the same list.
 */
internal val JAVA_FIXTURE_PACKAGES = listOf(
    "fixtures/anon",
    "fixtures/atfd",
    "fixtures/atfdresolved",
    "fixtures/classkinds",
    "fixtures/cohesion",
    "fixtures/coupling/pkga",
    "fixtures/coupling/pkgb",
    "fixtures/cycles/alpha",
    "fixtures/cycles/p1",
    "fixtures/cycles/p2",
    "fixtures/cycles/p3",
    "fixtures/cycles/zeta",
    "fixtures/datashare/model",
    "fixtures/datashare/service",
    "fixtures/deps",
    "fixtures/framework",
    "fixtures/inherit",
    "fixtures/kinds",
    "fixtures/mergenested/app",
    "fixtures/mergenested/model",
    "fixtures/mergenested/other",
    "fixtures/methodcols",
    "fixtures/metrics",
    "com/fasterxml/jackson/annotation",
    "jakarta/inject",
    "jakarta/ws/rs",
    "org/springframework/context/annotation",
    "org/springframework/stereotype"
)

/** The only fixture package with no Java counterpart (Kotlin default-argument constructors). */
internal val KOTLIN_ONLY_FIXTURE_PACKAGES = listOf("fixtures/kotlindefaults")

/** Service file of the framework fixture, identical to `regression/FrameworkRegressionTest.kt`. */
private const val FRAMEWORK_PACKAGE = "fixtures.framework"
internal val FRAMEWORK_SERVICES = mapOf(
    "META-INF/services/$FRAMEWORK_PACKAGE.Plugin" to
        "# Plugins of the fixture\n$FRAMEWORK_PACKAGE.JsonPlugin\n" +
        "$FRAMEWORK_PACKAGE.Outer\$Registered   # nested\n\n$FRAMEWORK_PACKAGE.Missing\n"
)

/**
 * Builds the two frozen fixture JARs of the phase 18 regression matrix (`18-REGRESSION.md` section 2):
 * `fixture-java.jar` (every Java fixture package, including the Kotlin classes sharing a package name)
 * and `fixture-kotlin.jar` (`fixtures/kotlindefaults`, the one Kotlin-only package).
 *
 * Run via the `fixtureJars` Gradle task; never invoked by a normal test run. The package list is the
 * frozen input set of the comparison matrix: adding a fixture package here changes what the matrix
 * exercises and must not be done casually (`18-REGRESSION.md`: "Frozen inputs").
 */
fun main(args: Array<String>) {
    val outputDir = File(args.getOrElse(0) { "build/fixtures" }).apply { mkdirs() }

    val javaJar = FixtureJar.build(JAVA_FIXTURE_PACKAGES, FRAMEWORK_SERVICES)
    val javaTarget = File(outputDir, "fixture-java.jar")
    javaJar.copyTo(javaTarget, overwrite = true)

    val kotlinJar = FixtureJar.build(KOTLIN_ONLY_FIXTURE_PACKAGES)
    val kotlinTarget = File(outputDir, "fixture-kotlin.jar")
    kotlinJar.copyTo(kotlinTarget, overwrite = true)

    println("Wrote $javaTarget")
    println("Wrote $kotlinTarget")
}
