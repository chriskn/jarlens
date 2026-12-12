# Changelog

## Unreleased

## 0.17.0 – Folder report

- **Breaking, HTML report:** `--format html` writes the folder `report/` and no longer the single file `report.html`. Open `report/index.html`. The report works offline, nothing is loaded from a CDN. It has the pages Summary, Scoring, Metrics, Graph, Tangles, Hotspots, Violations and Legend. A script or an archive that expects `report.html` has to take the folder.
- **`--top` sets every list:** every list of the summary holds the first `--top` entries (default 10). The threshold `reviewCandidates.rows` (25) is removed; a thresholds file that names it stops the run as an unknown part. The filter text of `List Definitions` names the `--top` of the run. **Breaking** for thresholds files.
- **Two lists of classes instead of Review Candidates:** the summary has the lists `Dominant Method` (`dominantMethod` in JSON: classes with a dominant method, ordered by impact) and `Broad Classes` (`broadClasses`: ordered by WMC) in place of `Review Candidates` (`reviewCandidates`); the lists have their own entries in `List Definitions`. A class that meets both rules is in both lists, so the field `type` and the type `dominant and broad` are gone, and `Reasons` holds the metrics of the list. `Review Candidate Counts` counts the classes of each list before the cut: `dominantMethod` and `broad` (the entry `dominantAndBroad` is removed) and `droppedAsFlatSwitch`. The thresholds section `reviewCandidates:` keeps its name and parts. **Breaking for readers of `summary.json`:** its `schemaVersion` is 3.
- **Hotspot columns:** `packages` and `classes` (CSV, JSON, Excel, `metrics-legend.csv`) have the columns `Hotspot Count` and `Hotspot Lists` behind `Violations`: in how many of the hotspot lists of the summary the place is, and in which (the JSON keys `complexAndWidelyUsed`, `dominantMethod`, `broadClasses` for a class, `cycleHubs`, `zoneOfPain`, `mostDependent` for a package, separated by semicolons; JSON `hotspotCount`, `hotspotLists`). The lists are those of the summary, so `--top` sets them. `Component` and `Source File` move two places to the right; no other column changes.
- **`instabilityNode` removed:** the thresholds part `instabilityNode` (node colours by instability) had no reader since the single-file report is gone. It is removed from the bundled thresholds, and a thresholds file that names it now stops the run as an unknown part.
- **Column order of `packages` and `classes`:** `Violations`, `Hotspot Count` and `Hotspot Lists` sit before `Component` (and `Source File` in `classes`), not at the end of the table. A reader of CSV or Excel that takes `Component` or `Source File` by position must read it by its header.
- **Worst severity by type:** the summary has a section `Worst Severity by Type` (`worstSeverityByType` in JSON: type to the most severe severity of its violations, only types that have violations). "Raw and counted" is gone from the report summary (the raw and afterFilter counts stay in `judgmentInputs`).
- **Cycle and tangle:** one word each. A cycle is one closed dependency path; a tangle is a group of packages or classes that reach each other (a cycle component). Descriptions, legend texts, the report and the docs now say tangle where they said cycle component or "in cycles" for the group (`Packages In Cycles`, `Package Tangle %`, "Color tangles" and "Highlight tangles", the graph legend). Names of columns, files, sheets and JSON keys are unchanged.
- **Largest Classes removed:** the summary no longer has the list `Largest Classes` (`largestClasses` in JSON, its entry in `List Definitions`) and `Suppressed In Top Lists` has only `Top Methods` (`suppressedInTopLists.largestClasses` is gone). The classes by WMC are in `classes` and in the complex classes. **Breaking for readers of `summary.json`:** its `schemaVersion` is 3.
- **Flat switch filter:** what the thresholds, the summary and the documentation called the hotspot filter is the flat switch filter. The parts `reviewCandidates.hotspotMethodCc` and `reviewCandidates.hotspotMaxLocals` are now `reviewCandidates.topMethodCc` and `reviewCandidates.topMethodMaxLocals` (also in the thresholds echo of the summary); the old names are still read, with a warning on stderr, and a file that names both stops the run. The count `droppedByHotspotFilter` is `droppedAsFlatSwitch` (CSV and Excel: `Dropped As Flat Switch`). **Breaking for readers of `summary.json`:** its `schemaVersion` is 3. The legend text of Max Stack no longer says "hotspot".
- **Hotspots:** the folder report has a page `hotspots.html` (Hotspots) instead of `review.html` (Complex classes). It shows the overview of the Summary first, then every hotspot list at full length, by level from the package down to the method (packages, classes, methods), each with the question it answers: Complex and widely used, Dominant method, Broad classes, Packages in most cycles, Zone of pain, Packages with most dependencies, Most complex methods. Every list is a table like those of Metrics (sort, filter, columns, the violations of the class or package). The Summary section "Hotspots" (was "Where to start") starts with an overview, a matrix of the places that are in several lists and the count of the entries by subsystem, with the packages and classes that are in the most lists (top 10 each). A hotspot is a pointer to read first, not a verdict; a violation is one value over its limit. Not part of the output contract.
- **Summary hotspots as one bar:** the report summary shows the key figures and one bar for the whole JAR, split by hotspot list, in place of the subsystem bars and the two matrices, which are on the Hotspots page. The violation counts of the tables are no longer coloured by severity. The thresholds in effect moved from the summary to the Legend.
- **Hotspots page as a drill-down:** a click on a subsystem bar, a row of the matrix or a row of a list marks a place, as on the Treemap and the DSM. A package or subsystem narrows the lists of classes and methods below to its places, a class is shown as selected in its lists and its package in the package lists. The lists above a mark stay whole, the mark bar names the mark, links to Metrics and clears it. The names in these lists are no links any more. Tables of the report: the first name column takes the room the others leave, so a table with few columns reaches the right edge. Every list of the Hotspots page folds: a click on its title line (a chevron before the title) opens or closes it, and a folded list is that one line. All lists start folded. A list opens when a place it holds is marked in the overview and when a link points at it (`hotspots.html#zoneOfPain`). Not part of the output contract.
- **Violations column:** `packages`, `classes` and `methods` (CSV, JSON, Excel, `metrics-legend.csv`) have a column `Violations` with the number of violations at that place, without the suppressed ones. In packages and classes it sits before `Component`, in methods it is the last column. No other column changes.
- **Complex And Widely Used:** the summary has a new list `Complex And Widely Used` (`complexAndWidelyUsed` in JSON) and a matching entry in `List Definitions`: classes by impact, WMC x (1 + Ca), doubled for a class in a class tangle. `summaryLists.complexAndWidelyUsedMinWmc` (0) and `summaryLists.complexAndWidelyUsedTangleFactor` (2) set the minimum WMC and the tangle weight.
- **Complex And Widely Used and tangles:** a class in a tangle of an outer class with only its nested classes is no longer weighted (`inTangle` is false), as for the violations and the health scores. The settings `complexAndWidelyUsedMinWmc` and `complexAndWidelyUsedTangleFactor` that a thresholds object leaves unset now cut and weigh nothing, instead of taking the bundled values.
- **Thresholds echo:** the effective thresholds in the summary (`provenance`) now also list the five `summaryLists.*` settings, in every format.
- **Method instability:** the column `Coupling` of `methods` (CSV, JSON, Excel, legend) is now `Instability` (`instability` in JSON): its value, Fan-Out / (Fan-In + Fan-Out), is the instability of classes and packages applied to a method, and it was easily mistaken for the `Coupling` of packages and classes (Ca + Ce). The value is unchanged; the threshold id `couplingFactor` stays.
- **Root package:** the summary (`provenance`, in every format) has an entry `Root Package`: the longest package path all packages share, or empty. A single package has its parent as root.

