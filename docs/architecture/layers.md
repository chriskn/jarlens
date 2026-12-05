---
title: "Packages and layers"
description: "The package layers of the JarLens code base and the architecture rules that keep them apart."
---

# Packages and layers

## Layers

```
Main → cli → export, analysis → parser, reader → filter → pipeline → model
```

A layer is used only from above. One door goes sideways: `export` reads the class `analysis.AnalysisResult` (and its nested classes) and no other class of `analysis`.

Packages form no cycle at any level, except that a package and its direct children may depend on each other. This is why the entry `JarAnalyzer` is in `analysis.run` and not in the root of `analysis`. The rules and the tests that hold them are listed under [Quality gates](../development/quality-gates.md).

Libraries are confined to the packages that need them: ASM in `reader` and `parser`, JGraphT in `model.graph` and `analysis`, kaml in `ThresholdLoader`, Apache POI in `export.table.excel` and kotlinx.html in `HtmlReportGenerator`.

## Package tree

```
src/main/kotlin/com/github/chriskn/jarlens/
├── Main.kt                   # entry point
├── cli/                      # AnalyzeCommand (options), progress reporting
├── reader/                   # ReadJarStep
├── parser/                   # ParseClassesStep, ParseOptions, ParsedClass, BodyShape, DependencyWeights
│   ├── asm/                  # ClassInfoVisitor, DependencyVisitor, TypeConverter, SignatureTypes
│   └── resolve/              # kind, foreign data and framework resolvers, ClassMerger, NestNames
├── filter/                   # ExclusionFilter
├── pipeline/                 # Step, Stage, Pipeline, PipelineRunner, ResultKey, Results
├── analysis/                 # AnalysisResult, RunInfo, AnalysisStep
│   ├── run/                  # JarAnalyzer (entry), AnalysisPipeline
│   ├── graph/                # Model stage: DomainModel, ClassAnalyzer, CodeGraphs, ExternalDependencies
│   ├── structure/            # cycles, TarjanScc; dsm/ for DSM layers and clusters
│   ├── metrics/              # MetricsStage and the calculators
│   ├── components/           # CycleComponentCalculator
│   ├── judgment/             # Judgment, ViolationDetector, ViolationSuppression, HealthScoreCalculator
│   ├── summary/              # summary, review candidate and distribution calculators
│   └── thresholds/           # ThresholdLoader
├── model/                    # plain data: code, jar, graph, structure, metrics, findings, summary, thresholds
└── export/                   # ReportWriter and the writers
    ├── table/                # row definitions and MetricText; csv/ and excel/
    ├── json/                 # JsonReportWriter
    └── html/                 # HtmlReportGenerator; graph/ and dsm/ for its data
```

Resources: `default-thresholds.yaml`, `framework-annotations.txt` and `version.properties` in `src/main/resources`.
