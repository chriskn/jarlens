---
title: "Dependency graph and tangle files"
description: "JarLens writes the class and package dependency graph and its tangles as tables for graph tools and scripts."
---

# Graph and tangle files

The dependency graph as tables, so a graph tool or a script loads it without parsing text cells. Every table is written as CSV, as a sheet and as JSON. Numbers are numeric cells, flags are booleans.

| File | Columns | Rows |
|---|---|---|
| `class-dependencies` | `From, To, Type, Tangle, Cyclic, Weight` | one per pair of classes |
| `external-dependencies` | `From, To, To Package, Type, Weight, JDK` | one per class of the JAR and class outside the JAR it depends on |
| `nodes` | `Name, Level, Kind, Package, External` | one per package (`package`), per class (`class`, with its kind) and per external class (`external`) |
| `tangle-members` | `Tangle, Member` | one per member of a tangle (the rows of a tangle equal its `Size`) |
| `tangle-back-edges` | `Tangle, From, To, Count` | one per dependency to cut first (as the packed `Back Edges` cell, up to 10 per tangle). `Count` is its class dependencies |

- **`Weight`** is the number of members of the `From` class (class header, each field, each method including lambda bodies) that name the `To` class. A member counts once however often it names the target, so a method that calls it ten times weighs 1. The weight is at least 1. Under `--merge-nested` the weights of the merged classes are summed.
- **External dependencies** are the classes the JAR uses but does not contain. `JDK` is true for the packages `java.`, `javax.`, `jdk.` and `sun.` (the Kotlin standard library is not marked). Classes of `--exclude` are left out. The graph itself stays inside the JAR: cycles, Ca and Ce do not count external classes. A nested external class keeps the `$` of its bytecode name.
- **Nodes** carry no metrics: join by `Name` to `packages.csv` and `classes.csv`. An isolated class is a node without an edge.
- **`synthetic-methods`** (`Package, Class, Method, Descriptor, Kind, Declaring Class`) lists the methods the compiler generated and `methods.csv` leaves out: bridges (`Kind` `BRIDGE`, e.g. `compareTo(Object)`), `$values`, `access$000` accessors and Kotlin `foo$default` stubs (`SYNTHETIC`). The key columns are those of `methods.csv`, so a finding of another tool joins by `Declaring Class`, `Method` and `Descriptor` into one of the two files. Lambda bodies stay in `methods.csv`. No metric is computed for a synthetic method.
- An Excel sheet holds at most 1,048,575 rows and JarLens does not cut a table to fit. `external-dependencies` is the largest. Use the CSV or JSON beyond the limit.

## Tangles

The cycle files list cycles. The tangle table says how many separate tangles there are and what to cut. One row per strongly connected component of two or more packages or classes: many cycles can lie in a single tangle.

`ID, Level, Size, Cycles, Parent Child Only, Hubs, Back Edges, Back Edge Total, Back Edge Class Dependencies, Members`

| Column | Meaning |
|---|---|
| `ID` | `PKGSCC_nnn` (package tangle) or `CLSSCC_nnn` (class tangle), largest first. Packages come before classes |
| `Level` | `package` or `class` |
| `Size` | packages or classes in the tangle |
| `Cycles` | cycles of `package-cycles.txt` / `class-cycles.txt` that lie inside it. Every listed cycle lies in exactly one tangle |
| `Parent Child Only` | package level: one hub package with its direct sub-packages, and every dependency inside the tangle touches the hub (no dependency between two children). A package and one sub-package is the smallest case. Class level: all classes belong to one top-level class (the outer class and its nested classes). The cheapest kind of tangle to fix |
| `Hubs` | the up to 5 members in the most cycles, each as `name [cycles n, ca n, ce n]`, joined with `;` |
| `Back Edges` | the up to 10 dependencies to cut first, each as `from -> to (class dependencies)`, joined with `;`. They come from a greedy feedback arc set, without those whose cut is not needed to break the cycles. Dependencies where a stable package depends on a less stable one come first, then those with the fewest class dependencies |
| `Back Edge Total` | the number of all back edges of the tangle. Cutting all of them makes the tangle acyclic, and none of them can be left out, but a smaller set may exist. `Back Edges` lists the first 10, so a total above 10 means that cutting the listed ones is not enough |
| `Back Edge Class Dependencies` | the number of class dependencies behind all back edges, the unlisted ones included. Equals `Back Edge Total` for a class tangle |
| `Members` | every package or class of the tangle, joined with `;` |

In JSON (`tangles.json`, `schemaVersion` and `tangles`) the hubs (`name, inCycles, ca, ce`), back edges (`from, to, classEdges`) and members are arrays. `backEdgeTotal` and `backEdgeClassDependencies` are numbers. Excel has a sheet `Tangles`. An Excel cell holds at most 32,767 characters, so a tangle with thousands of members is cut after the last whole entry with a marker (the CSV and JSON files keep all of it). The CSV cell can be longer than the 131,072 characters that Python's `csv` module reads by default. Raise `csv.field_size_limit` or read the JSON.

`packages.csv` and `classes.csv` end with `Tangle` (the id of the tangle the package or class is in, empty if none). `package-dependencies` and `class-dependencies` end with `Tangle` and `Cyclic`: `Cyclic` is true when both ends are in the same tangle, so the dependencies inside tangles are a filter on that column. The summary's Judgment Inputs count `Package Tangles`, `Class Tangles`, the `Largest Package Tangle` and `Largest Class Tangle`, and `Package Parent Child Only Tangles` and `Nested Only Class Tangles`.

## The graph page of the folder report

### The model: a package holds packages and classes

