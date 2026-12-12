---
title: "Report formats: CSV, Excel, JSON, HTML"
description: "What the CSV, Excel, JSON and interactive HTML reports of JarLens contain and how to choose them with --format."
---

# Formats

`--format` takes `csv`, `excel`, `json` and `html`, separated by commas (default `csv,html`).

## CSV

`packages.csv` (one row per package), `classes.csv` (one row per class) and `methods.csv` (one row per method) contain a header row followed by data rows only, so they load directly into spreadsheet tools, pandas or R. Every column is described in `metrics-legend.csv` (`File, Column, Description`). Numbers use `.` as decimal separator; ratios have three decimals, counts none; undefined values are empty fields.

`packages.csv` ends with `Instability, Abstractness, Distance, Cycles, Data Class Share, Violations, Hotspot Count, Hotspot Lists, Component` and `classes.csv` with `Cycles, Framework Instantiated, Kind, Generated Methods, ATFD Resolved, ATFD Classes Resolved, Violations, Hotspot Count, Hotspot Lists, Component, Source File`. `Cycles` is the number of cycles in `package-cycles.txt` or `class-cycles.txt` that the package or class is part of, as in the HTML report. `Violations` is the number of violations (without the suppressed ones, as `violations.csv` lists them) at the package, class or method; a package counts those of its classes and methods, a class those of its methods. `Hotspot Count` and `Hotspot Lists` say in how many of the hotspot lists of the [summary](summary.md#hotspots) a package or class is, and in which (by their JSON key, separated by semicolons), as the summary lists them: the first `--top` of each. Other new columns are appended, so existing columns keep their position.

`methods.csv` columns: `Package, Class, Method, Descriptor, Visibility, Is Lambda, Kind, Cyclomatic Complexity, Instructions, Loops, Max Loop Nesting, Switch Cases, Max Stack, Max Locals, Parameters, Fan-In, Fan-Out, Instability, Distinct Called Classes, ATFD, ATFD Resolved, Is Static, Has Body, Is Generated, Enclosing Method, First Line, Declaring Class, Violations`. Use it to tell one large flat `switch` (high CC, many Switch Cases) from one tangled method (high CC, nested loops, few cases), and to add the CC of a method's lambdas to the method through `Enclosing Method`.

## Excel

One workbook with every report in its own sheet:
- **Summary** - the 35 JAR columns
- **Health** - the health scores, the counts behind them (after the filter) and the thresholds they were counted with. `Cycle Paths` is the number of paths of `package-cycles.txt`, for information; `Structural Violations` counts the cycle components
- **Packages**, **Classes** - package and class metrics
- **Methods** - One row per method, with numeric metric cells, an autofilter and a frozen header row
- **Package Cycles**, **Class Cycles** - the cycles
- **Violations** - one row per violation
- **Package Dependencies**, **Class Dependencies** - the edges of the dependency graphs
- **Overview** - the [summary](summary.md) as a long table
- **Legend** - the description of every column of the sheets Packages, Classes, Methods, Violations, the two dependency sheets, Cycle Components and Overview, as `metrics-legend.csv` has it (with the sheet name instead of the file name)

## JSON

`packages.json`, `classes.json`, `methods.json`, `package-dependencies.json`, `class-dependencies.json`, `cycle-components.json`, `cycle-members.json`, `cycle-back-edges.json`, `external-dependencies.json`, `nodes.json`, `synthetic-methods.json`, `violations.json` and `summary.json`. Every file starts with its `schemaVersion`: 3 for `summary.json`, 2 for `violations.json`, 1 for the others. The three entity files carry every column of their CSV under its camel-case name (`Avg WMC` is `avgWmc`), with numbers as numbers, flags as booleans and an undefined value as `null` (see [Undefined values](../metrics/undefined-values.md)). They hold one object per line, so a large JAR does not need a large heap:

```json
{
  "schemaVersion": 1,
  "classes": [
    {"class":"com.myapp.service.UserService","package":"com.myapp.service","instability":0.6,"afferentCoupling":8,"wmc":35,"lcom4":1,"tcc":null,"cycles":1,"kind":"Class"}
  ]
}
```

## HTML

The interactive report is one file, `report.html`. It opens with the key numbers and a warning if cycles were found, and then shows:

- **Dependency Graph** of packages and classes.
- **Dependency Structure Matrix (DSM)**.
- **Treemap** and **Scatter Plot** of the metrics.
- **Package Metrics** and **Class Metrics** tables with filters.

The graph views load Cytoscape.js and its layout extensions from `cdnjs.cloudflare.com` and `unpkg.com`, so opening the report needs network access to those hosts.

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
