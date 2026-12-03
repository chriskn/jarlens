# Changelog

## 0.16.3 – Clean build, names

**Refactoring, no change of the output.** The reports are not changed; checked by the test suite and the cross-format tests. The byte-for-byte comparison of the old and the new jar was run on an intermediate state of this release (JarLens and checkstyle, with and without `--merge-nested`, `csv,excel,json,html`: zero differences), not on the final one, because the later commits only rename.

- **Names:** classes that implement `Step` end in `Step` (`ReadJarStep`, `ParseClassesStep`), the objects that build stages in `Stage` or `Stages` (`MetricsStage`, `ResolveAndFilterStages`). The Shape stage is called `FilterAndMerge` and its result `ANALYSED_CLASSES`. The names of steps and stages in errors are unchanged.
- **Metric ids:** `methodAtfd`, `methodAtfdResolved`, `classCycleCount` and `pkgCycleCount` are now `atfdMethod`, `atfdResolvedMethod`, `cycleCountClass` and `cycleCountPkg`. None of them is in `default-thresholds.yaml` and no report names an id; a thresholds file of your own that uses one of the old ids is stopped with `unknown metric`.
- **Build:** `detekt.yml` is `config/detekt.yml`; PIT (mutation testing) is removed; compile and test compile without warnings.
- **Coverage gate:** every package except the root has at least 80 % of its instructions covered (JaCoCo rule per package); the task `verifyPackageCoverage` and `.jacoco-baseline.properties` are gone. The bundle gates are unchanged.
- **Code:** `ViolationDetector` builds the coupling violations in two functions, `JarReader` reads the entries in its own function, named arguments in the health score and cycle component calls; KDoc for the method kind rules, `ShapeInsn` and the `HealthScores` fields; the table row objects are in `export.table.row`.

## 0.16.2 – Package structure

**Refactoring, no change of the output.** Every file, the stdout, the stderr, the exit codes and the XML parts of the xlsx are identical to 0.16.1 (compared on JarLens itself, spring-webmvc, exposed-core, kafka-clients, keycloak-services, ktor-server-core-jvm, checkstyle and hibernate-core, each with `csv,excel,json,html`, with and without `--merge-nested`, and for `--help`, `--version` and the error cases). Run time and live heap of hibernate-core with `-Xmx1200m` are the same (68 to 73 s for both jars, three alternating runs each; live set about 690 MB at the end).

- **Internal:** subpackages for `model` (`code`, `metrics`, `jar`, `structure`, `findings`, `thresholds`, `graph`), `parser` (`asm`, `resolve`), `analysis` (the former `analyzer`: `graph`, `structure`, `metrics`, `components`, `judgment`, `summary`, `thresholds`, `run`) and `export` (`table.csv`, `table.excel`, `html.graph`, `html.dsm`).
- `PackageAnalyzer` is split into `JarAnalyzer`, `AnalysisPipeline` and `Judgment`; `ModelAndStructure` into `GraphStages` and `StructureStages`.
- Dependency versions are variables at the top of `build.gradle.kts`; the version catalog is gone.
- ArchUnit: rule 1 names `AnalysisResult` as the one class of `analysis` that `export` may read.

## 0.16.1 – The writers read the registry

**Refactoring, no change of the output.** Every file, the stdout, the stderr, the exit codes and the XML parts of the xlsx are identical to 0.16.0 (compared on JarLens itself, spring-webmvc, exposed-core, kafka-clients, keycloak-services, ktor-server-core-jvm, checkstyle and hibernate-core, each with `csv,excel,json,html`, with and without `--merge-nested`).

- **Compute once:** the class table, the HTML class and package tables and the graph JSON read the method counts, the package WMC, LCOM4, method CC and instruction values from the registry instead of computing them again; the violation detector reads Avg CBO and its severity (`avgCboPkg`) from the registry and the thresholds.
- **New thresholds section `summaryLists:`** (`zoneOfPainMinClasses: 5`, `mostDependentMinClasses: 3`, `topCriticalCount: 10`): the three numbers were constants in the code. The values are the same; a thresholds file without the section behaves as before. The summary's echo of the thresholds does not list them.
- **Tests:** ArchUnit rule 2b (a package cycle at any level must be a parent with its direct children), a test for the limited graph of the HTML report.
- Unused parameters of the HTML writer and `DsmClusterer` removed.

## 0.16.0 – Back edge total

**Output contract (additive column).** `cycle-components` (CSV, Excel, JSON) gets `BackEdgeTotal` / `backEdgeTotal`, the number of all back edges of a tangle, placed before `Members` (which stays last). `BackEdges` and `cycle-back-edges` still list the first 10 per tangle, so a total above 10 shows that the list is cut. Measured before on the corpus: 39 tangles had more than 10 back edges, among them the largest class tangle of every JAR (checkstyle 2,391; hibernate-core 2,741 on classes and 1,154 on packages). The back edges, their order and the metrics do not change.

## 0.15.2 – A pseudo class is not external

**Fix, no change of the output contract.** With `--merge-nested`, a dependency on a merged `$` pseudo class (`$Foo` for `$Foo$Intercepted$Definition`) was also listed in `external-dependencies` and `nodes` as a class outside the JAR, so the name was both a class and external. A class of the result is never external now. Found on kuvasz 4.9.0 (Micronaut).

## 0.15.1 – Synthetic methods as a file

**Output contract (additive).** No metric, violation or score changes; `methods.csv` is as before.

- **`synthetic-methods`:** `Package, Class, Method, Descriptor, Kind, Declaring Class`, as CSV, as the Excel sheet `Synthetic Methods` and as JSON, described in `metrics-legend.csv` and the sheet `Legend`. It lists the methods the compiler generated and the analysis does not count.

## 0.15.0 – The graph as tables

**Output contract (additive).** No metric, violation or score changes. Every new table is written as CSV, as an Excel sheet and as JSON, and described in `metrics-legend.csv` and the sheet `Legend`.

