# 🔍 Jarlens

**JAR Lens** - A powerful static analysis tool for Java/Kotlin bytecode that reveals architectural insights, coupling metrics, and circular dependencies in your compiled JARs.

[![Java 21+](https://img.shields.io/badge/Java-21%2B-orange.svg)](https://www.oracle.com/java/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.0-purple.svg)](https://kotlinlang.org/)

> **Warning**
> Jarlens is 100% LLM generated and only reviewed and tested from a Product Owner perspective. 
No guarantees for anything.

## What does it?

Jarlens analyzes compiled Java/Kotlin bytecode to provide deep insights into your codebase architecture:

- **Package & Class Metrics** - Coupling (Ca/Ce), Instability, Distance from Main Sequence, Abstractness
- **Cycle Detection** - Find circular dependencies at package and class level
- **Interactive Visualizations** - DSM (Dependency Structure Matrix), graph views, treemaps, scatter plots
- **Cycle components** - the tangles behind the cycle paths: one row per strongly connected component of packages or classes, with the hubs and the dependencies to cut first (keycloak-services: 496 package cycles are two tangles)
- **Judgement by kind** - a violation that is expected for a data class, an entity, a leaf package or a generated method stays in the report with a reason and is counted raw and after the filter, so a God class count is not inflated by DTOs
- **Review candidates** - classes that deserve a human look (a dominant method, a broad class, or both), a pre-selection and never a verdict
- **Distributions** - the shape of the class and method metrics of one JAR in a few comparable numbers: p50, p75, p90 and max of WMC, CBO and Ce over the logic classes and of the cyclomatic complexity over their methods, each percentile with a distribution-free 95 % interval, and the share of classes and of instructions above the limit. No ranking, no score
- **Health scores** - coupling, complexity, cohesion and design from thresholds you can change (LCOM4 cohesion, complexity metrics, inheritance depth DIT/NOC, the share of classes and packages in tangles)
- **Three report formats** - CSV, Excel and JSON, with the same reports in each; HTML (interactive) as an extra

## Quick Start

### Prerequisites

- Java 21 or higher
- A compiled JAR file to analyze

### Installation

```bash
git clone https://github.com/chriskn/jarlens.git
cd jarlens
./gradlew shadowJar
```

### Basic Usage

```bash
# Analyze a JAR: CSV files and the interactive HTML report in output/
java -jar jarlens.jar -i myapp.jar -o output/

# Also the Excel workbook and the JSON files
java -jar jarlens.jar -i myapp.jar -o output/ --format csv,excel,json,html

# Open output/report.html in your browser to explore the interactive report
```

## Usage

The options are described in the [CLI reference](docs/cli.md), the judgment limits in [Thresholds](docs/thresholds.md).

## Output format details

The formats, the summary, the graph and cycle files and the violations are described in the [reports documentation](docs/reports/index.md).

## 📐 Metrics Reference

The package, class and method metrics, the health score, cycles, undefined values and the design decisions behind them are described in the [metrics documentation](docs/metrics/index.md). The rules by which bytecode is read are in [How JarLens reads bytecode](docs/bytecode.md).

## 🆕 Changes in 0.14.0

`classes.csv` (and the Classes sheet, `classes.json` as `sourceFile`, and the class table of the HTML report) gets the column `Source File`: the file the class was compiled from, read from the SourceFile attribute (for example `Foo.kt`, empty if the compiler left it out). `Package` and `Source File` name the source file, so a class joins with a source tree (for example the class table of gitlens) even where `Class` does not match: Kotlin `FooKt` facades and several classes per file. Nothing else changes.

## Changes in 0.13.0

0.13.0 makes `html` a value of `--format` and removes the option `--html`. The default is `csv,html` (was `csv,json`); `json` and `excel` are written only when asked for, for example `--format csv,json,html`. Nothing else changes.

## Changes in 0.12.0

0.12.0 changes the default limits to the evidence of 232 judged classes of 17 projects: a God class is WMC above 100 (was 50), a complex method CC above 15 (was 10), CBO and LCOM4 findings are informational (severity LOW), and the suppression rule `wmc-cbo` is off. **No metric value and no health score changes; the violations do** (fewer visible God classes and complex methods, far fewer HIGH ones). A thresholds file can restore every old value. See the CHANGELOG.

## Changes in 0.11.1

0.11.1 writes numbers and undefined values the same way in every format. **No metric, violation or score changes.** Excel holds real numbers (whole numbers with the format `0`, ratios with `0.000`), so every column sorts by its values. CSV, Excel, HTML and JSON round a ratio to three decimals. An undefined value is an empty field in CSV and Excel (before: `N/A`), `null` in JSON and a dash (–) in HTML. See [Undefined Values](docs/metrics/undefined-values.md) and the CHANGELOG.

## Changes in 0.11.0

0.11.0 adds the section `distributions` to the summary. **Nothing else changes:** every other file is byte-identical to 0.10.1 (checked on 9 JARs, among them the 8 of Iteration 16 and JarLens itself); `summary.json`, `summary.csv`, the sheet `Overview` and the legend gain rows, and `summary.thresholds` echoes the four `distributions.*` settings. `schemaVersion` of `summary.json` stays 2 (a key was added).

- **Distributions:** p50, p75, p90 and max of WMC, CBO and Ce over the logic classes and of the cyclomatic complexity over their methods, each percentile with a 95 % order-statistic interval, `lowN`, and the share of entities and of instructions above the limit. See [Distributions](docs/reports/summary.md#distributions).
- **New thresholds section `distributions:`** (`logicKinds`, `methodExclude`, `minN`, `confidence`); all values are in-sample.

Details are in the CHANGELOG.

---

## 🆕 Changes in 0.10.0

0.10.0 judges by tangles instead of paths and by kind instead of by count. **Existing metric values, the cycle files and `methods.*` do not change; appended columns and new files do, and so do scores, violations and the summary** (breaking: `summary.json` and `violations.json` have `schemaVersion` 2, and scoring that reads the health scores needs a re-baseline).

- **Cycle components:** `cycle-components.csv/.json` (and a sheet) with one row per tangle of packages or classes, with hubs and the dependencies to cut first; `Component` in `packages` and `classes`, `Component` and `Cyclic` in the dependency reports. keycloak-services: 496 package cycles are two tangles.
- **One cycle violation per tangle, not per path:** keycloak-services has 2 package violations instead of 496. Package tangles are CRITICAL from 3 packages, class tangles are never CRITICAL, a package with its direct sub-packages and an outer class with its nested classes are the cheap kinds.
- **Suppressed violations:** a violation that is expected for the kind of class (a data class, a flat entity, a leaf package, a generated method) stays in `violations.*` with a reason in `Suppressed`; the summary counts `raw` and `afterFilter`. The rules are the `suppression:` section of the thresholds.
- **Scores:** the coupling score follows the share of classes in class tangles and the design score the share of packages in package components, instead of the number of cycle paths (0 points for almost every JAR); coupling changes by -5 to +15, design by 0 to +20, overall by -2 to +8 points on the check JARs. The health violation counts are after the filter.
- **Top methods are objects, and review candidates:** classes that deserve a human look (a dominant method, a broad class, or both), ranked by type, with the count of classes the hotspot filter dropped; every top list states its order and filter. `summary.json` stays under 50 KB.
- **New thresholds:** `suppression:`, `reviewCandidates:`, the component severities, `jarClassTanglePercent` and `jarPackageComponentPercent`; removed: `packageCycleLength`, `classCycleLength`, and the points of `jarCycles` and `jarPackageTanglePercent`. All limits are in-sample.

Details are in the CHANGELOG.
## 🆕 Changes in 0.9.1

0.9.1 fixes three gaps of 0.9.0. **Metric values do not change.**

- **Dependency reports:** `package-dependencies` (From, To, Classes) and `class-dependencies` (From, To, Type) in CSV, JSON and Excel. 0.9.0 had dropped the edge lists, so hubs and back edges could not be computed.
- **Cycle violations carry their path:** a `Cycle` column in `violations.*`.
- **Package lists in the summary:** `Worst Packages` (ranked by Ca + Ce, which put heavily used foundation packages first) is replaced by `Cycle Hubs`, `Zone of Pain` and `Most Dependent`. The limits of the lists are in-sample.

## 🆕 Changes in 0.9.0

0.9.0 changes the reports and the command line. **Metric values do not change**; `packages.csv`, `classes.csv` and `methods.csv` keep their columns and values.

- **`--format csv,excel,json,html`** replaces `--for`, `-f human|app|llm`, `--for-all` and `--server`. Default: CSV and HTML (JSON and Excel on request; `--html` was an option until 0.12.0). `--top <1-100>` sets the length of the top lists of the summary.
- **JSON is split** into `packages.json`, `classes.json`, `methods.json`, `violations.json` and `summary.json`, each with a `schemaVersion`. `app-data.json`, `analysis.json` and the `--server` report are gone.
- **New: summary and violations** in CSV, Excel and JSON (see above). The summary holds the judgment that was only in the LLM report, with the counts as numbers.
- **Excel** has two more sheets, `Violations` and `Overview`.
- `metrics-legend.csv` describes the columns of `violations.csv` and `summary.csv` too.

## 🆕 Changes in 0.8.1

0.8.1 reorganizes the report writers internally. No output changes (checked byte by byte against 0.8.0). See the [CHANGELOG](CHANGELOG.md).

## 🆕 Changes in 0.8.0

0.8.0 adds `--thresholds` and rebuilds the analysis internally. Apart from the aligned colors below, every output is the same as in 0.7.1 (checked on all outputs of 44 runs).

- **`--thresholds <file>`:** your own limits for colors, violations, severities, health points and grades; see [Thresholds](#thresholds). The defaults are in `default-thresholds.yaml`.
- **Aligned colors:** the default colors now match the violation limits: LCOM4 red above 2 (was 3), CBO red above 10 (was 9), instability red above 0.8 (was 0.7). Only color classes and the JavaScript limits of `report.html` and the server report change; no value changes.
- **Internal:** an analysis pipeline, one metric registry with values calculated once, a code graph. See the [CHANGELOG](CHANGELOG.md).

## 🆕 Changes in 0.7.1

0.7.1 fixes four output errors. **No metric value changes.** Apart from the fixes below, every output is byte-identical to 0.7.0, checked on all outputs of 44 runs (fixture JARs with every option, the six Iteration 11 JARs, ckjm_ext, jarlens itself and hibernate-core). See the [CHANGELOG](CHANGELOG.md) for details.

- **HTML class Cycles column and server report:** they show the class cycles of the analysis, the same as `classes.csv` and `class-cycles.txt`. Before, they used their own search, which missed cycles.
- **TCC color:** TCC from 0.2 to below 0.5 is orange (medium) in `report.html`; it was green.
- **Methods of merged classes:** every method output names the class the method was compiled into: a new `Declaring Class` column in `methods.csv` and the Methods sheet; `declaringClass` in `app-data.json`, the server report and `analysis.json`.
- **`analysis.json`:** a method report lists only its own violations, also for overloads and for methods of merged anonymous or nested classes with the same signature; violations gain `location.descriptor` and `location.declaringClass`.
- **Excel Health sheet:** the header comments name what each score and violation count adds.

## 🆕 Changes in 0.7.0

0.7.0 adds class facts and new method columns. **All 0.6 values are unchanged** except the Accessor Ratio and Delegation Ratio of data classes, records and enums, and the `--merge-nested` fix below. New columns are appended at the end of every CSV file and sheet. See the [CHANGELOG](CHANGELOG.md) for details.

- **[Framework Instantiated](docs/bytecode.md#framework-instantiated):** how a framework creates a class (`services`, `spi-factory`, `bean`, `annotation:<Name>`), with a bundled annotation list and `--framework-annotations` for your own.
- **[Kind](docs/bytecode.md#class-kinds):** Annotation, Interface, Enum, Record, FileFacade, Synthetic, Companion, Object, DataClass, Abstract or Class, from `kotlin.Metadata` and the bytecode.
- **[Generated Methods](docs/bytecode.md#generated-methods):** counted per class and flagged per method, and no longer behavioural, so data classes and records reach Accessor Ratio 1.0.
- **Method columns:** Is Static, Has Body, Is Generated, Enclosing Method (links a lambda to its method) and First Line.
- **[ATFD Resolved](docs/metrics/methods.md#atfd-resolved):** ATFD through interface and abstract accessors with plain implementations.
- **Data Class Share** per package, to tell data packages in the Zone of Pain apart.
- **Fix:** with `--merge-nested`, edges from classes without nested classes to merged nested classes were lost.

## 🆕 Changes in 0.6.1

`packages.csv` and the Packages sheet now include `Abstractness`, `Distance` and `Cycles`, and `classes.csv` and the Classes sheet include `Cycles`, as in the HTML report. `app-data.json` packages gain `abstractness` and `distance`. The new columns are appended at the end; all other columns and values are unchanged.

## 🆕 Changes in 0.6.0

0.6.0 adds new metrics and outputs. **All 0.5.0 metrics and their values are unchanged**, so 0.5.0 and 0.6.0 numbers are comparable. New columns are appended at the end of `classes.csv` and the Classes sheet. See the [CHANGELOG](CHANGELOG.md) for details.

- **Per-method export:** `methods.csv` and a "Methods" sheet in `metrics.xlsx`, one row per method, with switch cases, distinct called classes and a lambda flag as new method metrics.
- **[Method kinds](docs/bytecode.md#method-kinds):** every method is a `CONSTRUCTOR`, `GETTER`, `SETTER`, `FACTORY`, `DELEGATE` or `OTHER`, from its bytecode shape, for Java and Kotlin. Per class: the count of each kind, plus the Accessor Ratio and Delegation Ratio.
- **[ATFD](docs/metrics/methods.md#atfd):** Access To Foreign Data per method and per class, plus ATFD Classes, the third metric of the Lanza & Marinescu God Class rule (with WMC and TCC). The God Class violation itself is unchanged (`WMC > 50`).
- The HTML reports are unchanged.

## 🆕 Changes in 0.5.0

0.5.0 fixes 22 bugs found in a review of 0.4.1 ([details](JARLENS_ANALYSIS.md)). **Numbers from 0.4.x are not comparable with 0.5.0.** The most visible changes:

- More dependencies: method signatures, `throws`, generics, method references, annotations and class literals now create edges, so Ca/Ce/CBO/I and cycles change for most classes.
- Cycles are complete and deterministic (see [Cycles](docs/metrics/cycles.md)); 0.4.x listed an order-dependent subset with malformed paths.
- Package Ca/Ce/I are identical in every output format.
- Instruction count includes calls, field access and object creation; cyclomatic complexity no longer counts `finally`/`synchronized` handlers or switch gaps.
- Bridge, accessor and other compiler-generated methods are no longer counted in method counts, WMC and RFC; calls to inherited methods are kept.
- LCOM4 links methods that call each other; TCC is undefined without instance fields; static fields don't count for cohesion.
- `maxNestingDepth` is replaced by `loopCount` and `maxLoopNestingDepth`.
- CSV descriptions moved to `metrics-legend.csv`; the health score has no placeholder points.

## ⚙️ Metric Design Decisions

See [Design decisions](docs/metrics/design-decisions.md).
