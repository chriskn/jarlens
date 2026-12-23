# Changelog

## 0.19.0 – Smaller cuts of the tangles

The back edges of tangles get fewer and `tangles` gets a column. Violations and health scores do not change.

- **Fewer dependencies to cut:** the back edges of a tangle no longer hold a dependency whose cut is not needed to break the cycles. `Back Edges`, `Back Edge Total` and `tangle-back-edges` change. Cutting all back edges still makes the tangle acyclic.
- **Size of the cuts:** `tangles` (CSV, Excel, JSON) has the new column `Back Edge Class Dependencies` (`backEdgeClassDependencies`), the class dependencies behind all back edges. The title of a package tangle in the HTML report shows it. `Members` moves by one column, which matters to readers that take columns by position.
- **More classes created by a framework:** `Framework Instantiated` also knows `@Inject` on constructors and methods, `@Inject` of Guice and `@PreDestroy`.

## 0.18.1 – Bug fixes of the metrics

Metric values change, no column or key does. Reports of 0.18.0 and 0.18.1 are therefore not comparable for the metrics named here.

- **Class files that are no classes:** multi-release variants under `META-INF/versions`, `module-info` and `package-info` are no longer analysed. For JARs that hold them, class and package counts, abstractness, distance and the averages over classes and packages change.
- **Merged classes (anonymous, local and, with `--merge-nested`, nested):** methods and fields of the same name are kept apart, calls of inherited methods are no longer lost, and a member class of a local or anonymous class keeps its dependencies on that class. This changes fan-in, fan-out, coupling factor, called classes, RFC, internal coupling, LCOM4, TCC, Ce, Ca, CBO, instability and the class tangles.
- **`switch` over an enum (Java):** the table class javac generates for it is no longer merged into the enclosing class. That class loses a `<clinit>` it never had in the source (CC, WMC, method count, LCOM4) and the dependencies on the switched enums (Ce, Ca, CBO, class tangles).
- **Inheritance with `--merge-nested`:** a superclass that is a nested class counts for DIT, and its subclasses count as children (NOC) of the class it is merged into.
- **Cohesion of records:** the generated `equals`, `hashCode` and `toString` count as reading the components, so records are no longer reported as incoherent.
- **Switch cases:** a `case` that shares the `default` branch is no longer counted for sparse values (CC, WMC, `Switch Cases`), as already for dense values.
- **Most complex methods:** a suppressed generated method no longer hides a method of the same signature from the list.

## 0.18.0 – Breaking naming changes and html improvements

Every output uses one name for one thing. Names, JSON keys, files, sheets, descriptions and the report agree, and a JSON key is always the camel-case form of the column name. Values do not change.

- **Breaking, default format:** the default of `--format` is `html` (was `csv,html`). A run without `--format` no longer writes the CSV files. Add `-f csv,html` for the old output.
- **Breaking, output folders and format name:** `csv`, `json` and `html` each write into a folder of the same name inside the output directory (`csv/`, `json/`, `html/`). The report folder `report/` is `html/`, so open `html/index.html`. `--format excel` is `--format xlsx`, and `metrics.xlsx` is still written straight into the output directory. An existing `html/` is cleared before it is written. A script that reads `packages.csv` or `report/index.html` from the output directory has to take the folder.
- **Breaking, renamed columns:** a renamed column renames its JSON key (`schemaVersion` of the tables is 2).

  | File (CSV, sheet, JSON) | Old column (key) | New column (key) |
  |---|---|---|
  | `packages` | `Internal` (`internal`) | `Internal Coupling` (`internalCoupling`) |
  | `packages` | `Cohesion` (`cohesion`) | `Relational Cohesion` (`relationalCohesion`) |
  | `packages`, `classes` | `Component` (`component`) | `Tangle` (`tangle`) |
  | `classes` | `Afferent Coupling`, `Efferent Coupling` (`afferentCoupling`, `efferentCoupling`) | `Ca`, `Ce` (`ca`, `ce`) |
  | `package-dependencies`, `class-dependencies`, `tangle-members`, `tangle-back-edges` | `Component` (`component`) | `Tangle` (`tangle`) |
  | `tangles` | `Paths` (`paths`) | `Cycles` (`cycles`) |
  | `tangles` | `ParentChildOnly`, `BackEdges`, `BackEdgeTotal` | `Parent Child Only`, `Back Edges`, `Back Edge Total` (the keys are the same) |
  | `violations` | `Cycle` (`cycle`) | `Tangle Hubs` (`tangleHubs`) |

