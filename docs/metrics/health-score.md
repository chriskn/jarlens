---
title: "Health score: coupling, complexity, cohesion, design"
description: "How JarLens turns metrics into a 0-100 health score from four component scores for coupling, complexity, cohesion and design."
---

# Health score

The overall health (0-100) is the average of four component scores (each 0-100):

| Component | Inputs and points |
|---|---|
| **Coupling** | average package instability (10-50), average class CBO (5-30), share of the classes in class tangles, without the tangles of an outer class and its nested classes (under 10 %: 20, under 20 %: 15, under 35 %: 10, under 50 %: 5, else 0). |
| **Complexity** | average class WMC (10-40), average method CC (10-40), maximum class WMC (<50: 20, <100: 10, else 0) |
| **Cohesion** | average LCOM4 (10-60), average relational cohesion H (1.5-4.0: 40, 1.0-1.5: 25, <1.0: 10, >4.0: 20) |
| **Design quality** | share of the packages in package components, without a package and its direct sub-packages (under 10 %: 40, under 40 %: 30, under 60 %: 20, under 80 %: 10, else 0) + average distance from the main sequence D (<0.2: 60, <0.4: 40, <0.6: 20, else 10; 30 if no package has coupling data) |

Grades: 90+ excellent, 70+ good, 50+ acceptable, below 50 poor. Violation totals count each finding once, after the filter: a [suppressed violation](../reports/violations.md#suppressed-violations) is not counted, and a cycle component is one violation however many paths it holds. The shares are reported as `Class Tangle Percent` and `Package Component Percent` in the summary. The limits are heuristic values, not validated against independent data.
