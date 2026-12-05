---
title: "Metric design decisions"
description: "Deliberate tradeoffs in how JarLens counts constructors, accessors, generated code and other edge cases in its metrics."
---

# Design decisions

These decisions reflect deliberate tradeoffs — documented here so future changes are made with the same intent.

## Constructor Handling

**Public, non-synthetic constructors are counted as methods for size and API surface metrics.**

| Metric | Constructors included? | Rationale |
|--------|------------------------|-----------|
| `publicMethodCount` (NPM) | ✅ Yes | A public constructor is part of the class's public interface |
| `weightedMethodsPerClass` (WMC) | ✅ Yes | Constructor body is real, executable complexity |
| `totalInstructionCount` / `averageMethodComplexity` | ✅ Yes | Constructor instructions count as class size |
| `lackOfCohesionOfMethods4` (LCOM4) | ❌ No | Constructors assign all fields → would make every class look perfectly cohesive |
| `tightClassCohesion` (TCC) | ❌ No | Same reason as LCOM4 — cohesion should measure behavioral method relationships only |

**Which constructors are excluded entirely** is described in [How JarLens reads bytecode](../bytecode.md#constructors).

## averageMethodComplexity (AMC)

JarLens computes AMC as the **average cyclomatic complexity across methods**. A size-based definition averages the number of instructions per method instead. Cyclomatic complexity is more useful for finding classes with consistently complex methods; for a size-based value, divide `totalInstructionCount` by `methodCount`.

For which classes and calls the coupling metrics count, see [Scope](../scope.md).