The page treats the code as a composite. A **package** holds **sub-packages** and **classes** (the classes declared in the package itself, its *own classes*), and a sub-package holds the same again. The graph page draws one package at a time. The picture of a package is its **level**.

| Term | Meaning on the page |
|---|---|
| package | an entry of the package tree. Drawn as a **box** with three lines: its name, the number of classes at and below it and the number of its sub-packages |
| class | a class, interface, enum or record of the JAR (a nested class is a class of the package of its outer class). Drawn as a rectangle with square corners, as wide as its whole name (or its stereotype) needs, never as a box. Every class names its kind above the name in UML style: `<<class>>`, `<<abstract class>>`, `<<interface>>`, `<<enum>>`, `<<annotation>>`, `<<record>>`. Kotlin `<<object>>`, `<<data class>>`, `<<companion object>>`, `<<file facade>>` (top-level functions), `<<synthetic class>>` (compiler-generated). There are no icons |
| node | a box or a class of the picture. What the node budget and the filters count |
| level | the picture of one package: its sub-packages as boxes in the upper part and its own classes below them, with the dependencies between all of them |
| unfold, fold | the plus at the corner of a package unfolds it in place: what it holds appears inside it, in the same way as a level, and the packages around it move aside. The minus folds it again |
| zoom in | a double-click on a package makes it the level of the page, the packages above it in the path go back out |

Rules of the picture:

- **Siblings.** The sub-packages and the own classes of a package are siblings in its level, so a class that uses a sub-package of its own package has an arrow to that box, and the other way round. The same holds inside an unfolded package.
- **One rule for every arrow.** A dependency between two classes is drawn on exactly one arrow, between what stands for each class in the picture. A class stands for itself when its package is open: the level, or a package that is unfolded with every package above it down to the level unfolded too. Otherwise the folded box that holds it stands for it: the first package on the way from the level down that is not unfolded. A dependency inside one folded box has no arrow, and neither has one to or from a package outside the level or a class that is not drawn.
- **Arrows between classes** (both packages open) have no number. There is one per dependency, and the line style gives the kind (inheritance, composition, dependency, annotation).
- **Arrows between a class and a box**, and between boxes, carry the number of class dependencies they stand for. The numbers of all arrows between two packages add up to the number of the arrow of the closed picture, however deep the packages are unfolded.
- **Internal arrows.** An arrow is internal when its two ends are siblings: both sit directly in the same unfolded package, which is not the level (two classes of a package, a class and a sub-package of it, or two of its sub-packages). "Hide internal package dependencies" hides them. An arrow between a package and its sub-package (a class in each), or between nodes whose packages have different parents, is not internal and stays. The arrows between siblings of the level stay too: the level is not an unfolded package.
- **Tangles** are violet: an arrow inside a tangle, and the frame of a box that has a tangle inside. Classes carry neither a violation colour nor a tangle frame.
- **Budget.** A level draws all its boxes and as many of its own classes as the node budget leaves, in the order tangle, violations, coupling, name. The others are listed below the picture and *Draw more* adds them. Unfolding a package adds its sub-packages and its own classes (one level down, not the whole subtree) and is refused when the sum goes over the budget.
- **Filters** (search, top share, focus depth, hide isolated, the five most coupled) act on nodes, so they apply to boxes and classes alike. Focus depth works on a group: the selected node and everything it holds, however deep. The group and every node within the depth of any member of it stay clear, so the nodes an unfolded package depends on or is used by are in focus with it. A box that holds a node in focus is never faded. A box is never hidden or faded while a node inside it stays.

Data. `graph.js` has one row per package (`Children` sub-packages, `Own Classes` classes in the package itself, `Classes` all classes at and below it, `X`, `Y`, `Width`, `Height` for its sub-packages, `Class Width`, `Class Height` for its own classes) and the arrows between siblings. `pairs` lists every dependency from one package to another with its number of class dependencies. The page adds them up for any two boxes of a picture. The shard of a package has its own classes with their places, the dependencies between them, and per class the dependencies on other packages (one row per class, package and direction). Every class has a `Width` (the room its name needs), and the places of the classes are laid out with it. The page puts the picture of the sub-packages above the picture of the own classes and centres both. Everything the picture shows comes from these files. The browser lays out only when a layout is asked for.

### Controls

The side panel holds the filters:

- search by regular expression, case-insensitive, on the short and the full name, or by the capitals of a camel-case name (`HRW` finds `HtmlReportWriter`), in packages, classes or both. The picture fades or hides what does not match, or, with *Focus the matches*, keeps the matches (with what they hold) and every node within the focus depth of any of them clear and fades the rest. The depth is at least 1, and the matches replace the selected node as the start of the focus. The list under the field, shown while the cursor is in the field, holds every match in the JAR (best first: equal short name, then starting with, then containing, then camel case, the first 50), also in packages that are not drawn. A click on a hit selects it and brings it to the middle: the packages on the way from the level unfold in place, or, when one does not fit the node budget or the hit lies outside the level, the level of the package that holds it is shown,
- the top share of nodes by Ca + Ce, focus depth 1 to 3 around the selected node, hide isolated nodes, hide internal package dependencies,
- highlight tangles and the five most coupled nodes,
- the layout (the places written by the analysis, or Dagre, fCoSE, CoSE, Breadthfirst, Circle, Grid in the browser) and the node spacing.

The node budget (312 by default, enough for the largest level of hibernate-core) is the number of nodes one picture shows. Unfolding a package that would exceed it is refused, and Unfold all stops when it is full. It can be changed in the panel or with `?budget=<n>` in the address. Dagre, fCoSE and CoSE run only within it. The page loads no external script and needs no network.
