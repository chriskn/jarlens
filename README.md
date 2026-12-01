# 🔍 Jarlens

**JAR Lens** - A powerful static analysis tool for Java/Kotlin bytecode that reveals architectural insights, coupling metrics, and circular dependencies in your compiled JARs.

[![Java 21+](https://img.shields.io/badge/Java-21%2B-orange.svg)](https://www.oracle.com/java/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.0-purple.svg)](https://kotlinlang.org/)

> **Warning**
> Jarlens is 100% LLM generated and only reviewed and tested from a Product Owner perspective. 
No guarantees for anything.

## 🎯 What is Jarlens?

Jarlens analyzes compiled Java/Kotlin bytecode to provide deep insights into your codebase architecture:

- 📊 **Package & Class Metrics** - Coupling (Ca/Ce), Instability, Distance from Main Sequence, Abstractness
- 🔄 **Cycle Detection** - Find circular dependencies at package and class level
- 🗺️ **Interactive Visualizations** - DSM (Dependency Structure Matrix), graph views, treemaps, scatter plots
- 🧩 **Cycle components** - the tangles behind the cycle paths: one row per strongly connected component of packages or classes, with the hubs and the dependencies to cut first (keycloak-services: 496 package cycles are two tangles)
- ⚖️ **Judgement by kind** - a violation that is expected for a data class, an entity, a leaf package or a generated method stays in the report with a reason and is counted raw and after the filter, so a God class count is not inflated by DTOs
- 🔎 **Review candidates** - classes that deserve a human look (a dominant method, a broad class, or both), a pre-selection and never a verdict
- 📐 **Distributions** - the shape of the class and method metrics of one JAR in a few comparable numbers: p50, p75, p90 and max of WMC, CBO and Ce over the logic classes and of the cyclomatic complexity over their methods, each percentile with a distribution-free 95 % interval, and the share of classes and of instructions above the limit. No ranking, no score
- 📈 **Health scores** - coupling, complexity, cohesion and design from thresholds you can change (LCOM4 cohesion, complexity metrics, inheritance depth DIT/NOC, the share of classes and packages in tangles)
- 📤 **Three report formats** - CSV, Excel and JSON, with the same reports in each; HTML (interactive) as an extra

**Perfect for:**
- Architecture reviews and refactoring planning
- Identifying problematic coupling and circular dependencies
- Code quality gates in CI/CD pipelines
- Generating documentation for legacy codebases
- Feeding analysis data to LLMs for architectural insights

## 🚀 Quick Start

### Prerequisites

- Java 21 or higher
- A compiled JAR file to analyze

### Installation

```bash
git clone https://github.com/yourusername/jarlens.git
cd jarlens
./gradlew shadowJar
# JAR will be at: build/libs/jarlens-0.15.0-all.jar
```

### Basic Usage

```bash
# Analyze a JAR: CSV files and the interactive HTML report in output/
java -jar jarlens.jar -i myapp.jar -o output/

# Also the Excel workbook and the JSON files
java -jar jarlens.jar -i myapp.jar -o output/ --format csv,excel,json,html

# Open output/report.html in your browser to explore the interactive report
```

## 📖 Usage Examples

### Choose the Reports

```bash
# CSV and the HTML report (the default)
java -jar jarlens.jar -i myapp.jar -o reports/

# Only the Excel workbook
java -jar jarlens.jar -i myapp.jar -o reports/ --format excel

# Everything
java -jar jarlens.jar -i myapp.jar -o reports/ --format csv,excel,json,html

# Longer top lists in the summary (1 to 100, default 10)
java -jar jarlens.jar -i myapp.jar -o reports/ --top 25
```

`--format` takes `csv`, `excel`, `json` and `html`, separated by commas (default `csv,html`). `html` writes `report.html`. All files go to one directory.

| Report | CSV | Excel (`metrics.xlsx`, one workbook) | JSON |
|---|---|---|---|
| packages | `packages.csv` | sheet `Packages` | `packages.json` |
| classes | `classes.csv` | sheet `Classes` | `classes.json` |
| methods | `methods.csv` | sheet `Methods` | `methods.json` |
| violations | `violations.csv` | sheet `Violations` | `violations.json` |
| package dependencies | `package-dependencies.csv` | sheet `Package Dependencies` | `package-dependencies.json` |
| class dependencies | `class-dependencies.csv` | sheet `Class Dependencies` | `class-dependencies.json` |
| summary | `summary.csv` | sheets `Overview`, `Summary`, `Health` | `summary.json` |
| cycles | `package-cycles.txt`, `class-cycles.txt` | sheets `Package Cycles`, `Class Cycles` | counts in the summary |
| cycle components | `cycle-components.csv` | sheet `Cycle Components` | `cycle-components.json` |
| cycle members | `cycle-members.csv` | sheet `Cycle Members` | `cycle-members.json` |
| cycle back edges | `cycle-back-edges.csv` | sheet `Cycle Back Edges` | `cycle-back-edges.json` |
| external dependencies | `external-dependencies.csv` | sheet `External Dependencies` | `external-dependencies.json` |
| nodes | `nodes.csv` | sheet `Nodes` | `nodes.json` |
| synthetic methods | `synthetic-methods.csv` | sheet `Synthetic Methods` | `synthetic-methods.json` |

Also written with `csv`: `metrics-legend.csv`, which describes every column of the CSV files (the workbook has the same descriptions in its sheet `Legend`). With `html` in `--format`: `report.html`.

### Filter Unwanted Code

Exclude generated code, test utilities, or third-party packages from analysis:

```bash
# Exclude by package prefix
java -jar jarlens.jar \
  -i myapp.jar \
  --exclude-package com.generated \
  --exclude-package com.sun.proxy \
  --exclude-package org.springframework \
  -o reports/

# Exclude by class pattern (supports * wildcard)
java -jar jarlens.jar \
  -i myapp.jar \
  --exclude-class '*$Builder' \
  --exclude-class '*Test' \
  --exclude-class '*Mock*' \
  -o reports/

# Combine both
java -jar jarlens.jar \
  -i myapp.jar \
  --exclude-package com.generated \
  --exclude-class '*$*$*' \
  -o reports/
```

`--exclude-class` patterns support only `*` as a wildcard; every other character (`.`, `$`, `[`, `?`, ...) matches literally. Exclusions are applied before `--merge-nested`, so a pattern such as `*$Builder` also works together with `--merge-nested`, and with `--merge-nested` the nested classes of an excluded class are excluded too. Excluded classes are removed completely: they don't appear in any metric, edge or cycle.

### Merge Inner Classes

Simplify the report by merging nested/inner classes with their parent:

```bash
java -jar jarlens.jar \
  -i myapp.jar \
  --merge-nested \
  -o reports/
```

This merges named nested classes — companion objects, data class helpers, sealed class variants — into their parent. Without this flag, each nested class appears as a separate row in the report.

A merged nested class takes its edges with it: dependencies, calls and foreign fields that point to `Owner$Part` point to `Owner`, from every class, also from classes that are not merged themselves.

**Always merged (regardless of flag):** anonymous classes, lambda classes and local classes (`MyClass$1`, `MyClass$myMethod$1`, `MyClass$1Helper`). They are implementation details and are merged into their nearest enclosing class (`Outer$Inner$1` merges into `Outer$Inner`). Merging them never changes dependencies on named nested classes.

**Always filtered (regardless of flag):** Kotlin compiler-generated artifacts whose bytecode structure inflates metrics with no real design information:

| Pattern | What it is | Why filtered |
|---|---|---|
| `$WhenMappings` | Ordinal lookup table for `when` on enums | `<clinit>` uses try/catch per enum constant, inflating CC artificially |
| `$$serializer` | kotlinx.serialization plugin output | 8 boilerplate methods (~15–23 WMC) per `@Serializable` class |
| `$DefaultImpls` | Java 7 compatibility holder for interface default methods | Static shim with no independent design meaning |

These filters are safe on Java JARs too — the patterns don't appear in Java bytecode, so the filter is a no-op.

> **Note for Kotlin projects:** recommend running with `--merge-nested` so companion objects and sealed class variants are attributed to their parent class. Without the flag they appear as separate classes (e.g., `MyClass$Companion` with its own Ca/Ce), which can mislead coupling analysis.

### Framework Annotations

The `Framework Instantiated` column marks classes that a framework creates (see [Framework Instantiated](#framework-instantiated)). The bundled list covers Spring, Jakarta and javax (inject, CDI, EJB, JAX-RS, servlets, JPA), Jackson, Avro, kotlinx.serialization, the AWS DynamoDB mapper and Micronaut. Add your own annotations with a file in the same format:

```bash
java -jar jarlens.jar -i myapp.jar --framework-annotations my-annotations.txt -o reports/
```

```text
# <level> <prefix of the annotation's internal name>; "#" starts a comment
class com/acme/wiring/Wired
method com/acme/events/OnEvent
field com/acme/config/Setting
bean com/acme/wiring/Produces
```

`class`, `method` and `field` say where the annotation must be; `bean` marks factory-method annotations (like `@Bean`) whose return type the framework creates. The lines are added to the bundled list. A line with an unknown level is an error naming the file and line.

### Thresholds

Every judgment in the reports (colors, violations and their severity, health points, grades, the data holder rule, which violations are expected for a kind of class, which classes are review candidates) comes from a threshold. The defaults are bundled in the JAR; `src/main/resources/default-thresholds.yaml` lists them with comments. Most limits are the values of JarLens 0.7.1; the cycle component severities, the coupling and design bands (0.10.0) and the `suppression:` and `reviewCandidates:` sections are newer, and all of them are in-sample (set by looking at a handful of JARs), not validated on a holdout. Override some of them with `--thresholds`:

```bash
java -jar jarlens.jar -i myapp.jar --thresholds my-thresholds.yaml -o reports/
```

```yaml
# my-thresholds.yaml: a metric id, and the parts to change
weightedMethodsPerClass:
  acceptable: "<= 80"                       # above 80: god class (default 50)
  severity: [">= 160: HIGH", ">= 120: MEDIUM", "else: LOW"]
accessorRatio:
  classification: [">= 0.6: DATA_HOLDER"]
lcom4:
  colors: ["> 4: HIGH", "> 2: MEDIUM", "else: LOW", "missing: NONE"]
```

A threshold has up to five parts, all optional:

| Part | Meaning |
|---|---|
| `colors` | the color of a value: `NONE`, `LOW`, `MEDIUM`, `HIGH` (the names say how large a value is, not whether that is good) |
| `acceptable` | one condition; a value outside it is a violation |
| `severity` | `LOW`, `MEDIUM`, `HIGH` or `CRITICAL`, asked only for a violation |
| `healthPoints` | the points a value adds to a health score |
| `classification` | a label: a grade, or `DATA_HOLDER` |

A rule is a list of steps checked in order; the first step that holds wins. A step is `"<condition>: <outcome>"` with the condition `> n`, `>= n`, `< n`, `<= n`, `between a and b` (both ends included), `equals n` or `else`; `"missing: <outcome>"` covers a value that is undefined. `acceptable` is one condition without an outcome.

Merge rules: a metric the file does not name keeps its defaults; of a metric the file names, the parts it gives replace the default parts as a whole and the other parts stay. An unknown metric id, an unknown part, a malformed rule, an unknown color or severity, broken YAML or a missing file stops the run with a message that names the file, before any report is written.

#### Suppression (`suppression:`)

A violation that is true but expected for the kind of class is not dropped: it stays in `violations.*` with a reason, and the summary counts it in `raw` but leaves it out of `afterFilter` (see [Suppressed violations](#suppressed-violations)). The rules are data, in a `suppression:` section next to the metric ids. A part you name replaces the default part as a whole; an empty list switches that rule off.

```yaml
suppression:
  godClass:
    kinds: [DataClass, Record, Enum, Annotation, Synthetic, Companion]   # reason kind:<Kind>
    maxCbo: "<= -1"                  # rule:wmc-cbo, off since 0.12.0; "<= 15" suppresses a big class with CBO of 15 or less
  lowCohesionClass:
    kinds: [DataClass, Record, Enum, Object, Companion, FileFacade, Synthetic]
    entityAnnotations: [Entity, Embeddable, DynamoDbBean, JsonProperty, Serializable]   # rule:entity-accessors
  highCouplingClass:
    kinds: [Synthetic]
  unstablePackage:
    afferent: "equals 0"             # a leaf package: nobody depends on it ...
    efferent: ">= 1"                 # ... and it depends on something (reason leaf-package)
  dataPackage:
    share: ">= 0.5"                  # Data Class Share of a data package
  highComplexityMethod:
    generatedMethods: true           # a generated method is not reported (reason generated-method)
```

The class kinds are those of the `Kind` column (see [Class Kinds](#class-kinds)); an unknown kind, rule or part, a wrong shape and a malformed condition stop the run with a message that names the file, the rule and the part. `rule:entity-accessors` also needs the accessor ratio of a data holder (`accessorRatio` above) and one of the `entityAnnotations` among the framework reasons of the class. All values are in-sample (keycloak-services, spring-webmvc, the 110 verified classes), not validated on a holdout.

#### List lengths (`summaryLists:`)

Three numbers decide how long a list is. A part you name replaces the default part; each is a whole number from 1.

```yaml
summaryLists:
  zoneOfPainMinClasses: 5       # Zone of Pain leaves out packages of fewer classes
  mostDependentMinClasses: 3    # Most Dependent leaves out packages of fewer classes
  topCriticalCount: 10          # entries of topCritical in the violation catalog
```

The values are in-sample constants, as they were before they moved to the thresholds; a file without the section behaves as 0.16.0.

#### Review candidates (`reviewCandidates:`)

The summary lists classes that deserve a human look: a pre-selection, never a verdict. The rules are data in the thresholds; a part you name replaces the default part.

```yaml
reviewCandidates:
  maxMethodCc: ">= 20"        # a dominant method: the most complex method of the class ...
  hotspotMethodCc: ">= 15"    # ... whose complexity ...
  hotspotMaxLocals: ">= 16"   # ... and number of local variable slots make it a hotspot
  wmc: ">= 100"               # a broad class: this many weighted methods ...
  methodCount: ">= 40"        # ... in this many methods
  rows: 25                    # how many candidates are listed (1 to 100)
```

See [Review candidates](#review-candidates). Unknown parts, a malformed condition and a `rows` outside 1 to 100 stop the run with a message that names the file and the part. All values are in-sample (the 110 verified classes of the classification study), not validated on a holdout.

#### Distributions (`distributions:`)

The percentiles of the summary and their population. A part you name replaces the default part.

```yaml
distributions:
  logicKinds: [Class, Object, FileFacade, Abstract]   # the classes the class metrics are taken over
  methodExclude: [lambda, generated, getter, setter, bodiless]   # kept out of the method population
  minN: 30            # fewer entities than this: the population is flagged small (lowN)
  confidence: 0.95    # level of every interval, above 0 and below 1
```

`methodExclude` takes `lambda`, `generated`, `bodiless` (abstract and native), `constructor`, `getter`, `setter`, `factory` and `delegate`; the default keeps constructors. The limit of a metric is the `acceptable` range of `weightedMethodsPerClass`, `couplingBetweenObjects` and `cyclomaticComplexity`; remove it and the metric has no limit and no shares. An unknown kind or method type, a `minN` below 1 and a `confidence` outside 0 to 1 stop the run with a message that names the file and the part. See [Distributions](#distributions). The defaults are in-sample (22 services, 22 to 473 classes); `minN` 30 is a convenience, not a statistical limit.

### View Version

```bash
java -jar jarlens.jar --version
# Output: 0.15.0
```

### View Help

```bash
java -jar jarlens.jar --help
```

## 📊 What You Get

### Interactive HTML Report

The HTML report is a self-contained file (works offline) with these sections:

#### 1. Summary Dashboard
- **Overview Cards**: Total packages, classes, methods, lines of code
- **Health Score**: Overall codebase health (0-10 scale)
- **Cycle Count**: Number of circular dependencies found
- **Quick Stats**: Average metrics across packages

#### 2. Package Metrics Table
- **Sortable Columns**: Click any header to sort by that metric
- **Color-Coded Cells**: Red (problematic) → Yellow (warning) → Green (healthy)
- **Search & Filter**: Find specific packages quickly
- **Expandable Rows**: Click package name to see all classes inside
- **Metric Tooltips**: Hover over column headers for metric explanations

**Columns:**
- Package Name
- Classes Count
- Ca (Afferent Coupling)
- Ce (Efferent Coupling)
- Instability (I)
- Abstractness (A)
- Distance from Main Sequence (D)
- Relational Cohesion (H)
- Cycles (count of cycles this package participates in)

#### 3. Interactive Dependency Graph
- **Cytoscape.js Visualization**: Drag, zoom, pan to explore
- **Layout Algorithms**: 
  - Force-directed (default) - Natural clustering
  - Hierarchical (dagre) - Top-down flow
  - Circular - Arrange in circle
  - Concentric - Rings by metric
- **Color Coding**: Nodes colored by selected metric (instability, coupling, health)
- **Search**: Type to highlight matching packages
- **Export**: Download as PNG image
- **Fullscreen Mode**: Maximize graph for detailed exploration

#### 4. DSM (Dependency Structure Matrix)
- **Interactive Matrix**: Shows all package-to-package dependencies
- **Multiple Orderings**:
  - Alphabetical - Sorted by package name
  - Layered - Topological sort (minimize feedback arcs)
  - Clustered - Group tightly coupled packages
- **Cycle Highlighting**: Red cells indicate circular dependencies
- **Zoom Controls**: Scale matrix for large codebases
- **Canvas Rendering**: Smooth performance even for 1000+ packages
- **Tooltips**: Hover over cell to see dependency details

#### 5. Cycles Analysis
- **Package Cycles**: Circular dependencies between packages
- **Class Cycles**: Circular dependencies between classes
- **Expandable Details**: Click to see full cycle path
- **Impact Assessment**: Number of classes involved
- **Severity Indicators**: Color-coded by cycle length

#### 6. Class Details Table
- **All Classes**: Complete list with drill-down
- **Per-Class Metrics**: DIT, NOC, CBO, LCOM4, RFC, WMC, and the [kind](#class-kinds) of each class
- **Framework Instantiated**: hover over a class name to see why a framework creates it
- **Dependency Breakdown**: See what each class depends on
- **Method List**: Expand to see all methods and their calls

### JSON Output (--format json)

`packages.json`, `classes.json`, `methods.json`, `package-dependencies.json`, `class-dependencies.json`, `cycle-components.json`, `cycle-members.json`, `cycle-back-edges.json`, `external-dependencies.json`, `nodes.json`, `synthetic-methods.json`, `violations.json` and `summary.json`. Every file starts with its `schemaVersion`: 2 for `summary.json` (the filtered counts are objects since 0.10.0), 1 for the others. The three entity files carry every column of their CSV under its camel-case name (`Avg WMC` is `avgWmc`), with numbers as numbers, flags as booleans and an undefined value as `null` (see [Undefined values](#undefined-values)). They hold one object per line, so a large JAR does not need a large heap:

```json
{
  "schemaVersion": 1,
  "classes": [
    {"class":"com.myapp.service.UserService","package":"com.myapp.service","instability":0.6,"afferentCoupling":8,"wmc":35,"lcom4":1,"tcc":null,"cycles":1,"kind":"Class"}
  ]
}
```

### Summary (`summary.*`)

One report with the judgment and the numbers behind it, in every format: `summary.csv` is a long table with the columns `Section, Rank, Subject, Metric, Value` (scalars have no rank and subject; top-list entries have both), `summary.json` nests the same sections, and the Excel sheet `Overview` has the table.

| Section | Content |
|---|---|
| Provenance | JAR, JarLens version, analysis date, the options of the run (`--merge-nested`, exclusions, annotation and threshold files, `--top`), excluded and skipped classes, warnings |
| Thresholds | the acceptable range of every metric that has one, as used in this run |
| Size | packages, classes, methods, instructions |
| Health | the four health scores and the overall score (0 to 100) |
| Judgment Inputs | the counts behind the scores: package cycles, packages in cycles, tangle percent, the number and size of the cycle components, unstable and highly coupled packages; and `God Classes`, `High Coupling Classes`, `Complex Methods` and `Low Cohesion Classes`, each as `raw` and `afterFilter` (two rows in the CSV, the second ending in `After Filter`) |
| Violations, Violations by Type, Violations by Severity | counts; every type and severity is present, also with 0 |
| Classes by Kind, Classes | classes per kind, framework-instantiated classes, generated methods |
| Top Methods, Largest Classes | the worst `--top` entries by cyclomatic complexity (as objects with the fields to join with the entity files) and by WMC, without the suppressed ones |
| Suppressed In Top Lists | how many suppressed methods and classes the two lists passed over to fill their entries |
| Review Candidates | up to 25 classes of each group that deserve a human look: a dominant method or both, ranked by impact, then broad classes, ranked by WMC (see [Review candidates](#review-candidates)) |
| Review Candidate Counts | the classes of each type before the cut, and the classes the hotspot filter dropped |
| Distributions | percentiles with intervals and the share above the limit of WMC, CBO, Ce and the method complexity (see [Distributions](#distributions)) |
| List Definitions | the order and the filter of every top list, with the values of the thresholds of the run |
| Cycle Hubs | the packages in the most package cycles (only packages in cycles), with Ca, Ce and classes |
| Zone of Pain | stable, concrete packages by distance weighted by Ca; leaves out packages with fewer than 5 classes (`summaryLists.zoneOfPainMinClasses`), data packages (Data Class Share 0.5 or more), undefined instability and packages nobody uses |
| Most Dependent | the packages with the most outgoing dependencies (Ce), 3 classes or more (`summaryLists.mostDependentMinClasses`), with their cycle count beside it |

### Graph Files (`class-dependencies`, `external-dependencies`, `nodes`, `cycle-members`, `cycle-back-edges`)

The dependency graph as tables, so a graph tool or a script loads it without parsing text cells. Every table is written as CSV, as a sheet and as JSON; numbers are numeric cells, flags are booleans.

| File | Columns | Rows |
|---|---|---|
| `class-dependencies` | `From, To, Type, Component, Cyclic, Weight` | one per pair of classes |
| `external-dependencies` | `From, To, To Package, Type, Weight, JDK` | one per class of the JAR and class outside the JAR it depends on |
| `nodes` | `Name, Level, Kind, Package, External` | one per package (`package`), per class (`class`, with its kind) and per external class (`external`) |
| `cycle-members` | `Component, Member` | one per member of a tangle (the rows of a component equal its `Size`) |
| `cycle-back-edges` | `Component, From, To, Count` | one per dependency to cut first (as the packed `BackEdges` cell, up to 10 per tangle); `Count` is its class dependencies |

- **`Weight`** is the number of members of the `From` class (class header, each field, each method including lambda bodies) that name the `To` class. A member counts once however often it names the target, so a method that calls it ten times weighs 1. The weight is at least 1. Under `--merge-nested` the weights of the merged classes are summed.
- **External dependencies** are the classes the JAR uses but does not contain. `JDK` is true for the packages `java.`, `javax.`, `jdk.` and `sun.` (the Kotlin standard library is not marked). Classes of `--exclude` are left out. The graph itself stays inside the JAR: cycles, Ca and Ce do not count external classes. A nested external class keeps the `$` of its bytecode name.
- **Nodes** carry no metrics: join by `Name` to `packages.csv` and `classes.csv`. An isolated class is a node without an edge.
- **`synthetic-methods`** (`Package, Class, Method, Descriptor, Kind, Declaring Class`) lists the methods the compiler generated and `methods.csv` leaves out: bridges (`Kind` `BRIDGE`, e.g. `compareTo(Object)`), `$values`, `access$000` accessors and Kotlin `foo$default` stubs (`SYNTHETIC`). The key columns are those of `methods.csv`, so a finding of another tool joins by `Declaring Class`, `Method` and `Descriptor` into one of the two files. Lambda bodies stay in `methods.csv`; no metric is computed for a synthetic method.
- An Excel sheet holds at most 1,048,575 rows and JarLens does not cut a table to fit; `external-dependencies` is the largest (hibernate-core: 252,066 rows). Use the CSV or JSON beyond the limit.

### Cycle Components (`cycle-components.*`)

The cycle files list paths; the components say how many separate tangles there are and what to cut. One row per strongly connected component of two or more packages or classes: keycloak-services has 496 package cycles, but they are two tangles of 113 and 2 packages.

`ID, Level, Size, Paths, ParentChildOnly, Hubs, BackEdges, BackEdgeTotal, Members`

| Column | Meaning |
|---|---|
| `ID` | `PKGSCC_nnn` (package tangle) or `CLSSCC_nnn` (class tangle), largest first; packages come before classes |
| `Level` | `package` or `class` |
| `Size` | packages or classes in the tangle |
| `Paths` | cycles of `package-cycles.txt` / `class-cycles.txt` that lie inside it; every listed cycle lies in exactly one component |
| `ParentChildOnly` | package level: one hub package with its direct sub-packages, and every dependency inside the tangle touches the hub (no dependency between two children); a package and one sub-package is the smallest case. Class level: all classes belong to one top-level class (the outer class and its nested classes). The cheapest kind of tangle to fix |
| `Hubs` | the up to 5 members in the most cycles, each as `name [cycles n, ca n, ce n]`, joined with `;` |
| `BackEdges` | the up to 10 dependencies to cut first, each as `from -> to (class dependencies)`, joined with `;`. They come from a greedy feedback arc set; dependencies where a stable package depends on a less stable one come first, then those with the fewest class dependencies |
| `BackEdgeTotal` | the number of all back edges of the tangle; `BackEdges` lists the first 10 of them, so a total above 10 means the list is cut (checkstyle: 2,391 back edges in the largest class tangle) |
| `Members` | every package or class of the tangle, joined with `;` |

In JSON (`cycle-components.json`, `schemaVersion` and `components`) the hubs (`name, inCycles, ca, ce`), back edges (`from, to, classEdges`) and members are arrays; `backEdgeTotal` is a number. Excel has a sheet `Cycle Components`; an Excel cell holds at most 32,767 characters, so a tangle with thousands of members is cut after the last whole entry with a marker (the CSV and JSON files keep all of it). The CSV cell can be longer than the 131,072 characters that Python's `csv` module reads by default (hibernate-core: 4,566 classes in one tangle); raise `csv.field_size_limit` or read the JSON.

`packages.csv` and `classes.csv` end with `Component` (the id of the tangle the package or class is in, empty if none). `package-dependencies` and `class-dependencies` end with `Component` and `Cyclic`: `Cyclic` is true when both ends are in the same tangle, so the dependencies inside tangles are a filter on that column. The summary's Judgment Inputs count `Package Components`, `Class Components`, the `Largest Component` (packages) and `Largest Class Component`, and `Parent Child Only` (package tangles) and `Nested Only Class Components`.

### Review candidates

`summary.reviewCandidates` (the section `Review Candidates` of `summary.csv` and of the sheet `Overview`) lists up to 25 classes that deserve a human look. It replaces the verdict "God class" in the summary: classes with one tangled method, or many unrelated ones, are only worth reading first.

| Type | Rule (defaults) |
|---|---|
| `dominant method` | the most complex method has a cyclomatic complexity of 20 or more, and its top method is a hotspot: complexity 15 or more with 16 or more local variable slots. The hotspot filter drops the flat switches: a method of CC 197 with 3 locals (`ExcelExporter.getMetricDescription`) is a table, not a tangle |
| `broad` | WMC of 100 or more in 40 or more methods |
| `both` | both rules apply |

A class of a kind whose God class violation is expected (data class, record, enum, annotation, synthetic, companion) is skipped. A class that is big but not coupled (suppressed by `rule:wmc-cbo`) stays: that is what the list is for. **Each type is ranked by its own key and cut to its own rows** (the `rows` threshold, 25 by default): the dominant methods and the classes that are both first, by `Impact` (the complexity of the top method times (1 + Ca), so heavily used classes come first), then the broad ones by `WMC`; ties by class name. So at most 50 candidates are listed, and many broad classes cannot push out the dominant ones. The section `Review Candidate Counts` (`reviewCandidateCounts`) says how many classes of each type the rules found before the cut and how many the hotspot filter dropped (a method of the complexity of a dominant method, but neither a hotspot nor a broad class), so the list stays explainable: on checkstyle the filter dropped 149 classes and 60 qualify as dominant method or both.

Fields of a candidate (JSON key in brackets): `Class` (`class`, the join key into `classes.csv`), `Package`, `Kind`, `Type`, `Reasons` (the metrics that fired, such as `maxCc=34`, `topMethodMaxLocals=22`, `wmc=140`, `methodCount=45`), `Top Method` (`topMethod`: an object with `name`, `descriptor`, `cyclomaticComplexity`, `firstLine`, `maxLocals` and `declaringClass`; one text in the CSV), `Ca`, `CBO`, `LCOM4`, `Framework Instantiated`, `Impact` and `WMC` (what ordered the broad classes). The section `List Definitions` (`listDefinitions`) states the order and the filter of every top list, with the values of the thresholds of the run.

The top methods of the summary are objects too: `class` (the join key into `classes.csv`), `name`, `descriptor`, `firstLine`, `kind` (of the class), `cyclomaticComplexity`, `instructions` and `declaringClass`. A host class that merged anonymous classes can hold several methods with the same name and descriptor; `declaringClass` tells them apart, as in `methods.csv`.

### Distributions

`summary.distributions` (the section `Distributions` of `summary.csv` and of the sheet `Overview`) describes the shape of the class and method metrics of one JAR with numbers that compare across JARs without a corpus. It has no mean, ranking, score, corpus percentile or size adjustment.

- **Population:** the logic classes (`Class`, `Object`, `FileFacade`, `Abstract`, so data classes, interfaces, enums, records and annotations are out) for WMC, CBO and Ce, and the methods of those classes for the cyclomatic complexity, without lambdas, generated, accessor and bodiless methods (constructors stay in). `population` gives the counts, the instructions and `methodRule`, the rule in words as it was applied.
- **Statistics:** `n`, `lowN` (true below `minN`), p50, p75 and p90 (linear interpolation, type 7; the method complexity has no p50, it is 1 for nearly every JAR), and `max`. Each percentile has `lo` and `hi`, a distribution-free interval from order statistics at `confidence`, and the flags `loOpen` and `hiOpen`: true if the sample cannot bound the percentile on that side and the end is the sample minimum or maximum. Expect `hiOpen` for p90 on small JARs.
- **Limits:** `limit` is the effective limit of the metric from the thresholds, `shareAbove` the percent of the entities above it and `instructionShareAbove` the percent of the instructions that sit in them. Without a limit (Ce has none) they are empty.
- **In `summary.csv`** the block is one row per value: the subject is `population`, `settings` or the metric (`class.wmc`, `method.cc`), the metric is the statistic (`p90`, `p90 Lo`, `p90 Hi Open`, `Share Above`). The `Legend` describes every field.
- **Read it with care:** everything was set on 22 services and is in-sample; the intervals at another `confidence` are not comparable with those at 0.95; the method rule has the largest effect on the method percentiles. `--merge-nested` is honoured: classes and methods are those of the merged view.

### Violations (`violations.*`)

One row per violation: `ID, Type, Severity, Category, Package, Class, Method, Descriptor, Declaring Class, Class Kind, Metric, Value, Threshold, Unit, Title, Cycle, Suppressed, Framework Instantiated`. For a circular dependency, `ID` is the id of its [cycle component](#cycle-components-cycle-components) (`PKGSCC_nnn`, `CLSSCC_nnn`), `Value` its size and `Cycle` its hubs (joined with semicolons, an array in JSON; empty for other violations); there is one such violation per component, not one per path, so keycloak-services has 2 instead of 496 (the paths stay in `package-cycles.txt`). Package tangles are CRITICAL from 3 packages, HIGH for 2, MEDIUM for a package with its direct sub-packages; class tangles are MEDIUM within one package, HIGH from 3 classes across packages, never CRITICAL, and an outer class with only its nested classes has none (severities are the thresholds `packageComponentSize`, `packageParentChildComponent`, `classComponentWithinPackage`, `classComponentAcrossPackages`; `violations.json` has `schemaVersion` 2); `Suppressed` is explained below, and `Framework Instantiated` lists how a framework creates the class (joined with semicolons, an array in JSON). The entity files carry no violations; join on `Class` and `Method` (and `Descriptor`, which tells overloads apart).

#### Suppressed violations

`Suppressed` holds the reason a violation is expected for the kind of class, and is empty for a finding:

| Reason | Violation | When |
|---|---|---|
| `kind:<Kind>` | `GOD_CLASS`, `LOW_COHESION_CLASS`, `HIGH_COUPLING_CLASS` | the class is of a kind that rule names (a data class, record, enum, ...) |
| `rule:wmc-cbo` | `GOD_CLASS` | WMC is over its limit but CBO is at most `maxCbo`: a big class that is not coupled. Off by default since 0.12.0 (`maxCbo: "<= -1"`) |
| `rule:entity-accessors` | `LOW_COHESION_CLASS` | a framework entity (`annotation:Entity`, `DynamoDbBean`, ...) with the accessor ratio of a data holder |
| `generated-method` | `HIGH_COMPLEXITY_METHOD` | the method is generated (data class, record and enum members) |
| `leaf-package` | `UNSTABLE_PACKAGE` | nobody depends on the package (Ca = 0) and it depends on something (Ce of 1 or more) |

A suppressed violation stays in the file, so nothing is lost and the filter can be audited; only `-ep` and `-ec` remove a class. The summary counts `godClasses`, `highCouplingClasses`, `lowCohesionClasses` and `complexMethods` twice: `raw` is every violation of the type (the count of 0.9.1) and `afterFilter` leaves out the suppressed ones. `largestClasses` and `topMethods` skip a class whose God class violation, or a method whose complexity violation, is suppressed, and the section `suppressedInTopLists` says how many were passed over. On keycloak-services the God classes drop from 139 to 55 (83 by `rule:wmc-cbo`, one enum) and the low cohesion classes from 457 to 381. The rules are the `suppression:` section of the [thresholds](#thresholds).

### CSV Output (--format csv)

`packages.csv` (one row per package), `classes.csv` (one row per class) and `methods.csv` (one row per method) contain a header row followed by data rows only, so they load directly into spreadsheet tools, pandas or R. Every column is described in `metrics-legend.csv` (`File, Column, Description`). Numbers use `.` as decimal separator; ratios have three decimals, counts none; undefined values are empty fields.

`packages.csv` ends with `Instability, Abstractness, Distance, Cycles, Data Class Share, Component` and `classes.csv` with `Cycles, Framework Instantiated, Kind, Generated Methods, ATFD Resolved, ATFD Classes Resolved, Component, Source File`. `Cycles` is the number of cycles in `package-cycles.txt` or `class-cycles.txt` that the package or class is part of, as in the HTML report. New columns are always appended, so existing columns keep their position.

`methods.csv` columns: `Package, Class, Method, Descriptor, Visibility, Is Lambda, Kind, Cyclomatic Complexity, Instructions, Loops, Max Loop Nesting, Switch Cases, Max Stack, Max Locals, Parameters, Fan-In, Fan-Out, Coupling, Distinct Called Classes, ATFD, ATFD Resolved, Is Static, Has Body, Is Generated, Enclosing Method, First Line, Declaring Class`. Use it to tell one large flat `switch` (high CC, many Switch Cases) from one tangled method (high CC, nested loops, few cases), and to add the CC of a method's lambdas to the method through `Enclosing Method`. A large JAR has tens of thousands of rows (Hibernate: ~76,000).

### Excel Output (--format excel → metrics.xlsx)

One workbook with every report in its own sheet:
- **Summary** - the 35 JAR columns
- **Health** - the health scores, the counts behind them (after the filter) and the thresholds they were counted with. `Cycle Paths` is the number of paths of `package-cycles.txt`, for information; `Structural Violations` counts the cycle components
- **Packages**, **Classes** - package and class metrics
- **Methods** - One row per method, with numeric metric cells, an autofilter and a frozen header row
- **Package Cycles**, **Class Cycles** - the cycles
- **Violations** - one row per violation
- **Package Dependencies**, **Class Dependencies** - the edges of the dependency graphs
- **Overview** - the [summary](#summary-summary) as a long table
- **Legend** - the description of every column of the sheets Packages, Classes, Methods, Violations, the two dependency sheets, Cycle Components and Overview, as `metrics-legend.csv` has it (with the sheet name instead of the file name)

### Text Output (--format csv → package-cycles.txt, class-cycles.txt)

Human-readable lists of all detected cycles (see [Cycles](#cycles)), one closed path per line:

**package-cycles.txt:**
```
Package-Level Circular Dependencies
============================================================

Total package cycles detected: 2

com.myapp.repository -> com.myapp.service -> com.myapp.repository
com.myapp.model -> com.myapp.util -> com.myapp.model
```

`class-cycles.txt` has the same layout with fully qualified class names.

## 📐 Metrics Reference

### Package-Level Metrics

| Metric | Symbol | Description | Interpretation |
|--------|--------|-------------|----------------|
| **Afferent Coupling** | Ca | Number of class-to-class dependencies from classes in other packages into this package | Higher = more responsibility, harder to change |
| **Efferent Coupling** | Ce | Number of class-to-class dependencies from this package to classes in other packages | Higher = more fragile, depends on many things |
| **Instability** | I | `Ce / (Ca + Ce)` - Ratio of outgoing to total coupling | 0 = maximally stable, 1 = maximally unstable |
| **Abstractness** | A | Ratio of abstract classes to total classes | 0 = concrete, 1 = fully abstract |
| **Distance from Main Sequence** | D | `abs(A + I - 1)` - How far from ideal balance | 0 = ideal, >0.3 = problematic |
| **Relational Cohesion** | H | `(R + 1) / N`, R = dependencies between classes of the package, N = classes | <1.5 = low cohesion, >4.0 = high cohesion |
| **Data Class Share** | - | Share of classes that hold data: [kind](#class-kinds) `DataClass` or `Record`, or Accessor Ratio ≥ 0.5, each class once; interfaces count in the denominator | high with A ≈ 0 and I ≈ 0 = data package (DTOs, domain model): the Zone of Pain is expected there |

#### The Main Sequence

The **Main Sequence** is the ideal balance between abstractness and stability:

- **Zone of Pain** (I=0, A=0): Highly stable but concrete - rigid, hard to extend
- **Zone of Uselessness** (I=1, A=1): Abstract but unstable - no real implementation
- **Main Sequence** (A + I ≈ 1): Ideal balance - stable packages are abstract, unstable packages are concrete

**Good packages** have D < 0.3 (close to the main sequence).

#### Interpreting Instability

- **I ≈ 0 (Stable)**: Package is depended upon by many, depends on few. Should be abstract (interfaces) to allow flexibility.
- **I ≈ 0.5 (Balanced)**: Moderate dependencies both ways.
- **I ≈ 1 (Unstable)**: Package depends on many, depended upon by few. Can be concrete (implementations).

**Examples:**
- Database utility package: Should be stable (I ≈ 0) and abstract (A ≈ 1)
- Main application entry point: Can be unstable (I ≈ 1) and concrete (A ≈ 0)

### Class-Level Metrics

| Metric | Description | Good Range | Interpretation |
|--------|-------------|------------|----------------|
| **DIT** | Depth of Inheritance Tree - how many ancestors | 2-5 | <2 = no reuse, >5 = too complex |
| **NOC** | Number of Children - direct subclasses | 0-10 | >10 = god class or over-abstraction |
| **CBO** | Coupling Between Objects - distinct classes this class uses **or** is used by (union of Ca and Ce). The outgoing-only count is the `Ce` column | <20 | >20 = high coupling, fragile |
| **LCOM4** | Lack of Cohesion in Methods v4 - connected components of methods linked by shared instance fields or calls | 1-3 | 1 = perfect cohesion, >4 = split class |
| **TCC** | Tight Class Cohesion - share of method pairs using a common instance field. Undefined without instance fields or with fewer than 2 methods | >0.5 | <0.2 = low cohesion |
| **RFC** | Response For Class - total methods that can be called | <50 | >50 = complex, hard to test |
| **Constructors / Getters / Setters / Factories / Delegates** | Number of methods of each [kind](#method-kinds). Kotlin data class `componentN` and `copy` are not counted | - | - |
| **Accessor Ratio** | Getters + setters over behavioural methods: methods with a body, without constructors, `<clinit>`, lambdas and [generated methods](#generated-methods). Undefined without behavioural methods | - | close to 1 = data holder |
| **Delegation Ratio** | Delegates over behavioural methods. Undefined without behavioural methods | - | close to 1 = facade or wrapper |
| **ATFD** | Access To Foreign Data - distinct fields of unrelated classes of the JAR that the class reads or writes, directly or through getters and setters. See [ATFD](#atfd) | ≤5 | >5 with WMC ≥ 47 and TCC < 1/3 = God Class (Lanza & Marinescu) |
| **ATFD Classes** | distinct classes whose fields make up ATFD | - | - |
| **ATFD Resolved / ATFD Classes Resolved** | ATFD plus data reached through interface or abstract accessors whose implementations are all plain. See [ATFD Resolved](#atfd-resolved) | - | ≥ ATFD |
| **Kind** | Annotation, Interface, Enum, Record, FileFacade, Synthetic, Companion, Object, DataClass, Abstract or Class. See [Class Kinds](#class-kinds). The `Type` column is unchanged | - | - |
| **Generated Methods** | compiler-generated methods, including synthetic ones that are not in Method Count. See [Generated Methods](#generated-methods) | - | - |
| **Framework Instantiated** | how a framework creates the class, e.g. `services;spi-factory`, `annotation:Path`. Empty if not detected. See [Framework Instantiated](#framework-instantiated) | - | set with Ca = 0 = used by the framework, not unused |
| **WMC** | Weighted Methods per Class - sum of cyclomatic complexity of the class's methods (compiler-generated bridge/synthetic methods excluded, lambda bodies included) | <=100 | >100 = god class (limit 50 before 0.12.0) |

#### Class Kinds

`Kind` comes from the access flags, the superclass and `kotlin.Metadata`. The first rule that matches wins:

| Kind | Rule | Example |
|------|------|---------|
| `Annotation` | `ACC_ANNOTATION` | `@interface Marker`, `annotation class Marker` |
| `Interface` | `ACC_INTERFACE` | Java and Kotlin interfaces |
| `Enum` | `ACC_ENUM` | `enum Color`, `enum class Color` |
| `Record` | superclass `java.lang.Record` | `record Point(int x, int y)` |
| `FileFacade` | `kotlin.Metadata` kind 2, 4 or 5 | `ApplicationKt` (top-level functions and properties), `@JvmMultifileClass` facades and their parts |
| `Synthetic` | `kotlin.Metadata` kind 3, or `ACC_SYNTHETIC` | Kotlin lambda classes, `$WhenMappings`, javac switch maps |
| `Companion` | Kotlin class held by its outer class in a `static final` field named like it | `companion object`, `companion object Factory` |
| `Object` | Kotlin class with a `public static final INSTANCE` of its own type | `object Registry`, `data object Empty` |
| `DataClass` | Kotlin class with `component1()` and a `copy` returning its own type | `data class Point(val x: Int)` |
| `Abstract` | `ACC_ABSTRACT` | abstract and sealed classes |
| `Class` | everything else | |

The Kotlin kinds need `kotlin.Metadata`, so a Java singleton with an `INSTANCE` field stays a `Class`. Anonymous and synthetic classes are merged into their host, so `Synthetic` rarely appears in `classes.csv`. With `--merge-nested` a merged class keeps the kind of its top-level class. In `violations.csv` and `violations.json`, a violation of a class or method carries the kind (`Class Kind`, `classKind`), so file facades, companions and data classes can be told apart in the violation lists. Method violations also carry the method's JVM descriptor (`Descriptor`) and its declaring class (`Declaring Class`, since 0.7.1), which tell overloads and methods of merged classes apart.

#### Generated Methods

A method is generated when it is:
- synthetic or a bridge, including Kotlin `$default` stubs, but not a lambda body;
- `componentN()`, `copy` returning the own type, or `copy$default` of a `DataClass`;
- `equals`, `hashCode` or `toString` of a `DataClass` or `Record`, also when written by hand;
- the static `values()` or `valueOf(String)` of an `Enum`.

Generated methods are not behavioural, so they don't lower the Accessor Ratio: a Kotlin data class or a record with plain properties has Accessor Ratio 1.0. WMC and Method Count are unchanged. `Generated Methods` counts all of them per class, including synthetic methods, which are not in Method Count or `methods.csv`.

#### Framework Instantiated

Classes that a framework creates often have Ca = 0, although they are used. `Framework Instantiated` lists why a class is created by a framework, in this order:

| Reason | Detection |
|--------|-----------|
| `services` | listed in a `META-INF/services` file of the JAR |
| `spi-factory` | returned by a public method of a `services` class (interfaces and abstract classes too) |
| `bean` | returned by a `@Bean` or `@Produces` method |
| `annotation:<Name>` | the first [framework annotation](#framework-annotations) on the class, then its methods, then its fields, e.g. `annotation:Component`, `annotation:Path`, `annotation:JsonProperty` |

At most one `annotation:` reason is reported: the column is evidence that a framework creates the class, not a list of its annotations. Nested classes inherit nothing (the `$Builder` of a `@Component` is not flagged); with `--merge-nested` the reasons of nested classes are united into the top-level class. Excluded classes are not reported and create nothing.

Known limitation: classes registered in code (Spring default strategies, Ktor `install(...)`, class names in configuration files) leave no trace in bytecode and are not detected. On library JARs the column therefore marks few classes; its target is application code.

#### Interpreting LCOM4

LCOM4 counts the number of connected components in a class:

- **LCOM4 = 1**: Perfect cohesion - all methods use related fields
- **LCOM4 = 2**: Two distinct responsibilities - consider splitting
- **LCOM4 ≥ 4**: Multiple unrelated responsibilities - definitely split

**Example:**
```java
class UserManager {
    // Component 1: User CRUD
    User findUser(String id) { ... }
    void saveUser(User u) { ... }
    
    // Component 2: Email sending (unrelated!)
    void sendEmail(String to) { ... }
}
// LCOM4 = 2, should split into UserRepository and EmailService
```

#### Interpreting DIT

- **DIT = 0-1**: No inheritance, may miss abstraction opportunities
- **DIT = 2-3**: Good use of inheritance
- **DIT = 4-5**: Deep hierarchy, still manageable
- **DIT > 5**: Too deep, hard to understand behavior

### Health Score Calculation

The overall health (0-100) is the average of four component scores (each 0-100):

| Component | Inputs and points |
|---|---|
| **Coupling** | average package instability (10-50), average class CBO (5-30), share of the classes in class tangles, without the tangles of an outer class and its nested classes (under 10 %: 20, under 20 %: 15, under 35 %: 10, under 50 %: 5, else 0). Until 0.9.1 the last input was the number of cycle paths (0, 1-2, 3 or more: 20/10/0), which was 0 for almost every JAR |
| **Complexity** | average class WMC (10-40), average method CC (10-40), maximum class WMC (<50: 20, <100: 10, else 0) |
| **Cohesion** | average LCOM4 (10-60), average relational cohesion H (1.5-4.0: 40, 1.0-1.5: 25, <1.0: 10, >4.0: 20) |
| **Design quality** | share of the packages in package components, without a package and its direct sub-packages (under 10 %: 40, under 40 %: 30, under 60 %: 20, under 80 %: 10, else 0; until 0.9.1 the share of packages in cycles, which was over 20 % and so 0 points for every tangled JAR) + average distance from the main sequence D (<0.2: 60, <0.4: 40, <0.6: 20, else 10; 30 if no package has coupling data) |

Grades: 90+ excellent, 70+ good, 50+ acceptable, below 50 poor. Violation totals count each finding once, after the filter: a [suppressed violation](#suppressed-violations) is not counted, and a cycle component is one violation however many paths it holds. The shares are reported as `Class Tangle Percent` and `Package Component Percent` in the summary. The limits are in-sample (the 9 JARs of the check), not validated on a holdout; on those JARs the coupling score of 0.10.0 differs from 0.9.1 by -5 to +15 points, the design score by 0 to +20 and the overall health by -2 to +8.

### Dependency Types

Each class-to-class edge has the strongest type found between the two classes (INHERITANCE > COMPOSITION > ANNOTATION > DEPENDENCY):

| Type | Created by | Example |
|------|-----------|---------|
| **INHERITANCE** | `extends` / `implements` | `class Dog extends Animal` |
| **COMPOSITION** | field type, including generic type arguments | `List<Order> orders` |
| **ANNOTATION** | annotation on a class, field, method or parameter (any retention) | `@Entity class User` |
| **DEPENDENCY** | method calls, field access, `new`, casts, `instanceof`, class literals, method references, parameter/return/`throws` types and generic signatures of methods, catch types | `User find(UserId id) throws NotFound` |

Only classes inside the analyzed JAR count; dependencies on the JDK and third-party libraries are ignored.

### Cycles

Cycles are derived from the strongly connected components ("tangles") of the dependency graph. For every edge inside a tangle, the shortest cycle through that edge is reported, so every cyclic edge and every package or class in a tangle appears in at least one listed cycle. The result doesn't depend on the order of classes in the JAR. Each cycle is a closed path starting at its alphabetically first node, e.g. `a -> b -> a`; its length is the number of distinct nodes.

### Undefined Values

Some metrics are undefined for some classes or packages. They are an empty field in CSV, an empty cell in Excel, `null` in JSON and a dash (–) in HTML. Every format writes a number the same way: counts as whole numbers, ratios and averages rounded to three decimals (in Excel real numbers with the formats `0` and `0.000`, so a column sorts by its values):

- **Instability** when Ca = Ce = 0 (nothing depends on it and it depends on nothing inside the JAR)
- **TCC** when the class has no instance fields or fewer than 2 methods
- **Accessor Ratio** and **Delegation Ratio** when the class has no behavioural methods (interfaces with only abstract methods, classes with only constructors, enums with only `values` and `valueOf`)
- **Distance from the main sequence** when instability is undefined
- **Data Class Share** for a package without classes

`Enclosing Method` and `First Line` are empty when unknown (`null` in JSON): `First Line` without debug info, for methods without a body, and for code the Kotlin compiler generates without line numbers.

LCOM4 is 1 for classes without instance fields (no state to split).

### Method Metrics

| Metric | Description |
|--------|-------------|
| **Cyclomatic complexity** | 1 + conditional branches + catch clauses + switch cases. `finally`/`synchronized` handlers and switch gaps are not counted. Known limitation: a `switch` on a String is counted twice (javac compiles it to two switches) |
| **Instructions** | bytecode instructions |
| **Loops / Max Loop Nesting** | loops (backward jumps grouped by loop header) and their deepest nesting |
| **Max Stack / Max Locals** | JVM operand stack depth and local variable slots |
| **Switch Cases** | cases of `tableswitch`/`lookupswitch` instructions; default branch and tableswitch gaps are not counted |
| **Fan-in / Fan-out** | calls from / to other methods inside the JAR; calls to inherited methods are attributed to the declaring class |
| **Distinct Called Classes** | distinct classes inside the JAR that the method calls, excluding its own class |
| **Is Lambda** | the method is the compiled body of a lambda (`lambda$...`), not a declared method |
| **Kind** | what the method does, see [Method Kinds](#method-kinds) |
| **ATFD** | fields of unrelated classes of the JAR that the method reads or writes, see [ATFD](#atfd) |
| **ATFD Resolved** | ATFD plus data reached through abstract accessors, see [ATFD Resolved](#atfd-resolved) |
| **Is Static** | the method is static (the descriptor doesn't show it) |
| **Has Body** | false for abstract and native methods (`Instructions` = 0) |
| **Is Generated** | the method is [generated](#generated-methods) |
| **Enclosing Method** | for a lambda body: name and descriptor of the method of the same class that creates it (for nested lambdas, the outer lambda). For the methods of a Kotlin lambda compiled to a class, such as a suspend lambda: the method that creates the class. Sum a method's CC with its lambdas' through this column |
| **First Line** | smallest line number of the method in the source file |
| **Declaring Class** | the class the method was compiled into: the class itself, or the anonymous class (always merged into its host) or nested class (with `--merge-nested`) it comes from. One class can hold several methods with the same name and descriptor, such as the `run()` of two anonymous `Runnable`s; the declaring class tells them apart. `Declaring Class` in `violations.csv` and `declaringClass` in `violations.json` (method violations) |

#### Method Kinds

The kind comes from the **bytecode shape** of the method, never from its name. The same rules apply to Java and Kotlin. Anything that does not match exactly is `OTHER`: a getter with a side effect, a setter with validation, a fluent setter (`return this`), a method with two calls.

| Kind | Rule | Java example | Kotlin example |
|------|------|--------------|----------------|
| `CONSTRUCTOR` | `<init>` | `Foo() {}` | `class Foo(val x: Int)` |
| `GETTER` | returns one field of its own class, nothing else | `int getX() { return x; }`, record accessor | `val x`, `var x`, `lateinit var x`, `object` and companion properties, top-level properties |
| `SETTER` | stores its only parameter in one field of its own class, nothing else | `void setX(int x) { this.x = x; }` | `var x` (the compiler-inserted parameter null check is ignored) |
| `FACTORY` | creates and returns an instance of **another** type, from parameters, fields and constants | `static Shape circle() { return new Circle(); }` | `fun circle(): Shape = Circle()` |
| `DELEGATE` | forwards to exactly one instance method of another class **of the JAR**, nothing else | `int run(int x) { return svc.run(x); }` | `class X(svc: Svc) : Svc by svc`, `fun run(x: String) = svc.run(x)` |
| `OTHER` | everything else | `getX() { return x > 0 ? x : 0; }`, `name.trim()`, `static Foo of() { return new Foo(); }` | custom getter or setter, `by lazy`, companion `create()` returning the outer class, `list.toList()` |

Notes:
- Calls into the JDK or libraries are not delegation (`name.trim()`, `list.size()`), and neither are static calls. Delegation depends on the JAR boundary: a library that wraps its own types heavily shows higher delegation ratios.
- Creating the own type is not a factory, so Java `static Foo of()` and a Kotlin companion `create()` are `OTHER`.
- Kotlin delegated properties (`by lazy`, `Delegates.observable`) are `OTHER`.
- A Kotlin data class and a Java record with the same properties get the same counts and ratios: `componentN` and `copy` are skipped.
- Constructors of merged anonymous and local classes count for the host class, like method count and WMC.

#### ATFD

**Access To Foreign Data** (Lanza & Marinescu) counts the fields of unrelated classes that a class uses. A field counts if a method reads or writes it directly, or calls its [`GETTER` or `SETTER`](#method-kinds). The getter and the setter of one field count once.

| Counted | Java | Kotlin |
|---------|------|--------|
| field through an accessor | `account.getOwner()`, `account.setOwner(o)`, record accessor, `map(Account::getOwner)` | `account.owner`, `lateinit var`, data class property and `componentN` |
| field directly | `account.balance` | `@JvmField` property |
| static state that is not final | `Account.openCount`, static getter | `object` `var`, companion `var`, top-level `var` and `lateinit var` |

Not counted:
- **Constants:** `static final` fields, enum constants, `const val`, and the `val`s of objects, companions and files.
- **Related classes:** the class itself, its nested, anonymous and local classes, its lambdas, and all their supertypes. An inner class reading its outer class, or a subclass reading an inherited field, is not foreign.
- **Outside the JAR:** JDK and library fields (`point.x`, `list.size()`).
- **Methods that are not plain accessors:** a getter with logic, a lazy-init getter, a custom Kotlin getter, `by lazy`, and calls through an interface or an abstract method, because the implementation is not known statically (see [ATFD Resolved](#atfd-resolved)).

Notes:
- **ATFD Classes** counts the classes declaring those fields. With `--merge-nested`, a foreign nested class counts as its top-level class.
- Classes removed with `--exclude` do not count, as for Ce.
- Kotlin extension functions in a file facade (`*Kt`) read their receiver's properties, which counts as foreign data.
- Lanza & Marinescu flag a God Class when `ATFD > 5`, `WMC ≥ 47` and `TCC < 1/3`. The rule can be applied with `ATFD` or with `ATFD Resolved`. The JarLens God Class violation is `WMC > 100` (50 before 0.12.0).

#### ATFD Resolved

`ATFD Resolved` adds the data a class reaches through calls to interface or abstract methods whose implementations in the JAR are all plain getters or setters. On interface-heavy code this is most of the data access: Checkstyle's checks read the AST through the `DetailAST` interface, whose only implementation has plain getters. `ATFD` itself is unchanged, so its numbers stay comparable.

- The implementations are the classes of the JAR (without excluded ones) that have the called type among their supertypes and declare the method with a body. If one has logic, or there is none, the call is not counted.
- The fields behind the implementations follow the ATFD rules above (constants, related classes, exclusions).
- **One implementation:** the call stands for its field, as a direct access would.
- **Several implementations:** the call reads one datum at run time, so it counts once, for the type declaring the abstract method. The getter and setter of one abstract property count once, as for a field.
- `ATFD Classes Resolved` counts the classes behind `ATFD Resolved`.

| Java | Kotlin | ATFD Resolved |
|------|--------|---------------|
| `ast.getType()`, `DetailAST` has one implementation with a plain getter | interface property with one implementation | its field |
| `shape.getName()`, two implementations with plain getters | `shape.name`, two implementations | 1 for `Shape` |
| `named.getName()`, the implementation computes the name | custom getter in the implementation | not counted |

---


## 🆕 Changes in 0.14.0

`classes.csv` (and the Classes sheet, `classes.json` as `sourceFile`, and the class table of the HTML report) gets the column `Source File`: the file the class was compiled from, read from the SourceFile attribute (for example `Foo.kt`, empty if the compiler left it out). `Package` and `Source File` name the source file, so a class joins with a source tree (for example the class table of gitlens) even where `Class` does not match: Kotlin `FooKt` facades and several classes per file. Nothing else changes.

## Changes in 0.13.0

0.13.0 makes `html` a value of `--format` and removes the option `--html`. The default is `csv,html` (was `csv,json`); `json` and `excel` are written only when asked for, for example `--format csv,json,html`. Nothing else changes.

## Changes in 0.12.0

0.12.0 changes the default limits to the evidence of 232 judged classes of 17 projects: a God class is WMC above 100 (was 50), a complex method CC above 15 (was 10), CBO and LCOM4 findings are informational (severity LOW), and the suppression rule `wmc-cbo` is off. **No metric value and no health score changes; the violations do** (fewer visible God classes and complex methods, far fewer HIGH ones). A thresholds file can restore every old value. See the CHANGELOG.

## Changes in 0.11.1

0.11.1 writes numbers and undefined values the same way in every format. **No metric, violation or score changes.** Excel holds real numbers (whole numbers with the format `0`, ratios with `0.000`), so every column sorts by its values. CSV, Excel, HTML and JSON round a ratio to three decimals. An undefined value is an empty field in CSV and Excel (before: `N/A`), `null` in JSON and a dash (–) in HTML. See [Undefined Values](#undefined-values) and the CHANGELOG.

## Changes in 0.11.0

0.11.0 adds the section `distributions` to the summary. **Nothing else changes:** every other file is byte-identical to 0.10.1 (checked on 9 JARs, among them the 8 of Iteration 16 and JarLens itself); `summary.json`, `summary.csv`, the sheet `Overview` and the legend gain rows, and `summary.thresholds` echoes the four `distributions.*` settings. `schemaVersion` of `summary.json` stays 2 (a key was added).

- **Distributions:** p50, p75, p90 and max of WMC, CBO and Ce over the logic classes and of the cyclomatic complexity over their methods, each percentile with a 95 % order-statistic interval, `lowN`, and the share of entities and of instructions above the limit. See [Distributions](#distributions).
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

- **[Framework Instantiated](#framework-instantiated):** how a framework creates a class (`services`, `spi-factory`, `bean`, `annotation:<Name>`), with a bundled annotation list and `--framework-annotations` for your own.
- **[Kind](#class-kinds):** Annotation, Interface, Enum, Record, FileFacade, Synthetic, Companion, Object, DataClass, Abstract or Class, from `kotlin.Metadata` and the bytecode.
- **[Generated Methods](#generated-methods):** counted per class and flagged per method, and no longer behavioural, so data classes and records reach Accessor Ratio 1.0.
- **Method columns:** Is Static, Has Body, Is Generated, Enclosing Method (links a lambda to its method) and First Line.
- **[ATFD Resolved](#atfd-resolved):** ATFD through interface and abstract accessors with plain implementations.
- **Data Class Share** per package, to tell data packages in the Zone of Pain apart.
- **Fix:** with `--merge-nested`, edges from classes without nested classes to merged nested classes were lost.

## 🆕 Changes in 0.6.1

`packages.csv` and the Packages sheet now include `Abstractness`, `Distance` and `Cycles`, and `classes.csv` and the Classes sheet include `Cycles`, as in the HTML report. `app-data.json` packages gain `abstractness` and `distance`. The new columns are appended at the end; all other columns and values are unchanged.

## 🆕 Changes in 0.6.0

0.6.0 adds new metrics and outputs. **All 0.5.0 metrics and their values are unchanged**, so 0.5.0 and 0.6.0 numbers are comparable. New columns are appended at the end of `classes.csv` and the Classes sheet. See the [CHANGELOG](CHANGELOG.md) for details.

- **Per-method export:** `methods.csv` and a "Methods" sheet in `metrics.xlsx`, one row per method, with switch cases, distinct called classes and a lambda flag as new method metrics.
- **[Method kinds](#method-kinds):** every method is a `CONSTRUCTOR`, `GETTER`, `SETTER`, `FACTORY`, `DELEGATE` or `OTHER`, from its bytecode shape, for Java and Kotlin. Per class: the count of each kind, plus the Accessor Ratio and Delegation Ratio.
- **[ATFD](#atfd):** Access To Foreign Data per method and per class, plus ATFD Classes, the third metric of the Lanza & Marinescu God Class rule (with WMC and TCC). The God Class violation itself is unchanged (`WMC > 50`).
- The HTML reports are unchanged.

## 🆕 Changes in 0.5.0

0.5.0 fixes 22 bugs found in a review of 0.4.1 ([details](JARLENS_ANALYSIS.md)). **Numbers from 0.4.x are not comparable with 0.5.0.** The most visible changes:

- More dependencies: method signatures, `throws`, generics, method references, annotations and class literals now create edges, so Ca/Ce/CBO/I and cycles change for most classes.
- Cycles are complete and deterministic (see [Cycles](#cycles)); 0.4.x listed an order-dependent subset with malformed paths.
- Package Ca/Ce/I are identical in every output format.
- Instruction count includes calls, field access and object creation; cyclomatic complexity no longer counts `finally`/`synchronized` handlers or switch gaps.
- Bridge, accessor and other compiler-generated methods are no longer counted in method counts, WMC and RFC; calls to inherited methods are kept.
- LCOM4 links methods that call each other; TCC is undefined without instance fields; static fields don't count for cohesion.
- `maxNestingDepth` is replaced by `loopCount` and `maxLoopNestingDepth`.
- CSV descriptions moved to `metrics-legend.csv`; the health score has no placeholder points.

## ⚙️ Metric Design Decisions

These decisions reflect deliberate tradeoffs — documented here so future changes are made with the same intent.

### Constructor Handling

**Public, non-synthetic constructors are counted as methods for size and API surface metrics.**

| Metric | Constructors included? | Rationale |
|--------|------------------------|-----------|
| `publicMethodCount` (NPM) | ✅ Yes | A public constructor is part of the class's public interface |
| `weightedMethodsPerClass` (WMC) | ✅ Yes | Constructor body is real, executable complexity |
| `totalInstructionCount` / `averageMethodComplexity` | ✅ Yes | Constructor instructions count as class size |
| `lackOfCohesionOfMethods4` (LCOM4) | ❌ No | Constructors assign all fields → would make every class look perfectly cohesive |
| `tightClassCohesion` (TCC) | ❌ No | Same reason as LCOM4 — cohesion should measure behavioral method relationships only |

**Which constructors are excluded entirely:**
- `isSynthetic = true` — Kotlin/Java compiler-generated constructors (e.g., serialization, delegation)
- Descriptor contains `DefaultConstructorMarker` — Kotlin default-parameter constructor overloads

### averageMethodComplexity (AMC)

Jarlens computes AMC as **average cyclomatic complexity across methods**, not as average instruction count (which is what ckjm's AMC measures per Bansiya & Davis 2002).

The cyclomatic complexity definition is more useful for the goal of identifying classes with consistently complex methods. If you need a size-based metric, use `totalInstructionCount / methodCount`.

### Scope: DIT, RFC, Ce, CBO

Jarlens only tracks classes and calls **within the analyzed JAR**. External dependencies (JDK, Kotlin stdlib, third-party libraries) are not part of the coupling graph.

| Metric | jarlens scope | ckjm scope |
|--------|--------------|------------|
| `depthOfInheritance` (DIT) | Walks superclass chain within the JAR only | Walks full JDK hierarchy — enums get DIT=2 (Object→Enum→Class), jarlens gives DIT=1 |
| `responseForClass` (RFC) | Methods in class + internal method calls only | Also counts all JDK calls |
| `efferentCoupling` (Ce) | Unique jar-internal classes this class depends on | Also counts JDK coupling |
| `couplingBetweenObjects` (CBO) | Union of Ca + Ce (jar-internal only) | ≈ Ce only (follows C&K original) |

This design keeps metrics focused on the architecture you control. If two jarlens numbers look lower than ckjm, the difference is almost always stdlib coupling.