- **`class-dependencies`:** new last column `Weight`: the members of the `From` class (header, fields, methods including lambda bodies) that name the `To` class; a member counts once per target. Merged nested classes sum their weights.
- **`external-dependencies`:** `From, To, To Package, Type, Weight, JDK`: the classes outside the JAR a class depends on; JDK classes are listed and marked, `--exclude` classes are left out. Cycles, Ca and Ce still count only classes of the JAR.
- **`nodes`:** `Name, Level, Kind, Package, External`: one row per package, class and external class; metrics join by `Name`.
- **`cycle-members` and `cycle-back-edges`:** `Component, Member` and `Component, From, To, Count`: the members and the dependencies to cut first of every tangle as rows. The packed columns of `cycle-components` stay.
- **Excel memory:** every row sheet is streamed, not only `Methods`, and its rows are built when it is written. hibernate-core with `--format csv,excel,json,html` runs under `-Xmx1200m` (about 49 s) although the new sheets are added; without it, the new sheets made the Excel export run out of memory at 1200 MB. The workbook holds the same cells; only the XML differs (`&gt;` escaped, `bestFit` missing on the column widths).
- **Checked:** `.planning/phases/22-corpus-wishes/verify_graph_files.py` on spring-webmvc, kafka-clients, keycloak-services, ktor-server-core-jvm, exposed-core, checkstyle, hibernate-core and JarLens: every invariant holds; two runs give identical files.

## 0.14.2 – `$`-names under `--merge-nested`

- **Fix:** a class whose simple name starts with `$` (Micronaut `$Foo$Definition`, shaded runtimes) is merged into `$Foo`, no longer into a pseudo class named `<package>.`. The parent is the name cut at the first `$` after the first character of the simple name (`NestNames`); `ClassMerger`, the graph's host lookup, the foreign-data resolver and the exclusion by parent use the same rule. A JAR without such names gives the same output as 0.14.1.

## 0.14.1 – ASM 9.11.1

