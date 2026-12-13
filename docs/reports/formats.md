---
title: "Report formats: CSV, Excel, JSON, HTML"
description: "What the CSV, Excel, JSON and interactive HTML reports of JarLens contain and how to choose them with --format."
---

# Formats

`--format` takes `csv`, `xlsx`, `json` and `html`, separated by commas (default `csv,html`). `csv`, `json` and `html` write into a folder of the same name inside the output directory. `xlsx` writes `metrics.xlsx` into the output directory itself.

## CSV

`packages.csv` (one row per package), `classes.csv` (one row per class) and `methods.csv` (one row per method) contain a header row followed by data rows only, so they load directly into spreadsheet tools, pandas or R. Every column is described in `metrics-legend.csv` (`File, Column, Description`). Numbers use `.` as decimal separator. Ratios have three decimals, counts none. Undefined values are empty fields.

`packages.csv` ends with `Instability, Abstractness, Distance, Cycles, Data Class Share, Violations, Hotspot Count, Hotspot Lists, Tangle` and `classes.csv` with `Cycles, Framework Instantiated, Kind, Generated Methods, ATFD Resolved, ATFD Classes Resolved, Violations, Hotspot Count, Hotspot Lists, Tangle, Source File`. `Cycles` is the number of cycles in `package-cycles.txt` or `class-cycles.txt` that the package or class is part of, as in the HTML report. `Violations` is the number of violations (without the suppressed ones, as `violations.csv` lists them) at the package, class or method. A package counts those of its classes and methods, a class those of its methods. `Hotspot Count` and `Hotspot Lists` say in how many of the hotspot lists of the [summary](summary.md#hotspots) a package or class is, and in which (by their JSON key, separated by semicolons), as the summary lists them: the first `--top` of each. Other new columns are appended, so existing columns keep their position.

`methods.csv` columns: `Package, Class, Method, Descriptor, Visibility, Is Lambda, Kind, Cyclomatic Complexity, Instructions, Loops, Max Loop Nesting, Switch Cases, Max Stack, Max Locals, Parameters, Fan-In, Fan-Out, Instability, Distinct Called Classes, ATFD, ATFD Resolved, Is Static, Has Body, Is Generated, Enclosing Method, First Line, Declaring Class, Violations`. Use it to tell one large flat `switch` (high CC, many Switch Cases) from one tangled method (high CC, nested loops, few cases), and to add the CC of a method's lambdas to the method through `Enclosing Method`.

## Excel

One workbook with every report in its own sheet:
- **Summary** - the 35 JAR columns
- **Health** - the health scores, the counts behind them (after the filter) and the thresholds they were counted with. `Package Cycles` is the number of package cycles, for information. `Structural Violations` counts the tangles
- **Packages**, **Classes** - package and class metrics
- **Methods** - One row per method, with numeric metric cells, an autofilter and a frozen header row
- **Package Cycles**, **Class Cycles** - the cycles
- **Violations** - one row per violation
- **Package Dependencies**, **Class Dependencies** - the edges of the dependency graphs
- **Overview** - the [summary](summary.md) as a long table
- **Legend** - the description of every column of the sheets Packages, Classes, Methods, Violations, the two dependency sheets, Tangles and Overview, as `metrics-legend.csv` has it (with the sheet name instead of the file name)

## JSON

`packages.json`, `classes.json`, `methods.json`, `package-dependencies.json`, `class-dependencies.json`, `tangles.json`, `tangle-members.json`, `tangle-back-edges.json`, `external-dependencies.json`, `nodes.json`, `synthetic-methods.json`, `violations.json` and `summary.json`. Every file starts with its `schemaVersion`: 4 for `summary.json`, 3 for `violations.json`, 2 for the others. The three entity files carry every column of their CSV under its camel-case name (`Avg WMC` is `avgWmc`), with numbers as numbers, flags as booleans and an undefined value as `null` (see [Undefined values](../metrics/undefined-values.md)). They hold one object per line, so a large JAR does not need a large heap:

```json
{
  "schemaVersion": 2,
  "classes": [
    {"class":"com.myapp.service.UserService","package":"com.myapp.service","instability":0.6,"ca":8,"wmc":35,"lcom4":1,"tcc":null,"cycles":1,"kind":"Class"}
  ]
}
```

## HTML

`--format html` writes the folder `html/`. Open `html/index.html` in a browser. The report needs no server and no network: the pages, their scripts and the data in `html/data/` are files of the folder. Keep the folder together when you move or archive it.

| Page | Content |
|---|---|
| Summary | the key figures, the hotspots, the tangles and the violations by type |
| Scoring | the health scores |
| Metrics | tables of packages, classes and methods, with a dependency structure matrix, a treemap and a scatter plot of the rows shown |
| Graph | the dependency graph of packages, with the classes of a package opened in place |
| Tangles | the tangles |
| Hotspots | the classes and methods to look at first |
| Violations | the findings, in tabs for packages, classes and methods |
| Legend | the thresholds, the other settings of the run and the meaning of every column |

Tables filter and sort, and a link from one page opens another already filtered.

## Text

Human-readable lists of all detected cycles (see [Cycles](../metrics/cycles.md)), one closed path per line:

**package-cycles.txt:**
```
Package-Level Circular Dependencies
============================================================

Total package cycles detected: 2

com.myapp.repository -> com.myapp.service -> com.myapp.repository
com.myapp.model -> com.myapp.util -> com.myapp.model
```

`class-cycles.txt` has the same layout with fully qualified class names.
