# JarLens

JarLens is a static analyzer for compiled Java and Kotlin code. It reads the bytecode of a JAR and reports coupling, cycles, complexity and cohesion of its packages, classes and methods.

!!! warning
    JarLens is 100 % LLM generated and was only reviewed and tested from a product owner perspective. There is no guarantee of any kind.

| Section | Content |
|---|---|
| [Getting started](getting-started.md) | requirements, build and a first run |
| [Scope](scope.md) | which classes count and what surrounding code means |
| [CLI reference](cli.md) | options, exclusions, nested classes, framework annotations |
| [Reports](reports/index.md) | the files of each format and their columns |
| [Thresholds](thresholds.md) | the limits behind colors, violations and scores |
| [Metrics](metrics/index.md) | what each number means |
| [How bytecode is read](bytecode.md) | classification of classes, methods and dependencies |
| [Sources](sources.md) | the literature behind the metrics |
| [Architecture](architecture/index.md) | pipeline, model and package layers |
| [Development](development/contributing.md) | contributing, build and test, quality gates |
| [Changelog](changelog.md) | the changes of each release |

JarLens is released under the MIT License.
