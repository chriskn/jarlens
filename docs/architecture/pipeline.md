---
title: "Analysis pipeline"
description: "The stages and steps of the JarLens pipeline, the package of each, and what each produces."
---

# Pipeline

All stages run sequentially. A step lives in the package of its stage.

| Stage | Package | Steps | Produces |
|---|---|---|---|
| Read | `reader` | ReadJar | the entries and service files of the JAR |
| Parse | `parser`, `parser.asm` | ParseClasses | parsed classes (ASM): members, invokes, accesses, typed dependencies |
| Resolve | `parser.resolve` | ResolveClassKinds, ResolveMethodKinds, ResolveForeignData, ResolveFramework | class kinds, method kinds, foreign data (ATFD), framework instantiation |
| FilterAndMerge | `parser`, `parser.resolve` | MergeAnonymousClasses, DropKotlinArtifacts, ApplyExclusions, MergeNestedClasses, DropLocalClasses | the classes the reports show |
| Model | `analysis.graph` | BuildDomainModel, Inheritance, CallGraph, BuildCodeGraph, ExternalDependencies | packages and classes, DIT and NOC, method calls, the code graph, the classes outside the JAR that the JAR depends on |
| Structure | `analysis.structure` | PackageCycles, ClassCycles, PackageCycleCounts, ClassCycleCounts, DsmLayers, DsmClusters | cycles and the DSM orderings |
| Metrics | `analysis.metrics` | MethodValues, ClassValues, PackageValues, JarValues | the value of every registry metric, per level |
| Components | `analysis.components` | CycleComponents | the tangles of packages and classes: strongly connected components with hubs and back edges |

Components runs after Metrics because hubs need Ca and Ce, and the order of back edges needs the instability.

The rules of the Resolve and FilterAndMerge stages are described in [How JarLens reads bytecode](../bytecode.md).

## Entry and judgment

`JarAnalyzer` (`analysis.run`) is the entry. It runs the pipeline that `AnalysisPipeline` builds, assembles the `AnalysisResult` and hands it to `Judgment`.

The judgment is a second step on the result (`analysis.judgment`):

1. `ViolationDetector` finds the violations and `ViolationSuppression` marks those that are expected for the kind of class.
2. `HealthScoreCalculator` counts the violations, so it runs after the detector.
3. `ReportSummaryCalculator` builds the summary: provenance, counts, top lists, the distributions (`DistributionCalculator`, `Percentiles`) and the review candidates (`ReviewCandidateCalculator`).

`RunInfo` carries what the analysis cannot know by itself and the summary reports: the tool version, the option files and `--top`.
