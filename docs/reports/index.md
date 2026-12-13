---
title: "Reports: files and formats"
description: "The report files JarLens writes for packages, classes, methods, violations, dependencies and cycles, in CSV, Excel, JSON and HTML."
---

# Reports

JarLens writes one directory of reports, by default the folder `html/`. The CSV, Excel and JSON files below are written with `--format`. The formats are described on [Formats](formats.md). What the files contain on [Summary](summary.md), [Graph and cycle files](graph.md) and [Violations](violations.md). The columns of the entity files (packages, classes, methods) are in `metrics-legend.csv` and in the [metrics](../metrics/index.md).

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
| tangles | `tangles.csv` | sheet `Tangles` | `tangles.json` |
| tangle members | `tangle-members.csv` | sheet `Tangle Members` | `tangle-members.json` |
| tangle back edges | `tangle-back-edges.csv` | sheet `Tangle Back Edges` | `tangle-back-edges.json` |
| external dependencies | `external-dependencies.csv` | sheet `External Dependencies` | `external-dependencies.json` |
| nodes | `nodes.csv` | sheet `Nodes` | `nodes.json` |
| synthetic methods | `synthetic-methods.csv` | sheet `Synthetic Methods` | `synthetic-methods.json` |

Also written with `csv`: `metrics-legend.csv`, which describes every column of the CSV files (the workbook has the same descriptions in its sheet `Legend`). With `html` in `--format`: the folder `html/`. The CSV and TXT files are in `csv/`, the JSON files in `json/`.
