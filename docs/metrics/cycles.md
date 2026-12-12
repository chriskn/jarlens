---
title: "Dependency cycles and tangles"
description: "How JarLens finds package and class dependency cycles, groups them into tangles and ranks the dependencies to cut first."
---

# Cycles

## Cycle and tangle

Two words, two things. A **cycle** is one closed path of dependencies, such as `a -> b -> c -> a`: the lines of `package-cycles.txt` and `class-cycles.txt`, and what the column `Cycles` counts (the paths a package or class is on). A **tangle** is a group of packages or classes that can reach each other through dependencies (a strongly connected component of two or more members): the rows of the cycle component files, the column `Component`, `Package Tangle %` and the page Tangles. A tangle holds many cycles. Every cycle lies in exactly one tangle. A package is in a tangle exactly when it is on a cycle, so `Packages In Cycles` and the packages of `Package Tangle %` are the same set. The files and sheets that hold the tangles are still called cycle components.

Cycles are found on the dependency edges described in [How JarLens reads bytecode](../bytecode.md#dependency-types).

Cycles are derived from the strongly connected components ("tangles") of the dependency graph. For every edge inside a tangle, the shortest cycle through that edge is reported, so every cyclic edge and every package or class in a tangle appears in at least one listed cycle. The result doesn't depend on the order of classes in the JAR. Each cycle is a closed path starting at its alphabetically first node, e.g. `a -> b -> a`. Its length is the number of distinct nodes.
