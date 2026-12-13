---
title: "Getting started: analyze a JAR"
description: "Install JarLens, run it on a compiled Java or Kotlin JAR and open the HTML, CSV, Excel or JSON reports it writes."
---

# Getting started

## Requirements

- Java 21 or newer to run JarLens.
- A compiled JAR to analyze. Java and Kotlin bytecode are supported.
- JDK 21 to build JarLens from source. Gradle downloads a matching JDK if none is installed.

## Get the JAR

Download `jarlens-<version>.jar` from the [releases](https://github.com/chriskn/jarlens/releases), or build it:

```bash
git clone https://github.com/chriskn/jarlens.git
cd jarlens
./gradlew shadowJar
```

The runnable JAR is `build/libs/jarlens-<version>.jar`.

## First run

```bash
java -jar jarlens-<version>.jar -i myapp.jar -o reports/
```

JarLens prints the number of packages, classes and cycles and the files it wrote. The default format is `html`: the directory `reports/` contains the folder `html/`, the interactive report, a folder of pages and data. Open `html/index.html` in a browser. It needs no network, see [Formats](reports/formats.md#html).

With `-f csv` (or `-f csv,html`) the folder `csv/` holds:

| Files | Content |
|---|---|
| `packages.csv`, `classes.csv`, `methods.csv` | the metrics per package, class and method |
| `violations.csv` | findings against the [thresholds](thresholds.md) |
| `summary.csv` | judgment, health scores and top lists |
| `package-cycles.txt`, `class-cycles.txt` | the cycle paths |
| `tangles.csv` and the graph files | tangles and the dependency graph as tables |
| `metrics-legend.csv` | the description of every column |

## Where to go next

- [CLI reference](cli.md): formats, exclusions, merging nested classes, custom thresholds.
- [Reports](reports/index.md): every file and its columns.
- [Metrics](metrics/index.md): what the numbers mean.
