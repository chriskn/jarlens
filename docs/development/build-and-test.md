---
title: "Build and test"
description: "Build JarLens from source with Gradle and run its tests, coverage gates and static analysis."
---

# Build and test

```bash
./gradlew shadowJar   # build/libs/jarlens-<version>.jar
./gradlew check       # all tests, the coverage gates, the smoke test of the fat JAR and detekt
./gradlew test        # the tests only, without the coverage gates
./gradlew detekt      # static analysis
./gradlew test --tests com.github.chriskn.jarlens.model.code.FieldTest   # one spec, by its fully qualified name
```

The tests use Kotest 6 (FunSpec) on JUnit 5, MockK where needed, Apache POI to read the Excel output and ArchUnit for the architecture. Dependency versions are variables at the top of `build.gradle.kts`. There is no version catalog.

Kotlin code that no test executes counts as uncovered. This includes a helper that returns `Nothing` at every call site and a `@Serializable` class that is never encoded.

## Test levels

| Level | What it proves | Where |
|---|---|---|
| Unit (`XTest`) | one class on hand-built data, exact values; the metric calculators on small packages, cycle components on small graphs, suppression rules | the package of the class, `analysis/metrics/` for the calculators |
| Stage | one stage or step on the input of a pipeline, and the stages in order | `analysis/`, `parser/`, `reader/`, `pipeline/` |
| Fixture regression (`*RegressionTest`) | one behaviour of a fixture package (Java and Kotlin) through the whole pipeline | `regression/`, fixtures in `src/test/kotlin/fixtures` and `src/test/java/fixtures` |
| Integration (`XIntegrationTest`) | a class through several stages on fixture JARs or the old JAR (`src/test/resources/jarlens.jar`), and the CLI in the test JVM | next to the class, `cli/` |
| Cross-format and table | every shared value is the same in CSV, Excel, JSON and the data scripts of the folder report; every column has a legend text and the same order in every format | `regression/CrossFormatConsistencyTest`, `export/`, `export/table/` |
| Thresholds | the defaults give the expected judgments over grids of values; the sections of a `--thresholds` file; `--thresholds` end to end | `analysis/thresholds/`, `cli/` |
| Architecture | layers, cycles, pure model, library boundaries, step discipline; the names and places of the specs | `architecture/` |
| Smoke | the built fat JAR as a process (`./gradlew smokeTest`, part of `check`) | `src/smokeTest/kotlin` |

A spec named `XTest` or `XIntegrationTest` after a class `X` lies in the package of `X`; `architecture/ArchStructureTest` checks it.

Tests build data through the builders in `testdata/TestData.kt` (`aClass`, `aPackage`, `anAnalysisResult`, `aCodeGraph`), not through the model constructors. A model change then touches that file and not every test.

## Before a commit

Run `./gradlew check` (the full suite, the coverage gates, the smoke test and detekt). Detekt corrects formatting on its first run, so run it twice and fix what remains.

## Changes that must not alter the output

For a refactoring, build the old and the new JAR (`./gradlew clean shadowJar`, an up-to-date task does not rebuild after `git stash`), run both on the same inputs with `csv,excel,json,html`, with and without `--merge-nested`, and compare every output file byte for byte (an `.xlsx` per XML part), the standard output and error, and the exit code. There must be no difference.
