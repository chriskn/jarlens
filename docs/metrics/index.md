---
title: "Software metrics for Java and Kotlin"
description: "Overview of the package, class and method metrics JarLens computes: coupling, instability, WMC, CBO, LCOM4, cyclomatic complexity and more."
---

# Metrics

JarLens computes metrics on three levels from the classes of one JAR:

| Level | Page | Examples |
|---|---|---|
| Package | [Package metrics](packages.md) | Ca, Ce, instability, abstractness, distance from the main sequence, relational cohesion |
| Class | [Class metrics](classes.md) | WMC, CBO, LCOM4, TCC, DIT, NOC, RFC, ATFD |
| Method | [Method metrics](methods.md) | cyclomatic complexity, instructions, loops, fan-in and fan-out, ATFD |

Three more pages explain what is built on top of them:

- [Health score](health-score.md): four component scores and an overall grade.
- [Cycles](cycles.md): how tangles and cycle paths are derived from the dependency graph.
- [Undefined values](undefined-values.md): when a metric has no value and how each format shows that.

The [design decisions](design-decisions.md) page lists the deliberate trade-offs, for example why constructors count for WMC but not for LCOM4.

**Scope.** Only classes inside the analyzed JAR count. See [Scope](../scope.md).

**Classification.** Which class is a data class, which method is a getter and which methods count as generated is decided from the bytecode. The rules are in [How JarLens reads bytecode](../bytecode.md).

**Limits.** Colors, violations and health points come from [thresholds](../thresholds.md). The default limits are heuristic values, not validated against independent data.

Sources of the metrics are listed on the [Sources](../sources.md) page.
