---
title: "Static analysis of Java and Kotlin JARs"
description: "JarLens reads the bytecode of a JAR and reports coupling, dependency cycles, cyclomatic complexity and cohesion of its packages, classes and methods."
---

# JarLens

JarLens is a static analyzer for compiled Java and Kotlin code. It reads the bytecode of a JAR and reports coupling, dependency cycles, cyclomatic complexity and cohesion of its packages, classes and methods.

| Section | Content |
|---|---|
| [Getting started](getting-started.md) | requirements, build and a first run |
| [Scope](scope.md) | which classes count and what surrounding code means |
| [CLI reference](cli.md) | options, exclusions, nested classes, framework annotations |
| [Reports](reports/index.md) | the files of each format and their columns |
| [Thresholds](thresholds.md) | the limits behind colors, violations and scores |
| [Metrics](metrics/index.md) | what each number means |
| [How bytecode is read](bytecode.md) | classification of classes, methods and dependencies |
| [Sources and related work](sources.md) | the literature behind the metrics and related tools |
| [Architecture](architecture/index.md) | pipeline, model and package layers |
| [Development](development/contributing.md) | contributing, build and test, quality gates |
| [Changelog](changelog.md) | the changes of each release |

## Disclaimer

!!! warning
    JarLens is 100 % LLM generated and was reviewed and tested from a product owner perspective. It was checked for correctness and performance on more than 300 JARs. There is no guarantee of any kind.

JarLens is released under the MIT License.
