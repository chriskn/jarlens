---
title: "Summary report"
description: "The JarLens summary: provenance, thresholds, health scores, complex classes and metric distributions."
---

# Summary

One report with the judgment and the numbers behind it, in every format: `summary.csv` is a long table with the columns `Section, Rank, Subject, Metric, Value` (scalars have no rank and subject, top-list entries have both), `summary.json` nests the same sections, and the Excel sheet `Overview` has the table.

| Section | Content |
|---|---|
| Provenance | JAR, JarLens version, analysis date, the options of the run (`--merge-nested`, exclusions, annotation and threshold files, `--top`), excluded and skipped classes, warnings |
| Thresholds | the acceptable range of every metric that has one, as used in this run |
| Size | packages, classes, methods, instructions |
| Health | the four health scores and the overall score (0 to 100) |
| Judgment Inputs | the counts behind the scores: package cycles, packages in tangles, tangle percent, the number and size of the tangles, unstable and highly coupled packages. And `God Classes`, `High Coupling Classes`, `Complex Methods` and `Low Cohesion Classes`, each as `raw` and `afterFilter` (two rows in the CSV, the second ending in `After Filter`) |
| Violations, Violations by Type, Violations by Severity | counts. Every type and severity is present, also with 0 |
| Classes by Kind, Classes | classes per kind, framework-instantiated classes, generated methods |
| Most complex methods | the worst `--top` entries by cyclomatic complexity (as objects with the fields to join with the entity files), without the suppressed ones |
| Suppressed In Top Lists | how many suppressed methods the list passed over to fill its entries |
| Dominant method, Broad classes | the first `--top` classes of each list that deserve a human look, in two lists: classes with a dominant method, ranked by impact, and broad classes, ranked by WMC (see [Dominant method and broad classes](#dominant-method-and-broad-classes)) |
| Review Candidate Counts | the classes of each of the two lists before the cut, and the classes the flat switch filter dropped |
| Distributions | percentiles with intervals and the share above the limit of WMC, CBO, Ce and the method complexity (see [Distributions](#distributions)) |
| List Definitions | the order and the filter of every top list, with the values of the thresholds of the run |
| Packages in most cycles | the packages in the most package cycles (only packages in cycles), with Ca, Ce and classes |
| Zone of pain | stable, concrete packages by distance weighted by Ca. Leaves out packages with fewer than 5 classes (`summaryLists.zoneOfPainMinClasses`), data packages (Data Class Share 0.5 or more), undefined instability and packages nobody uses |
| Complex and widely used | the classes of the logic kinds by impact, WMC x (1 + Ca), times `summaryLists.complexAndWidelyUsedTangleFactor` (2) for a class in a class tangle, from `summaryLists.complexAndWidelyUsedMinWmc` (0) on, with Kind, WMC, Ca and In Tangle |
| Packages with most dependencies | the packages with the most outgoing dependencies (Ce), 3 classes or more (`summaryLists.mostDependentMinClasses`), with their cycle count beside it |

## Hotspots

A hotspot is a package, a class or a method that a list puts at the top for one question. It is a pointer to read first, not a verdict, and it is ranked within this JAR. A violation is a different thing: one value over its limit, with a severity.

| Level | Question | List (JSON key) | Order |
|---|---|---|---|
| Class | Which classes are complex and used by many others? | Complex and widely used (`complexAndWidelyUsed`) | impact = WMC x (1 + Ca) |
| Class | Which classes have one tangled method? | Dominant method (`dominantMethod`) | impact = complexity of the top method x (1 + Ca) |
| Class | Which classes do too much? | Broad classes (`broadClasses`) | WMC |
| Package | Which packages are part of the most cycles? | Packages in most cycles (`cycleHubs`) | cycles |
| Package | Which packages are stable, concrete and used by many others? | Zone of pain (`zoneOfPain`) | distance x Ca |
| Package | Which packages depend on the most others? | Packages with most dependencies (`mostDependent`) | Ce |
| Method | Which methods are the most complex? | Most complex methods (`topMethods`) | cyclomatic complexity |

The Summary shows the key figures and one bar for the whole JAR, split by hotspot list. The page Hotspots has the overview with the matrices and the whole lists, from the package down to the method. A click on a subsystem, a row of the matrix or a row of a list marks a place and narrows the lists below it: a marked package or subsystem limits the classes and methods to its places, a marked class shows its own methods. `List Definitions` gives the order and the filter of every list.

## Dominant method and broad classes

`summary.dominantMethod` and `summary.broadClasses` (the sections `Dominant method` and `Broad classes` of `summary.csv` and of the sheet `Overview`, the lists of the same name on the page Hotspots of the report) list up to `--top` classes each that deserve a human look. They replace the verdict "God class" in the summary: classes with one tangled method, or with many unrelated ones, are only worth reading first.

| List | Rule (defaults) | Order |
|---|---|---|
| Dominant method | the most complex method has a cyclomatic complexity of 20 or more, and its top method passes the flat switch filter: complexity 15 or more with 16 or more local variable slots. The flat switch filter drops the flat switches: a method of CC 197 with 3 locals (`ExcelExporter.getMetricDescription`) is a table, not a tangle | `Impact`: the complexity of the top method times (1 + Ca), so heavily used classes come first |
| Broad classes | WMC of 100 or more in 40 or more methods | `WMC` |

A class that meets both rules is in both lists. A class of a kind whose God class violation is expected (data class, record, enum, annotation, synthetic, companion) is skipped. A class that is big but not coupled (suppressed by `rule:wmc-cbo`) stays: that is what the lists are for. Each list is cut to `--top` rows (10 by default). Ties by class name. The section `Review Candidate Counts` (`reviewCandidateCounts`) says how many classes each list had before the cut (`dominantMethod`, `broad`) and how many the flat switch filter dropped (a method of the complexity of a dominant method, but neither passing the filter nor a broad class), so the lists stay explainable.

Fields of an entry (JSON key in brackets): `Class` (`class`, the join key into `classes.csv`), `Package`, `Kind`, `Reasons` (the metrics that fired for the list) (the metrics that fired, such as `maxCc=34`, `topMethodMaxLocals=22`, `wmc=140`, `methodCount=45`), `Top Method` (`topMethod`: an object with `name`, `descriptor`, `cyclomaticComplexity`, `firstLine`, `maxLocals` and `declaringClass`, one text in the CSV), `Ca`, `CBO`, `LCOM4`, `Framework Instantiated`, `Impact` and `WMC`. The section `List Definitions` (`listDefinitions`) states the order and the filter of every top list, with the values of the thresholds of the run.

The top methods of the summary are objects too: `class` (the join key into `classes.csv`), `name`, `descriptor`, `firstLine`, `kind` (of the class), `cyclomaticComplexity`, `instructions` and `declaringClass`. A host class that merged anonymous classes can hold several methods with the same name and descriptor. `declaringClass` tells them apart, as in `methods.csv`.

## Distributions

`summary.distributions` (the section `Distributions` of `summary.csv` and of the sheet `Overview`) describes the shape of the class and method metrics of one JAR with numbers that can be compared between JARs. There is no mean, ranking, score or size adjustment.

- **Population:** the logic classes (`Class`, `Object`, `FileFacade`, `Abstract`, so data classes, interfaces, enums, records and annotations are out) for WMC, CBO and Ce, and the methods of those classes for the cyclomatic complexity, without lambdas, generated, accessor and bodiless methods (constructors stay in). `population` gives the counts, the instructions and `methodRule`, the rule in words as it was applied.
- **Statistics:** `n`, `lowN` (true below `minN`), p50, p75 and p90 (linear interpolation, type 7, the method complexity has no p50, it is 1 for nearly every JAR), and `max`. Each percentile has `lo` and `hi`, a distribution-free interval from order statistics at `confidence`, and the flags `loOpen` and `hiOpen`: true if the sample cannot bound the percentile on that side and the end is the sample minimum or maximum. Expect `hiOpen` for p90 on small JARs.
- **Limits:** `limit` is the effective limit of the metric from the thresholds, `shareAbove` the percent of the entities above it and `instructionShareAbove` the percent of the instructions that sit in them. Without a limit (Ce has none) they are empty.
- **Histogram:** `histogram` counts the entities per bin. The 12 bins are fixed, the same for every JAR and metric: 0, 1, 2, 3-4, 5-9, 10-14, 15-19, 20-29, 30-49, 50-99, 100-199 and 200 and more. In JSON it is an array of counts, in the order of `distributions.bins` (objects with `from` and `to`, `to` is null for the last bin), so `histogram[i]` belongs to `bins[i]`. An empty population has an empty array. In `summary.csv` it is one text of the counts in the same order (`4; 9; 7; ...`), and the `Bins` setting names the ranges (`0; 1; 2; 3-4; ...`).
- **In `summary.csv`** the block is one row per value: the subject is `population`, `settings` or the metric (`class.wmc`, `method.cc`), the metric is the statistic (`p90`, `p90 Lo`, `p90 Hi Open`, `Share Above`). The `Legend` describes every field.
- **Read it with care:** the limits are heuristic values. The intervals at another `confidence` are not comparable with those at 0.95. The method rule has the largest effect on the method percentiles. `--merge-nested` is honoured: classes and methods are those of the merged view.
