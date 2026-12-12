---
title: "Architecture overview"
description: "How JarLens is built: a pipeline of stages from reading the JAR to metrics, judgment and report writers."
---

# Architecture overview

JarLens is a pipeline of stages and steps with typed results. Each step names what it needs and what it produces. The runner checks the order before it runs anything and then runs the stages one after another. The report writers only read the finished `AnalysisResult`.

```
JAR → Read → Parse → Resolve → FilterAndMerge → Model → Structure → Metrics → Components → AnalysisResult → Judgment → writers
```

- [Pipeline](pipeline.md): the stages and what each produces.
- [Model](model.md): the data the stages build and the writers read.
- [Packages and layers](layers.md): the package tree and the dependency rules.

## Writers

One writer per format, selected with `--format`. The table writers share the format-neutral row definitions in `export.table`: `PackageRows`, `ClassRows`, `MethodRows`, `ViolationRows`, `DependencyRows`, `CycleComponentRows`, `NodeRows`, `SyntheticMethodRows` and `SummaryReport` define each column once, and CSV, Excel and JSON follow them. The legend lists the same definitions. `MetricText` rounds a ratio to three decimals for all formats, and `ExcelCells` writes every value as a typed, formatted cell.

The HTML writer produces the folder report: the data as scripts in `report/data/` and the pages, which are built from `report-ui/` and packed into the jar. The summary and the violations files carry their own `schemaVersion` in JSON.

Writers compute nothing: the summary, the health scores, the violations and the cycle components come from the pipeline and are attached to the `AnalysisResult`.

## Errors

`AnalysisResult` is sealed (`Success`, `Failure`). A step reports a failure with `StepFailure`, and the runner turns it into `PipelineRun.Failed`. Invalid options, a faulty `--thresholds` or `--framework-annotations` file end the run with a message and a non-zero exit code before any report is written. A class that cannot be read is skipped with a warning in the result.

The run reports progress through `ProgressReporter`. There is no logging framework.
