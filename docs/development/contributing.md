---
title: "Contributing"
description: "How to contribute to JarLens: where to add a metric, a judgment or a report, and the checks to run before a commit."
---

# Contributing

Read [Architecture](../architecture/index.md) and [Quality gates](quality-gates.md) first. Run `./gradlew check` before every commit.

## Where to put things

- **A metric:** an entry in `MetricMetadata` (one level, one category), a calculator in `analysis/metrics`, a column in the writers and a test in the calculator tests.
- **A judgment** (a color, a violation severity, health points, a suppression rule): an entry in `default-thresholds.yaml`, read through `ThresholdConfig`. An id that is not a registry metric goes into `ThresholdConfig.EXTRA_IDS`.
- **A step:** in `reader`, `parser` or the package of its stage in `analysis`. It names its inputs and its result and uses no other step class. A stage that needs metric values runs after Metrics.
- **An output column:** once in the rows object of the report in `export/table`. CSV, Excel, JSON and the legend follow. Append new columns, never insert them.
- **A number that decides a list length or a limit:** the thresholds file, never a constant in a calculator.
- **A class of the code** (a kind, a member, a dependency type): `model/code`. A result the writers read is a field of `AnalysisResult` with its type in the `model` package of its concept. A rule class goes in `model/thresholds`.
- **Anything the YAML library touches:** only `ThresholdLoader`.

## Naming

- Files are PascalCase `.kt` and named after their main class.
- Functions and variables are camelCase, functions start with a verb, collections are plural.
- A class that implements `Step` ends in `Step`. An object that builds stages ends in `Stage` or `Stages`.
- A package has about 12 files at most; more means a subpackage per concept. A class that every child of a package uses is in the root of that package, and the root uses no child.
- Tests are Kotest `FunSpec`, named after what they prove. `XTest` tests the class `X` on hand-built data, `XIntegrationTest` runs it through several stages on JARs, `*RegressionTest` proves one behaviour of a fixture package. A spec lies in the package of its class.
- A call with more than three arguments, or with a literal as an argument, names its arguments.

## Errors

- A step reports a failure with `StepFailure`. The runner turns it into `PipelineRun.Failed`.
- `ThresholdConfigException` (naming the file, the metric or section and the part) and invalid options (`CliktError`) stop the run before any report is written.
- A class that cannot be read is skipped with a warning in the result, not an exception.
- A broad `Exception` is caught only where ASM parsing needs it, with `@Suppress("TooGenericExceptionCaught")`.

## Pull requests

`main` is protected: every change comes in through a pull request that passes the `ci` check, and is squash-merged.

- Branch from `main`. One concern per pull request.
- The title is a conventional commit (`fix: ...`, `feat: ...`, `docs: ...`, types `feat`, `fix`, `refactor`, `perf`, `test`, `docs`, `build`, `ci`, `chore`, `revert`). It becomes the commit message, so it is checked.
- Fill in the template. A user-visible change adds a line to `## Unreleased` in `CHANGELOG.md`.
- Dependency updates arrive as Renovate pull requests and need the same checks.

## Documentation

The documentation is part of the code. A change that alters behavior, output or a rule updates the pages that describe it in the same commit. A change without its documentation is not finished.

| A change to | Updates |
|---|---|
| an option of the command line | [CLI reference](../cli.md) |
| a column, file or format | the pages under [Reports](../reports/index.md). `metrics-legend.csv` follows from the rows object |
| a metric, its definition or its scope | the pages under [Metrics](../metrics/index.md) and [Scope](../scope.md) |
| how classes, methods or dependencies are classified | [How JarLens reads bytecode](../bytecode.md) |
| a default limit or a thresholds section | [Thresholds](../thresholds.md) and `default-thresholds.yaml` |
| the pipeline, the model or a package rule | the pages under [Architecture](../architecture/index.md) and [Quality gates](quality-gates.md) |
| anything a user can notice | `CHANGELOG.md`, in the section of the release |

State a fact in one place and link to it from the others. Version history belongs in the changelog and not on the pages.

Build the site before you commit a documentation change:

```bash
pip install -r requirements-docs.txt
cp CHANGELOG.md docs/changelog.md
mkdocs build --strict
```

The strict build fails on a broken link or a missing page. The same build runs for every pull request.

## Comments

KDoc on public classes and on functions whose behavior is not obvious from the name. A comment says why, not what.

## Commits

Commit types are `feat`, `fix`, `test`, `refactor`, `perf`, `chore` and `docs`, with messages in English. One task per commit. A change that must not alter the output is verified as described under [Build and test](build-and-test.md#changes-that-must-not-alter-the-output). A release updates `CHANGELOG.md` and the version in `build.gradle.kts`. A refactoring-only release raises the patch number. Pushing the tag `v<version>` runs the release workflow, which builds the JAR and publishes it with the changelog entry as release notes. The tag must match the version in `build.gradle.kts`.