- **Breaking, files and sheets:** `cycle-components`, `cycle-members` and `cycle-back-edges` are `tangles`, `tangle-members` and `tangle-back-edges` (CSV and JSON). The sheets are `Tangles`, `Tangle Members` and `Tangle Back Edges`. In JSON the array `components` is `tangles`, `members` is `tangleMembers` and `backEdges` is `tangleBackEdges`. `package-cycles.txt` and `class-cycles.txt` keep their names.
- **Breaking, violations:** `Metric` says `Tangle Size` (was `Component Size`) and `Avg CBO` (was `Average CBO`). `Title` is `<type>: <element>` with the type names of the report: `God class: X` (was `God class detected: X`), `Complex method: X` (was `High complexity method: X`), `Highly coupled class: X` (was `High coupling class: X`) and `Circular dependency: 3 packages` (was `Circular dependency between 3 packages`). `schemaVersion` of `violations.json` is 3.
- **Breaking, summary:** `schemaVersion` of `summary.json` is 4. The Judgment Inputs say tangle: `Package Components`, `Class Components`, `Largest Component`, `Largest Class Component`, `Parent Child Only`, `Nested Only Class Components` and `Package Component Percent` are `Package Tangles`, `Class Tangles`, `Largest Package Tangle`, `Largest Class Tangle`, `Package Parent Child Only Tangles`, `Nested Only Class Tangles` and `Package Tangle Percent Without Parent Child` (keys in camel case, for example `packageTangles`). `reviewCandidateCounts.broad` is `broadClasses`. `High Coupling Classes` is `Highly Coupled Classes` (`highlyCoupledClasses`, was `highCouplingClasses`) and has its row `Highly Coupled Classes After Filter`. In `summary.csv` and the sheet `Overview` the lists have their report titles (were `Top Methods`, `Dominant Method`, `Broad Classes`, `Cycle Hubs`, `Zone of Pain`, `Complex And Widely Used` and `Most Dependent`): `Most complex methods`, `Dominant method`, `Broad classes`, `Packages in most cycles`, `Zone of Pain`, `Complex and widely used` and `Packages with most dependencies`. `Review Candidate Counts` (`Dominant method`, `Broad classes`), `List Definitions` and `Suppressed In Top Lists` use the same titles. The JSON keys of the lists are unchanged.
- **Thresholds:** the six ids that said component or package cohesion say tangle: `packageComponentSize`, `packageParentChildComponent`, `classComponentWithinPackage`, `classComponentAcrossPackages`, `jarPackageComponentPercent` and `jarAvgPackageCohesion` are `packageTangleSize`, `packageParentChildTangle`, `classTangleWithinPackage`, `classTangleAcrossPackages`, `jarPackageTanglePercentWithoutParentChild` and `jarAvgRelationalCohesion`. A thresholds file with an old id is still read, with a warning on stderr, and a file that names the old and the new id stops the run. The new ids show in the legend data, the `Thresholds` section of the summary and the scoring data.
- **Report link:** the graph page takes a tangle by `?tangle=` (was `?cycle=`, still read).
- **Breaking, Excel:** the sheet `Summary` has the names of the model: `Avg Instructions`, `Max Instructions`, `Package Cycles`, `Package Tangle Percent`, `Public Classes Percent` and `Avg Relational Cohesion` (were `Avg Instructions Per Class`, `Max Instructions Per Class`, `Cycles`, `Package Tangle %`, `Public Classes %` and `Avg Package Cohesion`). The sheet `Health` has `Package Cycles` (was `Cycle Paths`).
- **Schema versions:** the table files and the report data are at 2, `summary.json` at 4 and `violations.json` at 3.
- **Descriptions:** the descriptions of the columns (`metrics-legend.csv`, the sheet `Legend`, the comments of the headers, the JSON legend) do not start with their own name, name no file or option and carry no fixed threshold. The report adds what the colours of a column mean from the thresholds of the run.
- **Scoring:** the bands read `otherwise` and `not defined` (was `else` and `undefined`), and the notes say what a share leaves out.
- **Settings:** every setting of the thresholds that is no metric limit has a title and a meaning in the legend data of the report.
- **Report:** the report takes every name from the model, shows a short name where the column is narrow (`Total Inst`, `CC`, `Params`) and has the full name in the tooltip. The help of every page is a list of short blocks, numbers, percents and rules are written one way, severity shows as Critical, High, Medium and Low, and the Legend names its settings. A click on the navigation no longer flickers: every page paints its navigation before its script has loaded. The navigation shows a simplified logo at 36 px.
- **Report, Tangles page:** the list of tangles and the selected tangle stand side by side, with a tab per level and the figures in the title. The dependencies to cut are one table of class dependencies with their type and weight, the members are folded at the end. A link to a tangle opens its tab and marks its row.

## 0.17.0 – Folder report