- **Histograms:** every metric of the summary distributions (`distributions.class.wmc|cbo|ce`, `distributions.method.cc`) has a `histogram`: how many entities lie in each of 12 fixed bins (0, 1, 2, 3-4, 5-9, 10-14, 15-19, 20-29, 30-49, 50-99, 100-199, 200 and more). In JSON an array of counts, in the order of `distributions.bins` (objects with `from` and `to`, `to` is null for the last bin). In `summary.csv` and the Overview sheet one text of the counts per metric (`4; 9; 7; ...`), and the setting `Bins` names the ranges. The bins are the same for every JAR.

- **Report graph data:** the data of the folder report (`format report`) carries the layout of the classes of every package, for the display only (not part of the output contract): the graph shards have `x`, `y`, `isolated` and `width` (the room the name needs) per class, and the nodes of `graph.js` have `classWidth` and `classHeight`. No other file changes.
- **Report graph page:** a level shows the packages and the own classes of a package side by side (a package holds both); a package unfolds in place (plus button) to its sub-packages and classes, within a node budget (312, changeable in the panel or with `?budget=`), and a double-click zooms in on it; the side panel has search, top share by Ca + Ce, focus depth, hide isolated, highlight of cycles (violet) and of the five most coupled nodes, and the choice of the layout (the places written by the analysis, or Dagre, fCoSE, CoSE, Breadthfirst, Circle, Grid). The search covers every package and class of the JAR, also those not drawn, by regular expression or the capitals of a camel-case name, in packages, classes or both; its hits are listed under the field and a click shows one (the packages on the way unfold, or the level of its package opens); the matches can be faded, hidden or put in focus with their neighbours. The focus depth also works on a group (an unfolded package with all it holds, or the matches). The controls and the details sit in boxes with a header that fold to the right border; fullscreen keeps both. No output file changes.