- **Dependency:** ASM 9.9.1 → 9.11.1. No metric value or file changes. Only the warning for a class file of an unsupported version reads differently (ASM's wording: `Unsupported class file version 32639.0`).

## 0.14.0 – Source File per class

- **Output contract (additive):** new last column `Source File` in `classes.csv`, the Classes sheet, `classes.json` (`sourceFile`) and the HTML class table: the SourceFile attribute of the class (`Foo.kt`), empty if absent. Joins a class with its source file (Package + Source File). No other value changes.

## 0.13.0 – html is a format

**Breaking for scripts.**

- **CLI (output contract):** `html` is a value of `--format`; the option `--html` is removed (a run with it stops with a usage error). The default is `csv,html`, no longer `csv,json`: `json` and `excel` are written only when asked for (`--format csv,json,html` gives the old files and the report).

## 0.12.0 – Limits from the reviewed projects

**Breaking for anyone who compares violation counts.** The default limits follow the evidence of the Iterations 27 to 29 (232 classes of 17 projects, judged by a developer who saw only the source; `owner-proposal-v2.yaml`). No metric value, health score or review candidate changes; the violations do.

- **`weightedMethodsPerClass`:** acceptable up to 100 (was 50); red above 100, medium above 50; severity HIGH from 300, MEDIUM from 150.
- **`cyclomaticComplexity`:** acceptable up to 15 (was 10); red above 15, medium above 10; severity HIGH from 30, MEDIUM from 20.
- **`couplingBetweenObjects` and `lcom4`:** severity is always LOW (informational); the limits (10 and 2) stay. Neither separated the judged classes better than the base rate.
- **`suppression.godClass.maxCbo`:** `<= -1`, so the rule `wmc-cbo` is off. With the limit at 100 the classes it hid were as often a real concern as the visible ones. A thresholds file can switch it back on (`"<= 15"`).
- **Framework annotations:** the Jackson 3 line `tools/jackson/databind/annotation/JsonDeserialize` (the Jackson 2 line was there already).

## 0.11.1 – One way to write a number

Fix release. **Output change in every format**, no metric, violation or score changes. The reports write numbers and undefined values the same way:

- **Excel:** every number is a real number cell with a format: counts and flags of the sheets Summary, Health, Packages, Classes, Methods, Violations, Overview and the others as whole numbers (`0`), ratios and averages rounded to three decimals (`0.000`). Before, Summary and Health held text only, Packages and Classes held ratios as text, and some counts had no cell style, so the autofilter sorted them as text. Violations: `Value` and `Threshold` are numbers.
- **Undefined values:** empty field in CSV, empty cell in Excel (before: the text `N/A`), `null` in JSON (unchanged), a dash (–) with a tooltip in HTML (before: `N/A`). `N/A` no longer appears in any report, also not in the Coupling column of `methods.csv`.
- **Three decimals:** CSV, Excel, HTML and JSON round a ratio half up to three decimals. JSON had the raw value (`0.3333333333`, now `0.333`), HTML had one or two decimals in some columns (now three; counts stay whole numbers).

## 0.11.0 – Distributions in the summary

Feature release: one new section in the summary. Every other file is byte-identical to 0.10.1 on 9 JARs (the 8 of Iteration 16, with ckjm_ext, and JarLens itself); the three files that change only gain rows. `summary.json` keeps `schemaVersion` 2 (an added key).

- **New: `summary.distributions`** (the section `Distributions` of `summary.csv` and of the sheet `Overview`). Over the logic classes (`Class`, `Object`, `FileFacade`, `Abstract`): `wmc`, `cbo` and `ce`; over their methods without lambdas, generated, accessor and bodiless methods (constructors stay in): `cc`. Each metric has `n`, `lowN`, p50 (not for `cc`), p75, p90 and `max`; each percentile has its value (type 7 interpolation), a distribution-free interval at the confidence level (`lo`, `hi`) and the flags `loOpen` and `hiOpen` for a sample that cannot bound it. With a limit (the `acceptable` range of `weightedMethodsPerClass`, `couplingBetweenObjects` and `cyclomaticComplexity`): `limit`, `shareAbove` (percent of the entities) and `instructionShareAbove` (percent of the instructions). `population` states the counts and `methodRule`, the rule as applied. An empty population gives `n` 0 and null statistics, never an error. No mean, ranking, score or size adjustment.
- **New thresholds section `distributions:`:** `logicKinds`, `methodExclude` (`lambda`, `generated`, `bodiless`, `constructor`, `getter`, `setter`, `factory`, `delegate`), `minN` (30) and `confidence` (0.95); `--thresholds` can change each part, an invalid value stops the run before any report is written. The four settings are echoed in `summary.thresholds`.
- **Legend:** every field of the block is described in `metrics-legend.csv` and the sheet `Legend`.
- **Verified** by `verify_distributions.py` (`.planning/phases/21-distributions/`), an independent recomputation from `classes.csv`, `methods.csv` and the thresholds: 9 JARs with the defaults and two other settings agree (counts, limits, order statistics and flags exact, percentiles within 0.05).
- **Caveat:** all numbers and defaults come from 22 services and are in-sample; `minN` 30 is a convenience, not a statistical limit; the p90 interval often reaches the sample maximum on small JARs (`hiOpen`); intervals at another `confidence` are not comparable with those at 0.95.
- **Fixed:** a thresholds file that writes the limit of `weightedMethodsPerClass`, `couplingBetweenObjects`, `cyclomaticComplexity`, `lcom4`, `instabilityPkg` or `avgCboPkg` with `<` (for example `"< 30"`) stopped the run with a `ClassCastException` in the violation detector (since 0.10.0, when the violation texts began to read the limit from the thresholds). The detector now reads the number of any condition; the violation names it as written (`< 30` names 30).


## 0.10.1 – Excel workbook: Cycle Paths and the Legend sheet

Fix release: no metric, violation, score or file other than `metrics.xlsx` changes.

- **Fixed: the Health sheet column `Cycles Count` is `Cycle Paths`.** It held the number of paths of `package-cycles.txt` (496 on keycloak-services) next to a structural violation count of the components (19), which looked like a mismatch. The comment now says it is the path count for information and that the structural violations count the components. The other comments of the sheet follow the 0.10.0 meaning: the coupling and design scores (class tangles, package components) and the counts after the filter (God classes, low cohesion classes, complex methods, unstable packages, total violations).
- **New: the sheet `Legend`** (last sheet) describes every column of the sheets Packages, Classes, Methods, Violations, Package Dependencies, Class Dependencies, Cycle Components and Overview, with the sheet name, the column and the description: the same rows as `metrics-legend.csv`, from one shared definition.

## 0.10.0 – Cycle components, suppressed violations, component-based health and review candidates

Phase 20: judgement by tangles and kinds. **Breaking:** `summary.json` and `violations.json` have `schemaVersion` 2; cycle violations are per component, the coupling and design scores and the health violation counts change (scoring that reads them needs a re-baseline); thresholds `packageCycleLength` and `classCycleLength` are removed. **Unchanged:** `packages`, `classes` and `methods` values (CSV and JSON), the cycle files, the dependency files apart from their appended columns, and `report.html`. Every limit is in-sample.

### Cycle components (20-01)
- **New `cycle-components.csv/.json`, sheet `Cycle Components`:** one row per strongly connected component of two or more packages or classes (`ID, Level, Size, Paths, ParentChildOnly, Hubs, BackEdges, Members`). keycloak-services: 496 package cycles are two components of 113 and 2 packages; hibernate-core: 5,218 are one of 360. Hubs are the members in most cycles; back edges are the dependencies to cut first (a greedy feedback arc set; those against the instability direction first). `ParentChildOnly`: a package with its direct sub-packages and no dependency between two children, or an outer class with its nested classes.
- **Appended columns:** `Component` in `packages` and `classes`; `Component` and `Cyclic` in `package-dependencies` and `class-dependencies`. Six new judgment inputs in the summary (`packageComponents`, `classComponents`, `largestComponent`, `parentChildOnly`, `largestClassComponent`, `nestedOnlyClassComponents`).
- A member class of an anonymous class (`Outer$1$Member`) now nests in its host in the code graph (no output change). An Excel cell holds at most 32,767 characters: longer text cells are cut after the last whole entry with a marker (the CSV and JSON files keep all of it).
- Every existing value and both cycle files are unchanged; checked on the 8 JARs of Iteration 16 and on JarLens itself.

### Suppressed violations (20-02)
- **A violation that is expected for the kind of class stays in `violations.*` with a reason:** new columns `Suppressed` (`kind:<Kind>`, `rule:wmc-cbo`, `rule:entity-accessors`, `generated-method`, `leaf-package`; empty for a finding; `null` in JSON) and `Framework Instantiated`. Nothing is dropped; only `-ep` and `-ec` remove a class.
- **Breaking, summary `schemaVersion` 2:** `godClasses`, `lowCohesionClasses` and `complexMethods` of the judgment inputs are objects `{raw, afterFilter}` (two rows in `summary.csv`, the second named `... After Filter`); `highCouplingClasses` is new. `raw` is the count of 0.9.1 on all 8 JARs; `afterFilter` leaves out the suppressed violations. keycloak-services: God classes 139 → 55 (83 by `rule:wmc-cbo`, one enum), low cohesion 457 → 381, complex methods 318 (no generated method); checkstyle 612 → 430; hibernate-core 479 → 421.
- `largestClasses` and `topMethods` skip a suppressed class or method; the new section `suppressedInTopLists` counts what they passed over.
- **The rules are thresholds:** a `suppression:` section in `default-thresholds.yaml`; `--thresholds` can change each part. All values are in-sample.

### Violations and health follow components (20-03)
- **Breaking, `violations.json` `schemaVersion` 2:** one `CIRCULAR_DEPENDENCY` violation per cycle component instead of one per path, on both levels. `ID` is the component id (`PKGSCC_nnn`, `CLSSCC_nnn`), `Value` the size, `Cycle` the hubs (joined with semicolons, an array in JSON; before: the closed path). The paths stay in `package-cycles.txt` and `class-cycles.txt`. keycloak-services: 2 package violations instead of 496 (113 and 2 packages), hibernate-core 1 instead of 5,218; checkstyle 13 instead of 905. Class tangles are new violations (keycloak-services 17, hibernate-core 24).
- **Severity:** package tangle CRITICAL from 3 packages, HIGH for 2, MEDIUM for a package with its direct sub-packages; class tangle MEDIUM within one package, HIGH from 3 classes across packages, never CRITICAL; an outer class with only its nested classes has no violation. New thresholds `packageComponentSize`, `packageParentChildComponent`, `classComponentWithinPackage`, `classComponentAcrossPackages`; **removed:** `packageCycleLength` and `classCycleLength` (a `--thresholds` file that names them is refused as an unknown metric).
- **The coupling and design scores changed (coupling -5 to +15, design 0 to +20, overall -2 to +8 points on the 8 JARs of Iteration 16):** the design score is described below the coupling score.
- **Coupling score:** its 20 cycle points came from the number of paths and were 0 for every JAR with 3 paths or more. They now come from the share of the classes in class tangles, without those of an outer class and its nested classes (threshold `jarClassTanglePercent`: under 10 % 20 points, under 20 % 15, under 35 % 10, under 50 % 5, else 0). The share is reported as `Class Tangle Percent`. `jarCycles` has no points any more. Effect on the 8 JARs of Iteration 16: coupling health spring-webmvc 85 → 80, kafka-clients 55 → 70, keycloak-services 65 → 80, ktor-server-core-jvm 70 → 75, exposed-core 55 → 55, checkstyle 45 → 45, hibernate-core 45 → 45, ckjm_ext 65 → 75; overall health -2 to +4; complexity, cohesion and design health are unchanged. The limits are in-sample. A scoring that reads these scores needs a re-baseline.
- **Design score:** its 40 package-tangle points came from the share of the packages in cycles, which was over 20 % (0 points) for every tangled JAR. They now come from the share of the packages in package components, without a package and its direct sub-packages (threshold `jarPackageComponentPercent`: under 10 % 40 points, under 40 % 30, under 60 % 20, under 80 % 10, else 0); reported as `Package Component Percent`. `jarPackageTanglePercent` has no points any more (the metric is still reported). Design health: kafka-clients 20 → 30, keycloak-services 40 → 60, exposed-core 40 → 50, checkstyle 40 → 60, ckjm_ext 40 → 60; spring-webmvc 80, ktor-server-core-jvm 20 and hibernate-core 40 are unchanged. Overall health on those JARs: spring-webmvc 80 → 78, kafka-clients 63 → 70, keycloak-services 60 → 68, ktor-server-core-jvm 56 → 57, exposed-core 65 → 67, checkstyle 58 → 63, hibernate-core 55 → 55, ckjm_ext 65 → 72. The limits are in-sample.
- **The health violation counts are after the filter:** `godClasses`, `lowCohesionClasses`, `complexMethods` and `unstablePackages` of the health scores (the Health sheet, the totals) leave out suppressed violations; `unstablePackages` of the summary is `{raw, afterFilter}` like the others. The structural violation count is the number of cycle components; `packageCycles` of the summary is still the number of paths.

### Top lists with fields and review candidates (20-04)
- **Top methods are objects:** `topMethods` of `summary.json` has the fields `class` (the key that joins to `classes.csv`), `name`, `descriptor`, `firstLine`, `kind`, `cyclomaticComplexity`, `instructions` and `declaringClass`, instead of one `class.method(descriptor)` string; `summary.csv` keeps that string as the subject and adds the fields as rows. `declaringClass` tells apart the methods of a host class that merged anonymous classes (ktor-server-core: six `invokeSuspend` of one class), as in `methods.csv`.
- **New: review candidates** (`reviewCandidates`, section `Review Candidates`): up to 25 classes of each group that deserve a human look, no verdict. Each type is ranked by its own key and cut to its own rows: dominant method and both by `impact`, broad by `wmc`; the section `Review Candidate Counts` counts the classes of each type and the ones the hotspot filter dropped. A `dominant method` (max method CC 20 or more and a hotspot top method: CC 15 or more with 16 or more local slots; the hotspot filter drops flat switches such as a method of CC 197 with 3 locals), a `broad` class (WMC 100 or more in 40 or more methods) or `both`; data classes, records, enums, annotations, synthetic classes and companions are skipped. Fields: `class`, `package`, `kind`, `type`, `reasons`, `topMethod` (an object), `ca`, `cbo`, `lcom4`, `frameworkInstantiated`, `impact`, `wmc`. The rules are the new `reviewCandidates:` section of the thresholds (`--thresholds` can change each part). `summary.json` stays under 50 KB on all 8 JARs (at most 44 KB with 50 candidates; a ranked row is written as one line).
- **New: list definitions** (`listDefinitions`, section `List Definitions`): the order and the filter of every top list, with the values of the thresholds of the run.
- **The rule values are echoed:** the values of the `suppression:` and `reviewCandidates:` sections appear in `summary.provenance.thresholds` (the suppression values were not echoed in the first drafts).

## 0.9.1 – Dependencies, cycle paths and package lists

Fixes three gaps of 0.9.0. No metric value changes; the files of 0.9.0 keep their columns except where stated.

### New files
- **`package-dependencies.csv/.json`, sheet `Package Dependencies`:** one row per pair of packages (`From, To, Classes`). 0.8.0 had these edges in `app-data.json` (890 on keycloak-services); 0.9.0 had dropped them.
- **`class-dependencies.csv/.json`, sheet `Class Dependencies`:** one row per pair of classes with the strongest dependency type (`From, To, Type`; 5,064 on keycloak-services). With `--merge-nested` the edges follow the merge.
- `metrics-legend.csv` describes both.

### Changed
- **A cycle violation carries its cycle:** `violations.csv`, the sheet `Violations` and `violations.json` end with a `Cycle` column (the closed path joined with ` -> `; an array in JSON, empty or `null` for other violations). Before, the violation named only the first package and the path could be recovered only by line order in `package-cycles.txt`.
- **The summary's `Worst Packages` list is replaced** by three lists named for their cause, each with the columns that explain it:
  - `Cycle Hubs` (`cycleHubs`): packages in cycles, the most cycles first (`Cycles, Ca, Ce, Classes`);
  - `Zone of Pain` (`zoneOfPain`): stable, concrete packages by distance weighted by Ca (`Distance, Ca, Instability, Abstractness, Classes`), without packages of fewer than 5 classes, data packages (Data Class Share 0.5 or more), undefined instability and packages nobody uses;
  - `Most Dependent` (`mostDependent`): packages of 3 classes or more by Ce (`Ce, Cycles, Ca, Classes`), with the cycle count beside it, so orchestrators can be told from cycle-bound packages.
  Ranking by Ca + Ce had listed the heavily used foundation packages first, which are the good ones. The limits are in-sample and constants of the calculator; they are not validated on a holdout.

### Internal
- `CsvExporter` writes its tables from one list; the result type has only the paths that are read.

## 0.9.0 – New report formats

The reports and the command line change. **No metric value changes:** `packages.csv`, `classes.csv`, `methods.csv`, the cycle files, `report.html` and the old Excel sheets are byte-identical to 0.8.1 (checked on ckjm_ext and the JarLens test JAR, apart from timestamps). The files and options below are new, changed or removed on purpose.

### Command line
- **New:** `--format csv,excel,json` (default `csv,json`), `--html` (adds `report.html`), `--top <n>` (entries per top list of the summary, 1 to 100, default 10; a value outside the range stops the run before anything is analyzed).
- **Removed:** `--for`, `-f human|app|llm`, `--for-all` and `--server`. `-f` now means `--format`. An unknown format is an error that names it.
- The run prints the statistics and then the list of the files it wrote.

### New files
- **`summary.csv`, `summary.json`, sheet `Overview`:** the judgment that was only in the LLM report, with the counts as numbers (no more parsing of `health.factors` strings): provenance (JAR, JarLens version, analysis date, options, thresholds, excluded and skipped classes, warnings), size, the health scores and the counts behind them, violation counts by type and severity, class counts by kind with the framework-instantiated and generated counts, and the top `--top` methods (by cyclomatic complexity), classes (by WMC) and packages (by Ca + Ce).
- **`violations.csv`, `violations.json`, sheet `Violations`:** one row per violation (`ID, Type, Severity, Category, Package, Class, Method, Descriptor, Declaring Class, Class Kind, Metric, Value, Threshold, Unit, Title`).
- **`packages.json`, `classes.json`, `methods.json`:** every column of the CSV files, one object per line, numbers as numbers, an undefined value as `null`.
- Every JSON file has a `schemaVersion` (1).
- `metrics-legend.csv` describes the columns of `violations.csv` and `summary.csv`.

### Removed
- `app-data.json`, `analysis.json` (the LLM report, 40 MB and more on large JARs) and the `--server` report (`index.html`, `data/*.json`). Their content is in the new files: the entity values in the three entity files, the violations in `violations.*`, the judgment in `summary.*`. The per-violation texts (description, impact, suggestion) are not written any more.

### Internal
- The summary is calculated in the analysis pipeline (`ReportSummary`), like the JAR summary and the health scores; the writers only read it.
- `export` is split into `table` (CSV and Excel, the row definitions), `json` and `html`.
- Removed the code of the three removed outputs.
- Per-package coverage baselines follow the new packages.

## 0.8.1 – Report writers

An internal clean-up of the reports. **No output changes:** every file, stdout, stderr and exit code is byte-identical to 0.8.0 apart from timestamps and the output path, checked on ckjm_ext and the JarLens test JAR with `--for-all`, `--server --merge-nested`, `-f app`, `-f llm` with an exclusion, an unreadable input and `--help`.

### Internal
- Every report format is a `ReportWriter`; Excel is written by its own writer and no longer by the CSV exporter.
- `packages.csv`, `classes.csv` and the Excel sheets read their columns and values from one definition, like `methods.csv` already did.
- The JAR summary and the health scores are calculated in the analysis pipeline and attached to the result; the writers only read them.
- The model no longer uses kotlinx.serialization: violations are plain model types, the LLM report DTOs live in `export`.
- Removed code that only tests used (the in-memory `generateHtml`, the package-level and class-level graph builders, `descriptorToClassName` and a few lookups) and the phase 18 comparison tooling.

## 0.8.0 – Thresholds and the new analysis architecture

A new option, aligned default colors and a rebuilt analysis. Apart from the colors below, every output is the same as in 0.7.1, checked with `tools/compare_reports.py` on the 44 runs of the regression matrix (all files, stdout, stderr and exit codes). Every difference is explained by a rule in `tools/expected_diffs.py`.

### New
- **`--thresholds <file>`:** a YAML file that overrides the thresholds per metric and per part (colors, acceptable, severity, health points, classification). Everything else keeps its default. An invalid file stops the run with a clear message before any report is written. The defaults are bundled as `default-thresholds.yaml`; see the README, section Thresholds.

### Output changes
- **Aligned default colors** (`report.html` and the server report only; no value changes): LCOM4 red above 2 (was above 3), CBO red above 10 (was above 9), instability red above 0.8 (was above 0.7), also for the DSM and graph node colors and the JavaScript limits.
- `--help` lists `--thresholds`.

### Internal
- The analysis is a pipeline of stages and steps with typed results (Read, Parse, Resolve, Shape, Model, Structure, Metrics), checked before it runs.
- A JGraphT code graph holds packages, classes and their typed dependencies; the dependency sets of the classes are gone.
- One registry of 112 metrics (level and category each); every value is calculated once and attached to the result.
- Colors, violations, severities, health points, grades and the data holder rule read the thresholds; no threshold number is left in the code.
- ArchUnit rules guard the layers, cycles, library boundaries and step discipline; only rule 3b (kotlinx.serialization in the model) is still frozen.
- New dependencies: JGraphT, kaml. Test only: ArchUnit.
- Runtime and heap on hibernate-core `--for-all` (`-Xmx1200m`): not slower than 0.7.1 (45 and 52 s against 55 and 63 s; live set after full GC 651 to 673 MB against 639 to 661 MB).

## 0.7.1 – Fixes

Four output errors found by the architecture review of phase 18 (`.planning/phases/18-architecture-refactoring/18-RESEARCH.md`, section 6). **No metric value changes.**

Apart from the fixes below, every output is byte-identical to 0.7.0. This was checked with `tools/compare_reports.py` on the regression matrix of phase 18: 44 runs covering the fixture JARs with every option, the six Iteration 11 JARs (`--for-all`, `--server`, `--merge-nested`), ckjm_ext, jarlens itself, hibernate-core, the error cases and the CLI. All files, stdout, stderr and exit codes were compared. Every remaining difference is explained line by line or field by field by the fix that causes it (`tools/expected_diffs.py`).

### Fixes
- **HTML class Cycles column and server report class cycles.** `report.html` and the server report searched for class cycles themselves, with a depth-first search that finds only some of them. Both now use the class cycles of the analysis, like `classes.csv`, `class-cycles.txt`, the Excel sheets and both JSON exports.
  - On ckjm_ext the HTML Cycles count was wrong for 893 of 3,435 classes, and the server's `cycles.json` listed 1,726 instead of 3,300 class cycles.
  - The tooltips of the Cycles column change with the counts.
- **TCC color in `report.html`.** TCC from 0.2 to below 0.5 was green (good); it is orange (medium) now. TCC below 0.2 stays red and from 0.5 up green. The server report was already right. On ckjm_ext 488 cells change, on hibernate-core 701.
- **Method violations in `analysis.json` landed on the wrong methods.** A method report listed the violations of every method with the same name: other overloads, and methods of merged anonymous or nested classes (several `run()` in one class). Now a method violation names its method exactly, and a method report lists only its own violations:
  - `location.descriptor`: the JVM descriptor of the method;
  - `location.declaringClass`: the class the method was compiled into (see Output changes);
  - both are `null` for package and class violations.

  Method violations shown on a method with another complexity:

  | JAR | 0.7.0 | 0.7.1 |
  |---|---|---|
  | checkstyle | 176 | 0 |
  | checkstyle `--merge-nested` | 1,009 | 0 |
  | ckjm_ext | 317 | 0 |
  | hibernate-core | 218 | 0 |

  The violation counts, the catalog and the health scores do not change.
- **Excel Health sheet comments.** The header comments now name what the scores and sums add:
  - Overall Health averages four scores; there is no utilization score;
  - Design Quality evaluates package tangle and distance from the main sequence, not abstractness;
  - Structural Violations counts package cycles;
  - Coupling Violations adds unstable and highly coupled packages;
  - Complexity Violations adds god classes and complex methods.

  The descriptions of "Utilization Health" and the utilization metrics, which no sheet has, are gone.

### Output changes
- **`methods.csv` and the "Methods" sheet:** `Declaring Class` is appended after `First Line`: the class the method was compiled into, which is the class itself, or the anonymous class (always merged into its host) or nested class (with `--merge-nested`) it comes from. `metrics-legend.csv` and the Excel header comments describe it; the description of the `Class` column says that merged classes are part of it.
- **`app-data.json` and the server report:** the method field `declaringClass` now has that meaning too. Before, it repeated the class name; it changes only for methods of merged classes.
- **`analysis.json`:** methods gain `declaringClass`; violations gain `location.descriptor` and `location.declaringClass` (see Fixes).
- All other columns, fields and values are unchanged, apart from the fixes above.

### Development
- `tools/compare_reports.py` runs a jarlens build on the regression matrix and compares all outputs with a baseline; `--expect` lists the differences a fix may cause. The frozen inputs and baselines are described in `tools/REGRESSION_BASELINES.md`.
- The JaCoCo gates are raised to the coverage of this release, floored to one decimal (instructions 95.2 %, branches 86.8 %, lines 97.6 %), and no package may drop below its coverage (`.jacoco-baseline.properties`).
- `CrossFormatConsistencyTest` checks that every metric shown in several formats has the same value in all of them.

## 0.7.0 – Class Facts

Facts about classes that metrics alone cannot show: how a framework creates a class, what kind of class it is, which methods the compiler generated, the data reached through interfaces, and the share of data classes per package (`JARLENS_NEXT_RELEASE_SPEC.md`; feature requests 3.1, 3.2, 4.1, 4.3 and 6.1).

0.6 and 0.7.0 numbers **are comparable**. All 0.6 values are unchanged except:
- the Accessor Ratio and Delegation Ratio of data classes, records and enums, because generated methods are no longer behavioural;
- the output of `--merge-nested`, see Fixes.

This was checked on the six Iteration 11 JARs (spring-webmvc, kafka-clients, keycloak-services, ktor-server-core-jvm, exposed-core, checkstyle) against 0.6.0: `packages.csv`, both cycle files, every 0.6.0 column of `classes.csv` and `methods.csv`, and the violation summaries and health scores of `analysis.json` match, apart from those ratios.

### Output changes
- **`classes.csv` and the "Classes" sheet:** `Framework Instantiated`, `Kind`, `Generated Methods`, `ATFD Resolved` and `ATFD Classes Resolved` are appended after `Cycles`. The `Type` column is unchanged.
- **`methods.csv` and the "Methods" sheet:** `ATFD Resolved`, `Is Static`, `Has Body`, `Is Generated`, `Enclosing Method` and `First Line` are appended after `ATFD`.
- **`packages.csv` and the "Packages" sheet:** `Data Class Share` is appended after `Cycles`.
- **`metrics-legend.csv`** and the Excel header comments describe every new column.
- **`app-data.json`:**
  - Classes gain `kind`, `frameworkInstantiated`, `generatedMethodCount`, `atfdResolved` and `atfdClassesResolved`.
  - Methods gain `atfdResolved`, `isStatic`, `hasBody`, `isGenerated`, `enclosingMethod` and `firstLine`.
  - Packages gain `dataClassShare`.
- **`analysis.json`:** the same fields for classes, methods and packages. Violations of a class or method gain `location.classKind`, so file facades, companions and data classes can be told apart in the violation lists; no violation, count or score changes.
- **HTML reports:** the class table has a `Kind` column, and the class name shows the framework reasons as a tooltip.
- **CLI:** `--framework-annotations <file>` adds annotations to the bundled list.
- All existing columns and fields keep their position and values (apart from the changes above).

### New metrics
- **Framework Instantiated** per class: how a framework creates the class, in this order:
  - `services`: listed in a `META-INF/services` file of the JAR;
  - `spi-factory`: returned by a public method of a `services` class;
  - `bean`: returned by a `@Bean` or `@Produces` method;
  - `annotation:<Name>`: the first framework annotation on the class, its methods or its fields (Spring, Jakarta and javax, JAX-RS, JPA, Jackson, Avro, kotlinx.serialization, DynamoDB, Micronaut; list in `framework-annotations.txt`). At most one annotation reason per class.

  Nested classes inherit nothing; with `--merge-nested` the reasons are united into the top-level class. On the six JARs the flagged counts match the spec's prototype (keycloak 812, spring-webmvc 18, kafka 4, checkstyle 5, ktor 2, exposed 0).
- **Kind** per class: `Annotation`, `Interface`, `Enum`, `Record`, `FileFacade`, `Synthetic`, `Companion`, `Object`, `DataClass`, `Abstract` or `Class`, from the access flags, the superclass and `kotlin.Metadata`. Kotlin kinds require `kotlin.Metadata`, so Java singletons stay classes. A companion is found through its outer class's static field: companions have no `INSTANCE` field.
- **Generated Methods** per class, **Is Generated** per method: synthetic and bridge methods (not lambda bodies); data class `componentN`, `copy` and `copy$default`; data class and record `equals`, `hashCode` and `toString`; enum `values` and `valueOf`. Generated methods are no longer behavioural: 14 of the 35 data classes of ktor and exposed now reach Accessor Ratio 0.8 (before: 0); the others declare behaviour. WMC and Method Count are unchanged.
- **Method columns:**
  - `Is Static`; `Has Body` (false for abstract and native methods);
  - `Enclosing Method`: for a lambda body, the method of the same class whose `invokedynamic` creates it; for the methods of a Kotlin lambda compiled to a class, the method creating the class. Every Java lambda of spring-webmvc and kafka-clients gets one; for exposed `Table` and kafka `ShareConsumeRequestManager`, the methods plus their lambdas add up to the WMC;
  - `First Line`: the smallest line number of the method. The parser now reads debug information; no metric changes.
- **ATFD Resolved** per class and method, **ATFD Classes Resolved** per class: ATFD plus the data reached through interface or abstract accessors whose implementations in the JAR are all plain getters or setters. With one implementation its field counts; with several, the accessor counts once for its declaring type (getter and setter together). `ATFD` is unchanged. Classes gaining data: checkstyle 413 (through `DetailAST`), keycloak 30, kafka 27, ktor 15, exposed 10, spring-webmvc 6.
- **Data Class Share** per package: classes with kind `DataClass` or `Record`, or Accessor Ratio ≥ 0.5, over all classes of the package. A stable, concrete package with a high share is a data package, for which the Zone of Pain is expected. `checkstyle.utils` has 0.05.

### Fixes
- **`--merge-nested` lost edges to merged nested classes.** A class without nested classes of its own kept references to nested classes of other classes (`ClientUtils` → `JaasContext$Type`). After the merge `JaasContext$Type` no longer exists, so the dependency was dropped, while a class with nested classes had the same reference rewritten to `JaasContext`. Now every reference follows the merge. On kafka-clients with `--merge-nested`, Ce changes for 609 of 1,299 classes and 42 packages; Ca, CBO, Instability, RFC, cycles and ATFD Classes follow. Output without `--merge-nested` is unchanged.

### Docs
- **README:** new sections Class Kinds, Generated Methods, Framework Instantiated, Framework Annotations and ATFD Resolved; the new columns in the metric tables and output descriptions; the Lanza & Marinescu rule with both ATFD variants; a 0.7.0 summary.

### Known limitations
- **Framework Instantiated** does not see classes registered in code (Spring default strategies, Ktor `install(...)`, class names in configuration). On library JARs it marks few classes; its target is application code.
- **Data Class Share:** Java DTOs with fluent setters (`return this`) or hand-written `equals`/`hashCode`/`toString` stay below Accessor Ratio 0.5, because those methods are `OTHER`. keycloak's `oid4vc.model` reaches only 0.43.
- **Generated methods:** a hand-written `equals`, `hashCode` or `toString` of a data class or record counts as generated. Kotlin enum `getEntries()` is not counted as generated.
- **Enclosing Method:** Kotlin helpers named like lambdas but not created by `invokedynamic` (`suspendConversion`, getters of local `by lazy` values) have none (5 of 566 in ktor and exposed).
- **First Line** is empty for code the Kotlin compiler emits without line numbers (data class members, static initializers of objects, lambda class constructors).
- **ATFD Resolved** follows only accessors whose implementations are all plain; one implementation with logic leaves the call uncounted.

### Performance
- **Runtime:** hibernate-core 7.3 (7,256 classes, 76,581 methods) with `--for-all` takes 42.6 s instead of 39.5 s with 0.6.1 (+8 %, mean of 2 alternating runs). Reading debug information for `First Line`, the annotations for `Framework Instantiated` and the new columns cost the extra time.
- **Heap:** unchanged. Both versions run with `-Xmx1200m` and fail with `-Xmx1000m`.

## 0.6.1 – Main Sequence and Cycles in CSV and Excel

Patch release: the CSV, Excel and JSON outputs now contain the package and class columns that only the HTML report showed. All 0.6.0 values are unchanged.

### Output changes
- **`packages.csv` and the "Packages" sheet:** `Abstractness`, `Distance` and `Cycles` are appended after `Instability`. They show the values of the HTML report, which were missing from the CSV and Excel output so far. `Cycles` is the number of package cycles the package is part of.
- **`classes.csv` and the "Classes" sheet:** `Cycles` is appended after `ATFD Classes`, the number of class cycles the class is part of (as in the HTML report and `cycleCount` in `app-data.json`).
- **`app-data.json`:** packages gain `abstractness` and `distance` (`null` when instability is undefined).
- All existing columns and fields keep their position and values.

## 0.6.0 – Method Kinds and ATFD

New metrics for role and God Class analysis: per-method export, method kinds and ATFD (feature requests 2.2, 2.3 and 2.1).

0.5.0 and 0.6.0 numbers **are comparable**: all 0.5.0 metrics and their values are unchanged. This was checked on hibernate-core 7.3, where the following match 0.5.0 exactly:
- `packages.csv`;
- the 0.5.0 columns of `classes.csv`;
- both cycle files;
- every 0.5.0 field of `app-data.json` and `analysis.json`.

The HTML reports are unchanged.

### Output changes
- **New file `methods.csv` and new "Methods" sheet in `metrics.xlsx`** (after "Classes"): one row per method.
  - **Columns:** package, class, method, descriptor, visibility, lambda flag, kind, CC, instructions, loops, max loop nesting, switch cases, max stack, max locals, parameters, fan-in, fan-out, coupling, distinct called classes and ATFD.
  - **Sheet:** numeric cells, an autofilter and a frozen header row.
  - **Which methods:** synthetic methods are not listed (excluded since 0.5.0). Lambda bodies are listed, with `Is Lambda` set to true.
- **`classes.csv` and the "Classes" sheet:** nine columns are appended after `NOC`: `Constructors`, `Getters`, `Setters`, `Factories`, `Delegates`, `Accessor Ratio`, `Delegation Ratio`, `ATFD` and `ATFD Classes`. All existing columns keep their position.
- **`metrics-legend.csv`** describes every new column.
- **`app-data.json`:**
  - Methods gain `declaringClass`, `isLambda`, `kind`, `switchCaseCount`, `distinctCalledClasses` and `atfd`.
  - Classes gain `constructorCount`, `getterCount`, `setterCount`, `factoryCount`, `delegateCount`, `accessorRatio`, `delegationRatio`, `atfd` and `atfdClasses`.
- **`analysis.json`:**
  - Methods gain `isLambda` and `kind`, and their metrics gain `switchCaseCount`, `distinctCalledClasses` and `atfd`.
  - Class metrics gain the same nine fields as in `app-data.json`.
- **JSON method lists:** the same methods are listed as in 0.5.0.

### New metrics
- **Per method:**
  - `Switch Cases`: cases of `tableswitch` and `lookupswitch` instructions, without the default branch and tableswitch gaps.
  - `Distinct Called Classes`: distinct classes of the JAR the method calls, excluding its own class.
  - `Is Lambda`: the method is the compiled body of a lambda.
  - `Kind` and `ATFD`, see below.
- **Method kinds:**
  - Every method is classified from its bytecode shape, never from its name, as `CONSTRUCTOR`, `GETTER`, `SETTER`, `FACTORY`, `DELEGATE` or `OTHER`.
  - Java and Kotlin are classified alike: record accessors, Kotlin properties including `lateinit`, `object`, companion and top-level properties, and class delegation with `by`. Kotlin parameter null checks are ignored.
  - A factory creates and returns an instance of another type. A delegate forwards to exactly one instance method of another class of the JAR.
  - See [Method Kinds](https://chriskn.github.io/jarlens/metrics/methods/#method-kinds) for the rules.
- **Per class, from the kinds:**
  - `Constructors`, `Getters`, `Setters`, `Factories` and `Delegates`.
  - `Accessor Ratio` (getters and setters) and `Delegation Ratio` (delegates), both over behavioural methods: methods with a body, without constructors, `<clinit>` and lambdas. Both are `N/A` (`null` in JSON) for a class without behavioural methods.
  - Kotlin data class `componentN` and `copy` are not counted, so a data class and a record with the same properties match.
- **ATFD (Access To Foreign Data, Lanza & Marinescu):**
  - `ATFD` per class: the distinct fields of unrelated classes of the JAR that the class reads or writes, directly or through getters and setters. `ATFD Classes`: the classes declaring those fields. `ATFD` per method as well.
  - Not counted:
    - `static final` fields: constants, enum constants, and Kotlin `object` and companion `val`s;
    - the class's own nest (its nested, anonymous and local classes and its lambdas) and all their supertypes;
    - fields outside the JAR;
    - fields of classes removed with `--exclude`, as for Ce.
  - With `--merge-nested`, a foreign nested class counts as its top-level class.
  - See [ATFD](https://chriskn.github.io/jarlens/metrics/methods/#atfd) for the rules.
- **God Class:** the violation is unchanged (`WMC > 50`). The Lanza & Marinescu rule (`ATFD > 5`, `WMC ≥ 47`, `TCC < 1/3`) can be applied to the exported columns.

### Fixes
- The `Coupling` description said "Fan-In + Fan-Out". It is Fan-Out / (Fan-In + Fan-Out).

### Docs
- **CBO:** the CSV legend, Excel and HTML tooltips, and the code docs now define CBO as the union of Ca and Ce: classes that use this class or are used by it. The outgoing-only count is the `Ce` column. The calculation and thresholds are unchanged.
- **README:**
  - The scope section no longer mentions the removed `DependencyFilter`.
  - New sections Method Kinds and ATFD, with Java and Kotlin examples.
  - New rows in the class and method metric tables, the `methods.csv` columns, and a 0.6.0 summary.

### Known limitations
- **ATFD counts only plain getters and setters.** These are not counted:
  - getters with logic, such as lazy initialization or default values;
  - custom Kotlin getters and `by lazy` properties;
  - accessors called through an interface or an abstract method.

  On six real JARs, 29–49% of the calls to `get*` and `is*` methods of other JAR classes are counted.
- **Kotlin extension functions** in a file facade (`*Kt`) read their receiver's properties, which counts as foreign data.
- **Kotlin default values:** field accesses in `$default` stubs and default-argument constructors are not counted, like their complexity.
- **Delegation depends on the JAR boundary:** a library that wraps its own types heavily shows higher delegation ratios.

### Performance
- **Runtime:** hibernate-core 7.3 (7,256 classes, 76,581 methods) with `--for-all` takes 40 s instead of 35 s.
- **Heap:** unchanged. Both versions run with `-Xmx1200m`, because the Methods sheet is streamed to disk while it is written.
- **Output sizes** on hibernate-core:

  | File | 0.5.0 | 0.6.0 |
  |---|---|---|
  | `methods.csv` | - | 15.8 MB |
  | `metrics.xlsx` | 1.8 MB | 7.9 MB |
  | `app-data.json` | 65.5 MB | 92.9 MB |
  | `analysis.json` | 179 MB | 200 MB |

## 0.5.0 – Correct Numbers

0.4.1 and 0.5.0 numbers are **not comparable**. Expect lower WMC, LCOM4 and violation counts, higher instruction counts, and a lower health score.

### Breaking output changes
- `packages.csv` and `classes.csv` contain only the header and data rows. Column descriptions moved to the new `metrics-legend.csv`.
- Method nesting depth is replaced by `loopCount` and `maxLoopNestingDepth` in `app-data.json` and `analysis.json`.
- TCC is `N/A` (CSV, Excel, HTML) or `null` (JSON) for classes without instance fields or with fewer than 2 methods.
- Cognitive complexity was removed. Max Stack and Max Locals were added to all formats and to the HTML report.

### Metric fixes
- **Instructions:** invoke, field, type and invokedynamic instructions are now counted.
- **Synthetic methods:** bridge methods, accessors, `$default` stubs and enum `$values` are excluded. Lambda bodies are still counted.
- **Cyclomatic complexity:**
  - `finally`, `synchronized` and multi-catch no longer inflate CC.
  - Switch counts only real cases.
  - A switch on `String` is still double-counted (known limitation).
- **LCOM4:** methods that call each other are linked, and only instance fields count.
- **Inherited calls:** calls to inherited methods and interface defaults are attributed to the declaring type, so fan-in, fan-out and RFC are fuller.
- **Package Ca/Ce:** only cross-package dependencies are counted, and `app-data.json`, the `--server` report and tooltips now agree with the CSV.
- **Dependencies:**
  - Signature, generic, method-reference and annotation types are now recorded.
  - The hard-coded `java/`, `kotlin/` and similar filter is gone, so JARs that live in those namespaces are analysed.
  - Field access is no longer recorded as a method call.
- **Cycles:**
  - Cycle detection uses SCCs and reports the shortest cycle per cyclic edge.
  - Paths are closed correctly. They no longer read `a -> z -> z`.
  - Cycle length counts distinct nodes.
  - Class cycle membership is now filled in `app-data.json`.
- **Anonymous and local classes:** they merge into their nearest enclosing named class. Named nested classes keep their own edges without `--merge-nested`.
- **Exclusions:** `--exclude-*` globs match literally. Patterns like `Foo[Impl` no longer crash, and exclusion runs before the nested merge.
- **Health score:**
  - Design quality is computed from real data, so it can now be low.
  - Violations are no longer double-counted in the totals.
  - An unreachable cohesion scoring branch is fixed.
- **Performance:** the HTML report's cycle columns are now indexed by node.

### Docs
- The README has updated metric definitions and a "Changes in 0.5.0" section.

### Known gap
- The size of the LLM report is deferred to the report-structure refactor.
