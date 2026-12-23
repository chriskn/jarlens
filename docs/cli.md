---
title: "CLI reference"
description: "All command line options of JarLens: input and output, report formats, exclusions, nested class merging, framework annotations and thresholds."
---

# CLI reference

```bash
java -jar jarlens-<version>.jar -i myapp.jar -o reports/
```

| Option | Meaning |
|---|---|
| `-i`, `--input` | JAR file to analyze |
| `-o`, `--output-dir` | directory for the reports (default: the current directory) |
| `-f`, `--format` | report formats, separated by commas: `csv`, `xlsx`, `json`, `html` (default `html`) |
| `--top` | entries in each top list of the summary, 1 to 100 (default 10) |
| `--merge-nested` | merge named nested classes into their parent, see [below](#merge-nested-classes) |
| `-ep`, `--exclude-package` | package prefix to exclude. Can be given several times |
| `-ec`, `--exclude-class` | class name pattern to exclude. Can be given several times |
| `--framework-annotations` | file with more framework annotations, see [below](#framework-annotations) |
| `--thresholds` | YAML file that overrides thresholds, see [Thresholds](thresholds.md) |
| `-v`, `--version` | show the version and exit |
| `-h`, `--help` | show the options and exit |

`csv`, `json` and `html` each write into a folder of that name inside the output directory (`reports/csv/`, `reports/json/`, `reports/html/`). `xlsx` writes `metrics.xlsx` straight into the output directory. The files each format writes are listed under [Reports](reports/index.md).

```bash
# Only the Excel workbook
java -jar jarlens-<version>.jar -i myapp.jar -o reports/ -f xlsx

# Everything, with longer top lists
java -jar jarlens-<version>.jar -i myapp.jar -o reports/ -f csv,xlsx,json,html --top 25
```

## Exclude code

```bash
# Exclude by package prefix
java -jar jarlens-<version>.jar \
  -i myapp.jar \
  --exclude-package com.generated \
  --exclude-package com.sun.proxy \
  --exclude-package org.springframework \
  -o reports/

# Exclude by class pattern (supports * wildcard)
java -jar jarlens-<version>.jar \
  -i myapp.jar \
  --exclude-class '*$Builder' \
  --exclude-class '*Test' \
  --exclude-class '*Mock*' \
  -o reports/

# Combine both
java -jar jarlens-<version>.jar \
  -i myapp.jar \
  --exclude-package com.generated \
  --exclude-class '*$*$*' \
  -o reports/
```

`--exclude-class` patterns support only `*` as a wildcard. Every other character (`.`, `$`, `[`, `?`, ...) matches literally. Exclusions are applied before `--merge-nested`, so a pattern such as `*$Builder` also works together with `--merge-nested`, and with `--merge-nested` the nested classes of an excluded class are excluded too. What an exclusion means for the analysis is described under [Scope](scope.md#excluded-code).

## Merge nested classes

```bash
java -jar jarlens-<version>.jar \
  -i myapp.jar \
  --merge-nested \
  -o reports/
```

This merges named nested classes — companion objects, data class helpers, sealed class variants — into their parent. Without this flag, each nested class appears as a separate row in the report.

A merged nested class takes its edges with it: dependencies, calls and foreign fields that point to `Owner$Part` point to `Owner`, from every class, also from classes that are not merged themselves.

Anonymous, lambda and local classes are always merged into their enclosing class, and Kotlin compiler artifacts (`$WhenMappings`, `$$serializer`, `$DefaultImpls`) are always filtered. See [How JarLens reads bytecode](scope.md#merged-and-filtered-classes).

For Kotlin code, without the flag companion objects and sealed class variants appear as separate classes (for example `MyClass$Companion` with its own Ca and Ce), which can distort coupling figures.

## Framework annotations

The `Framework Instantiated` column marks classes that a framework creates (see [Framework Instantiated](bytecode.md#framework-instantiated)). The bundled list covers Spring, Jakarta and javax (inject, CDI, EJB, JAX-RS, servlets, JPA), Guice, Jackson, Avro, kotlinx.serialization, the AWS DynamoDB mapper and Micronaut. Add your own annotations with a file in the same format:

```bash
java -jar jarlens-<version>.jar -i myapp.jar --framework-annotations my-annotations.txt -o reports/
```

```text
# <level> <prefix of the annotation's internal name>; "#" starts a comment
class com/acme/wiring/Wired
method com/acme/events/OnEvent
field com/acme/config/Setting
bean com/acme/wiring/Produces
```

`class`, `method` and `field` say where the annotation must be. `bean` marks factory-method annotations (like `@Bean`) whose return type the framework creates. The lines are added to the bundled list. A line with an unknown level is an error naming the file and line.
