---
title: "Dependency graph and cycle files"
description: "JarLens writes the class and package dependency graph and its cycle components as tables for graph tools and scripts."
---

# Graph and cycle files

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
- An Excel sheet holds at most 1,048,575 rows and JarLens does not cut a table to fit; `external-dependencies` is the largest. Use the CSV or JSON beyond the limit.

## Cycle components

The cycle files list paths; the components say how many separate tangles there are and what to cut. One row per strongly connected component of two or more packages or classes: many cycle paths can lie in a single tangle.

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
| `BackEdgeTotal` | the number of all back edges of the tangle; `BackEdges` lists the first 10 of them, so a total above 10 means the list is cut |
| `Members` | every package or class of the tangle, joined with `;` |

In JSON (`cycle-components.json`, `schemaVersion` and `components`) the hubs (`name, inCycles, ca, ce`), back edges (`from, to, classEdges`) and members are arrays; `backEdgeTotal` is a number. Excel has a sheet `Cycle Components`; an Excel cell holds at most 32,767 characters, so a tangle with thousands of members is cut after the last whole entry with a marker (the CSV and JSON files keep all of it). The CSV cell can be longer than the 131,072 characters that Python's `csv` module reads by default; raise `csv.field_size_limit` or read the JSON.

`packages.csv` and `classes.csv` end with `Component` (the id of the tangle the package or class is in, empty if none). `package-dependencies` and `class-dependencies` end with `Component` and `Cyclic`: `Cyclic` is true when both ends are in the same tangle, so the dependencies inside tangles are a filter on that column. The summary's Judgment Inputs count `Package Components`, `Class Components`, the `Largest Component` (packages) and `Largest Class Component`, and `Parent Child Only` (package tangles) and `Nested Only Class Components`.