- **Breaking, HTML report:** `--format html` writes the folder `report/` and no longer the single file `report.html`. Open `report/index.html`. The report works offline and has the pages Summary, Scoring, Metrics, Graph, Tangles, Hotspots, Violations and Legend. An existing `report/` is cleared before it is written. A script or an archive that expects `report.html` has to take the folder.
- **Report pages:** the report is not part of the output contract. The Summary shows the key figures, the health scores and one bar of the hotspots. Hotspots lists every hotspot list in full, by package, class and method, and a click on a bar or a row marks a place and narrows the lists below. Scoring shows how each health score is made from its bands, with shares in percent. Tables sort, filter, pin columns, and go fullscreen.
- **Report graph:** a level shows packages and classes side by side, a package unfolds in place and a double-click zooms in on it. The side panel has search (regular expression or the capitals of a camel-case name), top share by Ca + Ce, focus depth, hide isolated, highlight of cycles and of the most coupled nodes, and the choice of layout. Class nodes show their kind (`<<class>>`, `<<interface>>`, `<<data class>>` and so on).
- **Report DSM, treemap and scatter plot:** the DSM is drawn on a canvas with zoom, an outline that opens and closes packages, layered or alphabetical order, colours by type or strength and tangle cells on request. The treemap shows classes by package or packages alone, with area and colour from a choice of metrics. The scatter plot has ready-made questions and a free choice of axes, size and colour, a log or linear scale per axis, a trend line and PNG export. All three open as full-window dialogs with an explanation behind "How to read".
- **Breaking for readers of `summary.json`:** `schemaVersion` is 3.
  - `--top` sets the length of every list of the summary (default 10). The threshold `reviewCandidates.rows` is removed, and a thresholds file that names it stops the run as an unknown part.
  - `Review Candidates` is replaced by the lists `Dominant Method` (`dominantMethod`) and `Broad Classes` (`broadClasses`). A class that meets both rules is in both. The field `type` and the type `dominant and broad` are gone, and `Review Candidate Counts` has `dominantMethod`, `broad` and `droppedAsFlatSwitch`.
  - `Largest Classes` (`largestClasses`) is removed.
  - The hotspot filter is now the flat switch filter. `reviewCandidates.hotspotMethodCc` and `hotspotMaxLocals` are now `topMethodCc` and `topMethodMaxLocals`. The old names are still read, with a warning on stderr, and a file that names both stops the run. The count `droppedByHotspotFilter` is `droppedAsFlatSwitch` (CSV and Excel: `Dropped As Flat Switch`).
- **Thresholds files:** the part `instabilityNode` is removed, and a file that names it stops the run as an unknown part.
- **Complex And Widely Used:** a new list in the summary (`complexAndWidelyUsed`) with classes by impact, WMC x (1 + Ca), weighted for a class in a class tangle. `summaryLists.complexAndWidelyUsedMinWmc` (0) and `summaryLists.complexAndWidelyUsedTangleFactor` (2) set the minimum WMC and the weight. An outer class with only its nested classes is no tangle and is not weighted.
- **More in the summary:** `Worst Severity by Type` (`worstSeverityByType`), `Root Package` in `provenance`, a `histogram` for each metric of the distributions (counts in the order of `distributions.bins`, the same 12 bins for every JAR), and the five `summaryLists.*` settings in the thresholds echo. "Raw and counted" is gone from the report summary.
- **New table columns:** `packages`, `classes` and `methods` have `Violations`, the number of violations at that place without the suppressed ones. `packages` and `classes` also have `Hotspot Count` and `Hotspot Lists`, the hotspot lists of the summary that hold the place. The new columns sit before `Component` (and `Source File` in `classes`), which move to the right, so a reader of CSV or Excel should take those by their header.
- **Method instability:** the column `Coupling` of `methods` is now `Instability` (`instability` in JSON). The value is unchanged. The threshold id `couplingFactor` stays.
- **Wording:** a cycle is one closed dependency path, a tangle is a group of packages or classes that reach each other. Descriptions, legend texts and the report say tangle where they said cycle component. Names of columns, files, sheets and JSON keys are unchanged.
- **Dependencies:** Gradle 9.9.3, Kotlin 2.5.0, Shadow 9.6.1, kotlinx-serialization 1.13.0, kaml 0.104.0, log4j 2.26.1, Kotest 6.2.7, mockk 1.14.13, and newer versions of the GitHub actions.

## 0.16.4 – Root package

The reports do not change.

- **Package:** the root package of the code is `com.github.chriskn.jarlens`, no longer `com.jarlens`. The `Main-Class` of the jar changes with it; `java -jar` is unaffected. The reports do not change.
- **Console:** the jar declares native access, so newer JDKs no longer print "restricted method" warnings to stderr on every run.
- **Legend text:** the description of `Low N` in the summary says "The limits are heuristic" instead of "Everything is in-sample on a small corpus". No value changes.

## 0.16.3 – Names

Internal renaming. The reports do not change.

- **Metric ids:** `methodAtfd`, `methodAtfdResolved`, `classCycleCount` and `pkgCycleCount` are now `atfdMethod`, `atfdResolvedMethod`, `cycleCountClass` and `cycleCountPkg`. None of them is in `default-thresholds.yaml` and no report names an id. A thresholds file that uses an old id is stopped with `unknown metric`.
- Classes that implement `Step` end in `Step`; objects that build stages end in `Stage` or `Stages`. The names of steps and stages in error messages are unchanged.

## 0.16.2 – Package structure

