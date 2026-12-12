---
title: "Summary report"
description: "The JarLens summary: provenance, thresholds, health scores, review candidates and metric distributions."
---

# Summary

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
| Risk Hotspots | the classes of the logic kinds by priority, WMC x (1 + Ca), times `summaryLists.riskHotspotsTangleFactor` (2) for a class in a class tangle, from `summaryLists.riskHotspotsMinWmc` (0) on, with Kind, WMC, Ca and In Tangle |
| Most Dependent | the packages with the most outgoing dependencies (Ce), 3 classes or more (`summaryLists.mostDependentMinClasses`), with their cycle count beside it |

## Review candidates

`summary.reviewCandidates` (the section `Review Candidates` of `summary.csv` and of the sheet `Overview`) lists up to 25 classes that deserve a human look. It replaces the verdict "God class" in the summary: classes with one tangled method, or many unrelated ones, are only worth reading first.

| Type | Rule (defaults) |
|---|---|
| `dominant method` | the most complex method has a cyclomatic complexity of 20 or more, and its top method is a hotspot: complexity 15 or more with 16 or more local variable slots. The hotspot filter drops the flat switches: a method of CC 197 with 3 locals (`ExcelExporter.getMetricDescription`) is a table, not a tangle |
| `broad` | WMC of 100 or more in 40 or more methods |
| `both` | both rules apply |

A class of a kind whose God class violation is expected (data class, record, enum, annotation, synthetic, companion) is skipped. A class that is big but not coupled (suppressed by `rule:wmc-cbo`) stays: that is what the list is for. **Each type is ranked by its own key and cut to its own rows** (the `rows` threshold, 25 by default): the dominant methods and the classes that are both first, by `Impact` (the complexity of the top method times (1 + Ca), so heavily used classes come first), then the broad ones by `WMC`; ties by class name. So at most 50 candidates are listed, and many broad classes cannot push out the dominant ones. The section `Review Candidate Counts` (`reviewCandidateCounts`) says how many classes of each type the rules found before the cut and how many the hotspot filter dropped (a method of the complexity of a dominant method, but neither a hotspot nor a broad class), so the list stays explainable.

Fields of a candidate (JSON key in brackets): `Class` (`class`, the join key into `classes.csv`), `Package`, `Kind`, `Type`, `Reasons` (the metrics that fired, such as `maxCc=34`, `topMethodMaxLocals=22`, `wmc=140`, `methodCount=45`), `Top Method` (`topMethod`: an object with `name`, `descriptor`, `cyclomaticComplexity`, `firstLine`, `maxLocals` and `declaringClass`; one text in the CSV), `Ca`, `CBO`, `LCOM4`, `Framework Instantiated`, `Impact` and `WMC` (what ordered the broad classes). The section `List Definitions` (`listDefinitions`) states the order and the filter of every top list, with the values of the thresholds of the run.

The top methods of the summary are objects too: `class` (the join key into `classes.csv`), `name`, `descriptor`, `firstLine`, `kind` (of the class), `cyclomaticComplexity`, `instructions` and `declaringClass`. A host class that merged anonymous classes can hold several methods with the same name and descriptor; `declaringClass` tells them apart, as in `methods.csv`.

## Distributions

`summary.distributions` (the section `Distributions` of `summary.csv` and of the sheet `Overview`) describes the shape of the class and method metrics of one JAR with numbers that can be compared between JARs. There is no mean, ranking, score or size adjustment.

- **Population:** the logic classes (`Class`, `Object`, `FileFacade`, `Abstract`, so data classes, interfaces, enums, records and annotations are out) for WMC, CBO and Ce, and the methods of those classes for the cyclomatic complexity, without lambdas, generated, accessor and bodiless methods (constructors stay in). `population` gives the counts, the instructions and `methodRule`, the rule in words as it was applied.
- **Statistics:** `n`, `lowN` (true below `minN`), p50, p75 and p90 (linear interpolation, type 7; the method complexity has no p50, it is 1 for nearly every JAR), and `max`. Each percentile has `lo` and `hi`, a distribution-free interval from order statistics at `confidence`, and the flags `loOpen` and `hiOpen`: true if the sample cannot bound the percentile on that side and the end is the sample minimum or maximum. Expect `hiOpen` for p90 on small JARs.
- **Limits:** `limit` is the effective limit of the metric from the thresholds, `shareAbove` the percent of the entities above it and `instructionShareAbove` the percent of the instructions that sit in them. Without a limit (Ce has none) they are empty.
- **Histogram:** `histogram` counts the entities per bin. The 12 bins are fixed, the same for every JAR and metric: 0, 1, 2, 3-4, 5-9, 10-14, 15-19, 20-29, 30-49, 50-99, 100-199 and 200 and more. In JSON it is an array of `from`, `to` (null for the last bin) and `count`; an empty population has an empty array. In `summary.csv` it is one text (`0: 4; 1: 9; 3-4: 7; ...`).
- **In `summary.csv`** the block is one row per value: the subject is `population`, `settings` or the metric (`class.wmc`, `method.cc`), the metric is the statistic (`p90`, `p90 Lo`, `p90 Hi Open`, `Share Above`). The `Legend` describes every field.
- **Read it with care:** the limits are heuristic values; the intervals at another `confidence` are not comparable with those at 0.95; the method rule has the largest effect on the method percentiles. `--merge-nested` is honoured: classes and methods are those of the merged view.
