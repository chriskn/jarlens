package com.github.chriskn.jarlens.tools

/**
 * Every Java fixture package under `src/test/java/fixtures`, plus the external annotation stub packages
 * the fixtures reference (`import ...`), so `FrameworkResolver` and the Kotlin/Java fixtures resolve as
 * they do in the individual regression tests. Packages are shared between Java and Kotlin sources where
 * both exist (e.g. `fixtures/atfd` has `Account.java` and `KAccount.kt`); `FixtureJar.build` merges both
 * compiler outputs for the same package path, as every existing regression test already relies on.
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
    "fixtures/mergenested/inherited",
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

/** Service file of the framework fixture, identical to `regression/FrameworkRegressionTest.kt`. */
private const val FRAMEWORK_PACKAGE = "fixtures.framework"
internal val FRAMEWORK_SERVICES = mapOf(
    "META-INF/services/$FRAMEWORK_PACKAGE.Plugin" to
        "# Plugins of the fixture\n$FRAMEWORK_PACKAGE.JsonPlugin\n" +
        "$FRAMEWORK_PACKAGE.Outer\$Registered   # nested\n\n$FRAMEWORK_PACKAGE.Missing\n"
)
