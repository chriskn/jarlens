---
title: "Code model and dependency graph"
description: "The JarLens data model and its JGraphT-based code graph of packages, classes and dependencies."
---

# Model

The `model` package holds plain data. It uses no ASM, no kaml and no serialization library, and JGraphT only in `model.graph`.

## Code graph

`model.graph` (JGraphT): packages and classes are nodes. Edges are `Contains`, `Nests`, `Inherits`, `DependsOn` (with its strength) and `PackageDependsOn` (class dependency counts between packages). Writers use typed queries (`dependenciesOf`, `dependentsOf`, `packageDependencies`, `outermostClassName`), never JGraphT types.

## Code

`model.code`: `Class`, `Method`, `Field`, `FieldRef`, `MethodCall`, `Package`, the kinds, `Visibility`, `TypeHierarchy` and the dependencies. Methods and fields are members of their class. `invokes` and `accesses` are relations between members.

## Metrics

`model.metrics`: `MetricMetadata`, `ValueDescriptor` and `MetricValues`. Every metric any output shows is in the registry with one level (method, class, package or JAR) and one category. Properties, classifications and relations are `ValueDescriptor`s, not metrics.

One calculator per category (`analysis.metrics`) computes each metric once. The result carries `methodValues`, `classValues`, `packageValues` and `jarValues`, and every output reads those values.

## Cycle components

`model.structure.CycleComponents` holds the tangles: strongly connected components of two or more packages or classes, with `Paths`, `ParentChildOnly`, the top hubs and the top back edges (see [Graph and cycle files](../reports/graph.md#cycle-components)). They feed the `Component` columns, the violations and the coupling and design scores. The DSM results `DsmLayers` and `DsmClusters` sit next to them.

## Findings and summary

- `model.findings`: `Violation` (with `suppressed` and `frameworkInstantiated`), `ViolationCatalog` and `HealthScores`. A suppressed violation stays in the catalog. The counts after the filter leave it out.
- `model.jar`: `JarContents` and `JarSummary`.
- `model.summary`: `ReportSummary` with its distributions.

## Thresholds

`model.thresholds`: `Threshold` (colors, acceptable, severity, healthPoints, classification) is data. `StepRule` and `Condition` with the text syntax in `RuleSyntax` express the rules. `SuppressionRules`, `ReviewCandidateRules`, `DistributionRules` and `SummaryListRules` hold the sections of the same names.

`default-thresholds.yaml` holds the defaults. `ThresholdLoader` (`analysis.thresholds`) reads it and the `--thresholds` file and merges per metric and part. `AnalysisResult.thresholds` carries the result, and violations, severities, health points, grades, colors and suppression read it. Judgment ids that are not registry metrics are listed in `ThresholdConfig.EXTRA_IDS`.