Internal restructuring into subpackages. The reports do not change.

## 0.16.1 – The writers read the registry

**Output unchanged.**

- **Compute once:** the class table, the HTML class and package tables and the graph JSON read their values from the metric registry instead of computing them again.
- **New thresholds section `summaryLists:`** (`zoneOfPainMinClasses: 5`, `mostDependentMinClasses: 3`, `topCriticalCount: 10`): three numbers that were constants in the code. The values are the same, and a thresholds file without the section behaves as before.

## 0.16.0 – Back edge total

**Additive column.** `cycle-components` (CSV, Excel, JSON) gets `BackEdgeTotal` / `backEdgeTotal`, the number of all back edges of a tangle, placed before `Members`. `BackEdges` and `cycle-back-edges` still list the first 10 per tangle, so a total above 10 shows that the list is cut.

## 0.15.2 – A pseudo class is not external

**Fix.** With `--merge-nested`, a dependency on a merged `$` pseudo class (`$Foo` for `$Foo$Intercepted$Definition`) was also listed in `external-dependencies` and `nodes` as a class outside the JAR. A class of the result is never external now.

## 0.15.1 – Synthetic methods as a file

**Additive.** New table `synthetic-methods` (`Package, Class, Method, Descriptor, Kind, Declaring Class`) as CSV, as the Excel sheet `Synthetic Methods` and as JSON. It lists the methods the compiler generated and the analysis does not count. `methods.csv` is unchanged.

## 0.15.0 – The graph as tables

**Additive.** Every new table is written as CSV, as an Excel sheet and as JSON, and described in `metrics-legend.csv` and the sheet `Legend`.

- **`class-dependencies`:** new last column `Weight`: the members of the `From` class (header, fields, methods including lambda bodies) that name the `To` class. A member counts once per target. Merged nested classes sum their weights.
- **`external-dependencies`:** `From, To, To Package, Type, Weight, JDK`: the classes outside the JAR that a class depends on. JDK classes are listed and marked, classes removed with `--exclude` are left out. Cycles, Ca and Ce still count only classes of the JAR.
- **`nodes`:** `Name, Level, Kind, Package, External`: one row per package, class and external class.
- **`cycle-members` and `cycle-back-edges`:** the members and the dependencies to cut first of every tangle as rows. The packed columns of `cycle-components` stay.
- **Excel:** every row sheet is streamed, so large JARs need less memory.

## 0.14.2 – `$`-names under `--merge-nested`

**Fix.** A class whose simple name starts with `$` (for example `$Foo$Definition`) is merged into `$Foo`, no longer into a pseudo class named `<package>.`.

## 0.14.1 – ASM 9.11.1

ASM is updated from 9.9.1 to 9.11.1, which reads newer class file versions. No metric or file changes. The warning for an unsupported class file version reads differently.

## 0.14.0 – Source File per class

**Additive.** New last column `Source File` in `classes.csv`, the Classes sheet, `classes.json` (`sourceFile`) and the HTML class table: the SourceFile attribute of the class (`Foo.kt`), empty if absent.

## 0.13.0 – html is a format

**Breaking for scripts.** `html` is a value of `--format`, and the option `--html` is removed (a run with it stops with a usage error). The default is `csv,html`, no longer `csv,json`. `json` and `excel` are written only when asked for.

## 0.12.0 – New default limits

**Breaking for anyone who compares violation counts.** No metric value, health score or review candidate changes; the violations do.

- **`weightedMethodsPerClass`:** acceptable up to 100 (was 50); red above 100, medium above 50; severity HIGH from 300, MEDIUM from 150.
- **`cyclomaticComplexity`:** acceptable up to 15 (was 10); red above 15, medium above 10; severity HIGH from 30, MEDIUM from 20.
- **`couplingBetweenObjects` and `lcom4`:** severity is always LOW (informational). The limits (10 and 2) stay.
- **`suppression.godClass.maxCbo`:** `<= -1`, so the rule `wmc-cbo` is off. A thresholds file can switch it back on (`"<= 15"`).
- **Framework annotations:** the Jackson 3 annotation `tools/jackson/databind/annotation/JsonDeserialize` is added.

## 0.11.1 – One way to write a number

**Output change in every format.** No metric, violation or score changes.

- **Excel:** every number is a real number cell with a format: counts and flags as whole numbers (`0`), ratios and averages rounded to three decimals (`0.000`). Columns now sort by value. `Value` and `Threshold` of the violations are numbers.
- **Undefined values:** an empty field in CSV, an empty cell in Excel (before: the text `N/A`), `null` in JSON, a dash (–) with a tooltip in HTML. `N/A` no longer appears in any report.
- **Three decimals:** CSV, Excel, HTML and JSON round a ratio half up to three decimals. JSON had the raw value before, and HTML one or two decimals in some columns.

## 0.11.0 – Distributions in the summary