- **Report graph classes:** every class node of the graph names its kind above the name in UML style (`<<class>>`, `<<interface>>`, `<<enum>>`, Kotlin `<<data class>>`, `<<object>>` and so on, no icon); the names of classes and packages are 10 % larger (14.3 and 16.5 px) and the widths in the graph data follow; the width covers the stereotype, every class node is 56 px high.

- **Report graph arrows:** the graph data of the folder report has a table `pairs` (every package dependency with its class count), and the graph page draws the arrows of an unfolded package by one rule (a dependency between two classes is on exactly one arrow, between what stands for each class), also for deeply nested unfolded packages. "Hide internal package dependencies" hides the arrows between siblings of an unfolded package. A node that is faded or hidden by a filter does not react to the pointer. Not part of the output contract.

- **Report DSM:** the Dependency Structure Matrix of the folder report (Metrics and Tangles pages) is drawn on a canvas instead of a chart, so it stays readable at any size. It opens fitted to the window at the top package level (a single root package open, its children closed; for a class tangle the classes), wheel zoom towards the cursor, drag to move, zoom buttons with reset, row and column highlight under the pointer, a tooltip with the direction, the count and the first class pairs. The outline opens and closes packages (a package with sub-packages keeps its own classes in one row), a name in it marks its rows and columns, a click on a cell lists the class dependencies behind it, a double-click opens its row and column. The diagonal shows the internal coupling of the row. Order: layered or alphabetical; colours: by type (forward, against the layering) or by strength, tangle cells violet on request ("Color cycles", also by strength). The number in a cell takes the light or the dark text, whichever contrasts better. The explanation is behind "How to read the DSM" next to Close. The DSM opens about twice as fast on large JARs. Not part of the output contract.

- **Report treemap:** the treemap of the folder report (Metrics page) shows the classes grouped by package, or the packages alone (Level). Area: instructions, methods (classes for a package) or Coupling (Ca + Ce). Colour: WMC, Coupling (CBO for a class, Ca + Ce for a package), LCOM4, most complex method, instability or violations; a metric with a limit has fixed steps at half the limit, the limit and twice the limit, one without follows the data. A package takes the highest value (WMC, method CC), the average (LCOM4), its own column (Ca + Ce, instability) or the sum of its classes and methods (violations). A click marks a tile and shows its values above the chart; the PNG button saves the chart. The explanation is behind "How to read the treemap" next to Close. Not part of the output contract.

- **Report scatter plot:** the scatter plot of the folder report (Metrics page) has a Question menu with the ready-made pairs (main sequence, risk, God classes) and a free choice: X axis, Y axis, Size and Colour each take any package metric (named as in the tables, grouped by what they measure), and each axis can be switched between log and linear scale (counts start on log, ratios and averages on linear; packages with a 0 on a log axis are counted in the line above the chart). Colour: a metric with a limit has fixed steps at half the limit, the limit and twice the limit, one without follows the data. Names: the five furthest out, all or none. A trend line (least squares, with slope and R²) is available on two linear axes. A click marks a package and shows its values above the chart; the PNG button saves the chart. The relational cohesion of a package is no longer drawn on a fixed 0 to 1 axis. The explanation is behind "How to read the scatter plot" next to Close. Not part of the output contract.

- **Report tables:** every table of the folder report (AG Grid) has a Fullscreen button at the right of its toolbar. The table then fills the window like the dialogs of the tools (the browser bar stays), the button reads Close, Escape also ends it, and the page size Fit shows as many rows as the window holds (closing it restores the size from before). The Columns menu has a Pin button per column, which keeps the column at the left when the table scrolls sideways. Dragging a column to the edge no longer pins it. The first column of the three Metrics tables (package, class, method) starts pinned, 360 px wide at most. Reset columns restores that start state.

- **Report DSM dialog:** the Dependency Structure Matrix opens as a full-window dialog on the Metrics and the Tangles page, as the treemap and the scatter plot do. Its canvas takes the whole height, a margin of 16 px at the right and the bottom shows where the matrix ends, and the legend sits at the lower edge. Where the cells are too small for labels (a cell below 11 px) the margin for the labels shrinks, so a DSM of many rows fits larger. The labels and the margin return when you zoom in. A click on an empty cell shows no details, and the details have a Close button. The outline of the hierarchy has no line for the root package.

- **Report scoring page:** the page no longer shows the variable names of the values (`jarAvgInstability` and so on). A share is written as percent (68.7%, bands "< 10%"). The notes of the two tangle shares read "Share of classes that are in a not parent child class tangle" and "Share of packages that are in a not parent child package tangle" (`note` in `scoring.json`).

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
