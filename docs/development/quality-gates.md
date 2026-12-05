---
title: "Quality gates"
description: "The continuous integration jobs, coverage thresholds and architecture tests that every JarLens change must pass."
---

# Quality gates

## Continuous integration

`.github/workflows/ci.yml` runs `detekt` and `check` (without detekt) as separate jobs for every push to `main` and every pull request. The coverage and architecture gates below are part of `check`; so is the smoke test, which starts the built fat JAR as a process (`smokeTest`). The job summary shows the test counts and the coverage per package, and the HTML reports of the test run are attached to the run as an artifact (`build/reports/jacoco/test/html`, `build/reports/tests`).

## Coverage

`./gradlew check` fails when JaCoCo coverage drops below (`./gradlew test` alone does not check the gates):

| Scope | Instruction | Branch | Line |
|---|---|---|---|
| Whole project | 95.2 % | 86.8 % | 97.6 % |
| Every package except the root | 80 % | | |

The limits are only raised.

## Static analysis

`./gradlew detekt` runs with `maxIssues: 0` and the configuration in `config/detekt.yml`. It auto-corrects formatting. The limits are:

- line length 120, indentation 4
- cyclomatic complexity 15, nesting depth 4
- method 60 lines, class 600 lines, 11 functions per class or file (tests excluded)
- 6 parameters for a function, 7 for a constructor
- 2 returns and 2 throws per function, 4 terms in a condition

A `@Suppress` names the rule and gives a reason. Unused parameters are removed, not suppressed.

## Architecture rules

`architecture/ArchitectureTest` (ArchUnit) fails the build for any of these:

| Rule | Content |
|---|---|
| Layers | cli, export / analysis, parser / reader, filter, pipeline, model; a layer is used only from above. `export` may use the class `analysis.AnalysisResult` |
| No cycles | no cycle between the top-level packages; at any level a package cycle is only a parent with its direct children |
| Pure model | the model uses only itself, the JDK, Kotlin, JGraphT and annotations, and no kotlinx.serialization |
| Libraries | ASM only in `reader` and `parser`, JGraphT only in `model.graph` and `analysis`, kaml only in `ThresholdLoader`, POI only in `export.table.excel`, kotlinx.html only in `HtmlReportGenerator` |
| Thresholds | only model, analysis, export and cli use `model.thresholds` |
| Steps | steps live in `reader`, `parser` or `analysis` and use no other step |
| Export | `export` uses no JarLens package but the model and `analysis.AnalysisResult` |

## Design rules

These are held by review and by tests that catch a deviation, not by a rule that fails on its own:

- **Compute once.** A metric is an entry of `MetricMetadata` with one level and one category and is computed once in `analysis.metrics`. Every output reads the attached values. `MetricInventoryTest` checks that every column is a metric, a descriptor or a named identity, and `CrossFormatConsistencyTest` that the HTML tables show the registry values.
- **Writers only read.** No arithmetic, aggregation or judgment in `export`.
- **Judging happens in the judgment step.** Writers only map to colors and texts.
- **No rule value in the code.** A limit is in `default-thresholds.yaml`, including the lengths of the top lists (`summaryLists`).
- **Columns are defined once.** Column and description texts come from the registry or from the `COLUMNS` list of a rows object. New columns are appended, and a change of meaning raises the `schemaVersion` of that JSON file. `TableColumnsIntegrationTest` checks legend texts and column order.
- **The pipeline has typed results** that are not persisted. Steps name their inputs, and the runner checks the order.