**Additive.** New section `distributions` in the summary (`summary.json`, `summary.csv`, the sheet `Overview`) with percentiles, intervals and the share above the limit for WMC, CBO, Ce and the method complexity. See [Distributions](https://chriskn.github.io/jarlens/reports/summary/#distributions). `schemaVersion` of `summary.json` stays 2.

- **New thresholds section `distributions:`** with `logicKinds`, `methodExclude`, `minN` and `confidence`. The settings are echoed in `summary.thresholds`.
- **Legend:** every field of the block is described in `metrics-legend.csv` and the sheet `Legend`.
- **Fix:** a thresholds file that wrote the limit of `weightedMethodsPerClass`, `couplingBetweenObjects`, `cyclomaticComplexity`, `lcom4`, `instabilityPkg` or `avgCboPkg` with `<` (for example `"< 30"`) stopped the run with a `ClassCastException` in the violation detector. The detector now reads the number of any condition.

## 0.10.1 – Excel workbook: Cycle Paths and the Legend sheet

Only `metrics.xlsx` changes.

- **Fix:** the Health sheet column `Cycles Count` is `Cycle Paths`. It holds the number of paths of `package-cycles.txt`, next to a structural violation count of the components, which looked like a mismatch. The comments of the sheet follow the 0.10.0 meaning.
- **New sheet `Legend`** (last sheet): the description of every column of the sheets Packages, Classes, Methods, Violations, Package Dependencies, Class Dependencies, Cycle Components and Overview, as `metrics-legend.csv` has it.

## 0.10.0 – Cycle components, suppressed violations, component-based health and review candidates

Judgment by tangles and kinds. **Breaking:** `summary.json` and `violations.json` have `schemaVersion` 2. Cycle violations are per component, the coupling and design scores and the health violation counts change (scoring that reads them needs a new baseline), and the thresholds `packageCycleLength` and `classCycleLength` are removed. **Unchanged:** the values of `packages`, `classes` and `methods`, the cycle files, `report.html`, and the dependency files apart from their appended columns.

### Cycle components
- **New `cycle-components.csv/.json` and sheet `Cycle Components`:** one row per strongly connected component of two or more packages or classes (`ID, Level, Size, Paths, ParentChildOnly, Hubs, BackEdges, Members`). See [Graph and cycle files](https://chriskn.github.io/jarlens/reports/graph/#cycle-components).
- **Appended columns:** `Component` in `packages` and `classes`; `Component` and `Cyclic` in `package-dependencies` and `class-dependencies`. Six new judgment inputs in the summary (`packageComponents`, `classComponents`, `largestComponent`, `parentChildOnly`, `largestClassComponent`, `nestedOnlyClassComponents`).
- An Excel cell holds at most 32,767 characters; longer text cells are cut after the last whole entry with a marker. The CSV and JSON files keep all of it.

### Suppressed violations
- **A violation that is expected for the kind of class stays in `violations.*` with a reason:** new columns `Suppressed` (`kind:<Kind>`, `rule:wmc-cbo`, `rule:entity-accessors`, `generated-method`, `leaf-package`; empty for a finding, `null` in JSON) and `Framework Instantiated`. See [Suppressed violations](https://chriskn.github.io/jarlens/reports/violations/#suppressed-violations).
- **Summary:** `godClasses`, `lowCohesionClasses` and `complexMethods` of the judgment inputs are objects `{raw, afterFilter}` (two rows in `summary.csv`, the second named `... After Filter`). `highCouplingClasses` is new. `raw` counts every violation; `afterFilter` leaves out the suppressed ones.
- `largestClasses` and `topMethods` skip a suppressed class or method; the new section `suppressedInTopLists` counts what they passed over.
- **The rules are thresholds:** the `suppression:` section of `default-thresholds.yaml`, changeable with `--thresholds`.

### Violations and health follow components
- **One `CIRCULAR_DEPENDENCY` violation per cycle component** instead of one per path, on both levels. `ID` is the component id (`PKGSCC_nnn`, `CLSSCC_nnn`), `Value` the size, `Cycle` the hubs. The paths stay in `package-cycles.txt` and `class-cycles.txt`. Class tangles are new violations.
- **Severity:** a package tangle is CRITICAL from 3 packages, HIGH for 2, MEDIUM for a package with its direct sub-packages. A class tangle is MEDIUM within one package, HIGH from 3 classes across packages, never CRITICAL. An outer class with only its nested classes has no violation. New thresholds `packageComponentSize`, `packageParentChildComponent`, `classComponentWithinPackage` and `classComponentAcrossPackages`; removed: `packageCycleLength` and `classCycleLength`.
- **Coupling score:** the 20 cycle points now come from the share of the classes in class tangles (threshold `jarClassTanglePercent`), reported as `Class Tangle Percent`. They came from the number of cycle paths before, which was 0 for almost every JAR. `jarCycles` has no points any more.
- **Design score:** the 40 package-tangle points now come from the share of the packages in package components (threshold `jarPackageComponentPercent`), reported as `Package Component Percent`. `jarPackageTanglePercent` has no points any more but is still reported. See [Health score](https://chriskn.github.io/jarlens/metrics/health-score/).
- **Health violation counts are after the filter:** `godClasses`, `lowCohesionClasses`, `complexMethods` and `unstablePackages` of the health scores leave out suppressed violations. The structural violation count is the number of cycle components; `packageCycles` of the summary is still the number of paths.

### Top lists and review candidates
- **Top methods are objects:** `topMethods` of `summary.json` has the fields `class`, `name`, `descriptor`, `firstLine`, `kind`, `cyclomaticComplexity`, `instructions` and `declaringClass` instead of one string. `summary.csv` keeps the string as the subject and adds the fields as rows.
- **New review candidates** (`reviewCandidates`, section `Review Candidates`) and the section `Review Candidate Counts`. The rules are the new `reviewCandidates:` section of the thresholds. See [Complex classes](https://chriskn.github.io/jarlens/reports/summary/#complex-classes).
- **New list definitions** (`listDefinitions`, section `List Definitions`): the order and the filter of every top list, with the values of the thresholds of the run.
- The values of the `suppression:` and `reviewCandidates:` sections appear in `summary.provenance.thresholds`.

## 0.9.1 – Dependencies, cycle paths and package lists

No metric value changes.

- **New `package-dependencies.csv/.json`, sheet `Package Dependencies`:** one row per pair of packages (`From, To, Classes`). 0.9.0 had dropped these edges.
- **New `class-dependencies.csv/.json`, sheet `Class Dependencies`:** one row per pair of classes with the strongest dependency type (`From, To, Type`). With `--merge-nested` the edges follow the merge.
- **A cycle violation carries its cycle:** `violations.csv`, the sheet `Violations` and `violations.json` end with a `Cycle` column (the closed path joined with ` -> `; an array in JSON, empty or `null` for other violations).
- **The summary's `Worst Packages` list is replaced** by three lists named for their cause:
  - `Cycle Hubs`: packages in cycles, the most cycles first.
  - `Zone of Pain`: stable, concrete packages by distance weighted by Ca, without packages of fewer than 5 classes, data packages (Data Class Share 0.5 or more), undefined instability and packages nobody uses.
  - `Most Dependent`: packages of 3 classes or more by Ce, with the cycle count beside it.
- `metrics-legend.csv` describes the new files.

## 0.9.0 – New report formats

The reports and the command line change. **No metric value changes.**

### Command line
- **New:** `--format csv,excel,json` (default `csv,json`), `--html` (adds `report.html`) and `--top <n>` (entries per top list of the summary, 1 to 100, default 10; a value outside the range stops the run).
- **Removed:** `--for`, `-f human|app|llm`, `--for-all` and `--server`. `-f` now means `--format`. An unknown format is an error that names it.
- The run prints the statistics and then the list of the files it wrote.

### New files
- **`summary.csv`, `summary.json`, sheet `Overview`:** the judgment that was only in the LLM report, with the counts as numbers: provenance (JAR, JarLens version, analysis date, options, thresholds, excluded and skipped classes, warnings), size, the health scores and the counts behind them, violation counts by type and severity, class counts by kind, and the top `--top` methods, classes and packages.
- **`violations.csv`, `violations.json`, sheet `Violations`:** one row per violation (`ID, Type, Severity, Category, Package, Class, Method, Descriptor, Declaring Class, Class Kind, Metric, Value, Threshold, Unit, Title`).
- **`packages.json`, `classes.json`, `methods.json`:** every column of the CSV files, one object per line, numbers as numbers, an undefined value as `null`.
- Every JSON file has a `schemaVersion` (1).

### Removed
- `app-data.json`, `analysis.json` (the LLM report) and the `--server` report (`index.html`, `data/*.json`). Their content is in the new files. The per-violation texts (description, impact, suggestion) are not written any more.

## 0.8.1 – Report writers

Internal clean-up of the report writers. The output does not change.

## 0.8.0 – Thresholds

- **New `--thresholds <file>`:** a YAML file that overrides the thresholds per metric and per part (colors, acceptable, severity, health points, classification). Everything else keeps its default. An invalid file stops the run with a clear message before any report is written. The defaults are bundled as `default-thresholds.yaml`.
- **Aligned default colors** (`report.html` and the server report only; no value changes): LCOM4 is red above 2 (was above 3), CBO above 10 (was above 9) and instability above 0.8 (was above 0.7), also for the DSM and graph node colors.
- The analysis is rebuilt as a pipeline of stages and steps; colors, violations, severities, health points and grades read the thresholds. The output does not otherwise change.

## 0.7.1 – Fixes

No metric value changes.

- **HTML class Cycles column and server report class cycles.** `report.html` and the server report searched for class cycles with a depth-first search that finds only some of them. Both now use the class cycles of the analysis, like `classes.csv`, `class-cycles.txt` and the Excel sheets. The tooltips of the Cycles column change with the counts.
- **TCC color in `report.html`.** TCC from 0.2 to below 0.5 was green; it is orange now. TCC below 0.2 stays red, and from 0.5 up green.
- **Method violations in `analysis.json` landed on the wrong methods.** A method report listed the violations of every method with the same name (other overloads, methods of merged anonymous or nested classes). A method violation now names its method exactly with `location.descriptor` and `location.declaringClass`, both `null` for package and class violations. Violation counts, the catalog and the health scores do not change.
- **Excel Health sheet comments** name what the scores and sums add. The descriptions of a "Utilization Health" that no sheet has are gone.
- **New column `Declaring Class`** in `methods.csv` and the Methods sheet, after `First Line`: the class the method was compiled into, which is the class itself, or the anonymous class (always merged into its host) or nested class (with `--merge-nested`) it comes from. In `app-data.json` and the server report, the method field `declaringClass` has that meaning too. `analysis.json` methods gain `declaringClass`.
- `CrossFormatConsistencyTest` checks that every metric shown in several formats has the same value in all of them.

## 0.7.0 – Class facts

Facts about classes that metrics alone cannot show: how a framework creates a class, what kind of class it is, which methods the compiler generated, data reached through interfaces, and the share of data classes per package. 0.6 and 0.7.0 numbers are comparable, except the Accessor Ratio and Delegation Ratio of data classes, records and enums (generated methods are no longer behavioural) and the output of `--merge-nested` (see Fixes).

### Output changes
- **`classes.csv` and the Classes sheet:** `Framework Instantiated`, `Kind`, `Generated Methods`, `ATFD Resolved` and `ATFD Classes Resolved` are appended after `Cycles`. The `Type` column is unchanged.
- **`methods.csv` and the Methods sheet:** `ATFD Resolved`, `Is Static`, `Has Body`, `Is Generated`, `Enclosing Method` and `First Line` are appended after `ATFD`.
- **`packages.csv` and the Packages sheet:** `Data Class Share` is appended after `Cycles`.
- **`app-data.json` and `analysis.json`** carry the same fields. Violations of a class or method gain `location.classKind`.
- **HTML reports:** the class table has a `Kind` column, and the class name shows the framework reasons as a tooltip.
- **`metrics-legend.csv`** and the Excel header comments describe every new column.
- **CLI:** `--framework-annotations <file>` adds annotations to the bundled list.

### New metrics
See [How JarLens reads bytecode](https://chriskn.github.io/jarlens/bytecode/) for the rules.

- **Framework Instantiated** per class: how a framework creates it (`services`, `spi-factory`, `bean`, `annotation:<Name>`).
- **Kind** per class.
- **Generated Methods** per class and **Is Generated** per method.
- **Method columns:** `Is Static`; `Has Body`; `Enclosing Method` (for a lambda body, the method that creates it); `First Line`. The parser now reads debug information; no metric changes.
- **ATFD Resolved** per class and method and **ATFD Classes Resolved** per class: ATFD plus the data reached through interface or abstract accessors whose implementations are all plain getters or setters. `ATFD` is unchanged.
- **Data Class Share** per package.

### Fixes
- **`--merge-nested` lost edges to merged nested classes.** A class without nested classes of its own kept references to nested classes of other classes. After the merge those no longer existed, so the dependency was dropped. Now every reference follows the merge. Ce, Ca, CBO, instability, RFC, cycles and ATFD Classes change under `--merge-nested`; the output without it is unchanged.

### Known limitations
- Classes registered in code (Spring default strategies, Ktor `install(...)`, class names in configuration) are not detected as framework instantiated.
- Java DTOs with fluent setters or hand-written `equals`, `hashCode` and `toString` stay below Accessor Ratio 0.5.
- A hand-written `equals`, `hashCode` or `toString` of a data class or record counts as generated. Kotlin enum `getEntries()` does not.
- Kotlin helpers named like lambdas but not created by `invokedynamic` have no `Enclosing Method`.
- `First Line` is empty for code the Kotlin compiler emits without line numbers.
- ATFD Resolved follows only accessors whose implementations are all plain.

## 0.6.1 – Main Sequence and Cycles in CSV and Excel

All 0.6.0 values are unchanged. The CSV, Excel and JSON outputs now contain the package and class columns that only the HTML report showed.

- **`packages.csv` and the Packages sheet:** `Abstractness`, `Distance` and `Cycles` are appended after `Instability`.
- **`classes.csv` and the Classes sheet:** `Cycles`, the number of class cycles the class is part of, is appended after `ATFD Classes`.
- **`app-data.json`:** packages gain `abstractness` and `distance` (`null` when instability is undefined).

## 0.6.0 – Method kinds and ATFD

New metrics for role and God Class analysis. All 0.5.0 values are unchanged, and the HTML reports are unchanged.

### Output changes
- **New file `methods.csv` and sheet Methods in `metrics.xlsx`:** one row per method (package, class, method, descriptor, visibility, lambda flag, kind, CC, instructions, loops, max loop nesting, switch cases, max stack, max locals, parameters, fan-in, fan-out, coupling, distinct called classes and ATFD). The sheet has numeric cells, an autofilter and a frozen header row. Synthetic methods are not listed; lambda bodies are, with `Is Lambda` set.
- **`classes.csv` and the Classes sheet:** nine columns are appended after `NOC`: `Constructors`, `Getters`, `Setters`, `Factories`, `Delegates`, `Accessor Ratio`, `Delegation Ratio`, `ATFD` and `ATFD Classes`.
- **`app-data.json` and `analysis.json`:** methods gain `declaringClass`, `isLambda`, `kind`, `switchCaseCount`, `distinctCalledClasses` and `atfd`; classes gain the nine new fields.
- **`metrics-legend.csv`** describes every new column.

### New metrics
- **Per method:** `Switch Cases`, `Distinct Called Classes`, `Is Lambda`, `Kind` and `ATFD`.
- **Method kinds:** every method is classified from its bytecode shape as `CONSTRUCTOR`, `GETTER`, `SETTER`, `FACTORY`, `DELEGATE` or `OTHER`, alike for Java and Kotlin. See [Method kinds](https://chriskn.github.io/jarlens/bytecode/#method-kinds).
- **Per class, from the kinds:** `Constructors`, `Getters`, `Setters`, `Factories` and `Delegates`, and `Accessor Ratio` and `Delegation Ratio` over behavioural methods. Both ratios are `N/A` (`null` in JSON) for a class without behavioural methods.
- **ATFD** (Access To Foreign Data, Lanza & Marinescu) per class and method, and `ATFD Classes` per class. See [ATFD](https://chriskn.github.io/jarlens/metrics/methods/#atfd).

### Fixes
- The `Coupling` description said "Fan-In + Fan-Out". It is Fan-Out / (Fan-In + Fan-Out).
- **CBO** is documented as the union of Ca and Ce everywhere (CSV legend, Excel and HTML tooltips). The calculation and thresholds are unchanged. The outgoing-only count is the `Ce` column.

### Known limitations
- ATFD counts only plain getters and setters, not getters with logic, custom Kotlin getters, `by lazy` properties or accessors called through an interface or an abstract method.
- Kotlin extension functions in a file facade (`*Kt`) read their receiver's properties, which counts as foreign data.
- Field accesses in Kotlin `$default` stubs and default-argument constructors are not counted, like their complexity.
- Delegation depends on the JAR boundary: a library that wraps its own types heavily shows higher delegation ratios.

## 0.5.0 – Correct numbers

0.4.1 and 0.5.0 numbers are **not comparable**. Expect lower WMC, LCOM4 and violation counts, higher instruction counts, and a lower health score.

### Breaking output changes
- `packages.csv` and `classes.csv` contain only the header and data rows. Column descriptions moved to the new `metrics-legend.csv`.
- Method nesting depth is replaced by `loopCount` and `maxLoopNestingDepth` in `app-data.json` and `analysis.json`.
- TCC is `N/A` (CSV, Excel, HTML) or `null` (JSON) for classes without instance fields or with fewer than 2 methods.
- Cognitive complexity was removed. Max Stack and Max Locals were added to all formats and to the HTML report.

### Metric fixes
- **Instructions:** invoke, field, type and invokedynamic instructions are now counted.
- **Synthetic methods:** bridge methods, accessors, `$default` stubs and enum `$values` are excluded. Lambda bodies are still counted.
- **Cyclomatic complexity:** `finally`, `synchronized` and multi-catch no longer inflate it, and a switch counts only real cases. A switch on `String` is still counted twice (known limitation).
- **LCOM4:** methods that call each other are linked, and only instance fields count.
- **Inherited calls:** calls to inherited methods and interface defaults are attributed to the declaring type, so fan-in, fan-out and RFC are fuller.
- **Package Ca/Ce:** only cross-package dependencies are counted, and `app-data.json`, the `--server` report and the tooltips agree with the CSV.
- **Dependencies:** signature, generic, method-reference and annotation types are recorded. The hard-coded `java/`, `kotlin/` filter is gone, so JARs that live in those namespaces are analysed. Field access is no longer recorded as a method call.
- **Cycles:** detection uses strongly connected components and reports the shortest cycle per cyclic edge. Paths are closed correctly (no more `a -> z -> z`), and the cycle length counts distinct nodes. Class cycle membership is filled in `app-data.json`.
- **Anonymous and local classes** merge into their nearest enclosing named class. Named nested classes keep their own edges without `--merge-nested`.
- **Exclusions:** `--exclude-*` globs match literally, so patterns like `Foo[Impl` no longer crash, and exclusion runs before the nested merge.
- **Health score:** design quality is computed from real data, so it can now be low; violations are no longer double-counted in the totals; an unreachable cohesion scoring branch is fixed.
- The HTML report's cycle columns are indexed by node, which speeds it up.
