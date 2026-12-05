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

The tests use Kotest 6 (FunSpec) on JUnit 5, MockK where needed, Apache POI to read the Excel output and ArchUnit for the architecture. Dependency versions are variables at the top of `build.gradle.kts`; there is no version catalog.

Kotlin code that no test executes counts as uncovered. This includes a helper that returns `Nothing` at every call site and a `@Serializable` class that is never encoded.

## Test layers

| Layer | What it proves | Where |
|---|---|---|
| Step tests | each step on its own, and the stages in order | `analysis/`, `parser/`, `reader/`, `pipeline/` |
| Calculator tests | every metric value, checked by hand on small packages; cycle components, hubs and back edges on small graphs; suppression rules | `analysis/metrics/`, `analysis/components/`, `analysis/judgment/` |
| Health and violation tests | severities of the component violations and the inputs of the health scores | `analysis/judgment/` |
| Fixture regression tests | one behaviour per fixture class (Java and Kotlin) through the whole pipeline | `regression/`, fixtures in `src/test/kotlin/fixtures` and `src/test/java/fixtures` |
| Cross-format and export tests | every shared value is the same in CSV, Excel, JSON and HTML | `regression/CrossFormatConsistencyTest`, `export/` |
| Threshold tests | the defaults give the expected judgments over grids of values; the sections of a `--thresholds` file; `--thresholds` end to end | `analysis/thresholds/`, `cli/` |
| ArchUnit | layers, cycles, pure model, library boundaries, step discipline | `architecture/ArchitectureTest` |
| Table tests | every column has a legend text, and CSV, Excel and JSON carry the same columns in the same order | `export/table/` |

Tests build data through the builders in `testdata/TestData.kt` (`aClass`, `aPackage`, `anAnalysisResult`, `aCodeGraph`), not through the model constructors. A model change then touches that file and not every test.

## Before a commit

Run `./gradlew check` (the full suite, the coverage gates, the smoke test and detekt). Detekt corrects formatting on its first run, so run it twice and fix what remains.

## Changes that must not alter the output

For a refactoring, build the old and the new JAR (`./gradlew clean shadowJar`; an up-to-date task does not rebuild after `git stash`), run both on the same inputs with `csv,excel,json,html`, with and without `--merge-nested`, and compare every output file byte for byte (an `.xlsx` per XML part), the standard output and error, and the exit code. There must be no difference.
