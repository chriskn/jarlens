---
title: "Scope: what JarLens analyzes"
description: "Which classes count in a JarLens analysis, and how the JDK, the Kotlin standard library, third-party libraries and fat JARs are treated."
---

# Scope

JarLens analyzes the classes of one JAR. Everything outside it is surrounding code: the JDK, the Kotlin standard library and third-party libraries. This page collects what is inside the analysis and what is not.

## Inside the JAR

The analysis covers the classes of the JAR after exclusions and merging. A library that is bundled into the JAR (a fat JAR, shaded or relocated packages) is part of it. Exclude such packages with `--exclude-package` if they are not the subject of the analysis.

Of a multi-release JAR only the base version is analysed: class files under `META-INF/versions` are left out, also a class that exists only there. `module-info` and `package-info` are no classes and are not analysed, so the annotations they carry are no dependencies. The table classes javac generates for a `switch` over an enum are not analysed either.\n\nClasses that cannot be read are skipped and reported as warnings. The summary lists the excluded and the skipped classes.

## Surrounding code

A dependency on a class outside the JAR is not an edge of the dependency graph. It does not enter Ca, Ce, CBO, instability, cycles, the DSM or the graph view. The surrounding classes a JAR uses are listed separately in [`external-dependencies`](reports/graph.md) and as `external` nodes.

The metrics that follow from this:

| Metric | Scope |
|---|---|
| Ce, Ca, CBO | classes of the JAR only |
| Instability | undefined when Ca = Ce = 0: nothing depends on the class and it depends on nothing inside the JAR |
| DIT | the superclass chain inside the JAR. A superclass outside the JAR counts as one level and its ancestors are not followed |
| RFC | the methods of the class and the calls to methods of the JAR |
| Fan-in, fan-out, distinct called classes | calls to and from methods of the JAR |
| ATFD | fields of classes of the JAR. Fields of the JDK and of libraries are not foreign data |
| Delegation | a delegate forwards to a class of the JAR. A call into the JDK or a library is not delegation |

Values are therefore smaller than those of a tool that follows the full class path, and a JAR that mostly wraps libraries shows low coupling.

## Excluded code

`--exclude-package` and `--exclude-class` remove classes completely: they appear in no metric, edge, cycle or list, and they count as surrounding code from then on. Exclusions are applied before nested classes are merged. The options are described in the [CLI reference](cli.md#exclude-code).

## Merged and filtered classes

**Named nested classes** (companion objects, data class helpers, sealed class variants) are merged into their parent only with `--merge-nested` (see the [CLI reference](cli.md#merge-nested-classes)).

**Always merged (regardless of flag):** anonymous classes, lambda classes and local classes (`MyClass$1`, `MyClass$myMethod$1`, `MyClass$1Helper`). They are implementation details and are merged into their nearest enclosing class (`Outer$Inner$1` merges into `Outer$Inner`). Merging them never changes dependencies on named nested classes.

**Always filtered (regardless of flag):** Kotlin compiler-generated artifacts whose bytecode structure inflates metrics with no real design information:

| Pattern | What it is | Why filtered |
|---|---|---|
| `$WhenMappings` | Ordinal lookup table for `when` on enums | `<clinit>` uses try/catch per enum constant, inflating CC artificially |
| `$$serializer` | kotlinx.serialization plugin output | 8 boilerplate methods (~15–23 WMC) per `@Serializable` class |
| `$DefaultImpls` | Java 7 compatibility holder for interface default methods | Static shim with no independent design meaning |

These filters are safe on Java JARs too — the patterns don't appear in Java bytecode, so the filter is a no-op.
