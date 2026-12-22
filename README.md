
 # <img src="docs/assets/logo.svg" alt="" height="48" align="absmiddle"> JarLens

JarLens is a static analyzer for compiled Java and Kotlin code. It reads the bytecode of a JAR and reports coupling, dependency cycles, cyclomatic complexity and cohesion of its packages, classes and methods, as CSV, Excel, JSON and an interactive HTML report.

<p align="center">
  <img src="docs/assets/diagrams.jpg" alt="Dummy caption for the diagrams view"><br>
  <em>Visualize metrics using treemaps and scatter plots</em>
</p>

<p align="center">
  <img src="docs/assets/dependencies.jpg" alt="Dummy caption for the dependencies view"><br>
  <em>Explore and analyze the dependency structure using an interactive graph or a dependency structure matrix</em>
</p>

<p align="center">
  <img src="docs/assets/findigs.jpg" alt="Dummy caption for the findings view"><br>
  <em>Analyze cyclic dependencies, hotspots and violations using configurable thresholds</em>
</p>



The analysis runs as a pipeline. It reads the JAR, builds a model of the code and a dependency graph of its classes and packages, computes the metrics and judges them. The graph is the basis for coupling and dependency cycles: JarLens finds the cycles in it, groups them into tangles and shows which dependencies to cut first. Complexity and cohesion are measured on the classes and methods themselves. Every stage is configurable: thresholds, severities and exclusions (for example generated code) can be adapted to your project.

## What it does

- **Metrics** per package (Ca, Ce, instability, abstractness, distance from the main sequence), per class (WMC, CBO, LCOM4, TCC, DIT, NOC, RFC, ATFD) and per method (cyclomatic complexity, instructions, loops, fan-in and fan-out).
- **Cycles** between packages and classes, grouped into tangles with their hubs and the dependencies to cut first.
- **Violations** against configurable thresholds, with a reason when a finding is expected for a kind of class (a data class, a generated method).
- **Health scores** for coupling, complexity, cohesion and design.
- **Hotspots** (the places to read first, by level) and **distributions** of the class and method metrics in the summary.

## Requirements

- Java 21 or newer to run it.
- A compiled JAR to analyze.
- JDK 21 to build it from source.

## Usage

Download `jarlens-<version>.jar` from the [releases](https://github.com/chriskn/jarlens/releases) or build it with `./gradlew shadowJar` (the JAR is in `build/libs`). Then run:

```bash
java -jar jarlens-<version>.jar -i myapp.jar -o reports/
```

The default format is `html`. `csv`, `xlsx` and `json` are available with `-f csv,xlsx,json,html`. `csv`, `json` and `html` write into a folder of the same name, `xlsx` writes `metrics.xlsx` into the output directory. Exclusions, nested class merging, framework annotations and thresholds are options of the same command, see the [CLI reference](docs/cli.md).

## Reports

| Format | Files |
|---|---|
| CSV | `packages.csv`, `classes.csv`, `methods.csv`, `violations.csv`, `summary.csv`, dependency and tangle tables, `package-cycles.txt`, `class-cycles.txt`, `metrics-legend.csv` |
| XLSX | `metrics.xlsx` with one sheet per report |
| JSON | the same reports as CSV, one file each |
| HTML | the folder `html/`, an interactive report with a dependency graph, a dependency structure matrix, a treemap, a scatter plot, metric tables and violations |

## Documentation

The documentation is published at <https://chriskn.github.io/jarlens/> and lives in [`docs/`](docs/index.md):

- [Getting started](docs/getting-started.md) and the [CLI reference](docs/cli.md)
- [Reports](docs/reports/index.md): every file and its columns
- [Metrics](docs/metrics/index.md), [thresholds](docs/thresholds.md) and [how bytecode is read](docs/bytecode.md)
- [Architecture](docs/architecture/index.md) and [contributing](docs/development/contributing.md)

The changes of each release are in the [CHANGELOG](CHANGELOG.md).

## Related work

The metrics follow Chidamber and Kemerer (WMC, CBO, DIT, NOC, RFC), McCabe (cyclomatic complexity), Martin (Ca, Ce, instability, abstractness), Hitz and Montazeri (LCOM4), Bieman and Kang (TCC), Lanza and Marinescu (ATFD, God Class) and Tarjan (strongly connected components). The full references are on the [sources page](docs/sources.md), together with related tools such as [CK](https://github.com/mauricioaniche/ck), [Sonargraph](https://www.hello2morrow.com/products/sonargraph) and [Emerge](https://github.com/glato/emerge).

## Disclaimer

> JarLens is 100 % LLM generated and was reviewed and tested from a product owner perspective. It was checked for correctness and performance on more than 300 JARs. There is no guarantee of any kind.

## License

JarLens is released under the [MIT License](LICENSE). The libraries it bundles are listed in [NOTICE](NOTICE).
