---
title: "Thresholds for violations and health scores"
description: "How JarLens judges metrics: default thresholds for complexity, coupling and cohesion, severities, and how to override them with a YAML file."
---

# Thresholds

Every judgment in the reports (colors, violations and their severity, health points, grades, the data holder rule, which violations are expected for a kind of class, which classes are complex classes) comes from a threshold. The defaults are bundled in the JAR; [`default-thresholds.yaml`](https://github.com/chriskn/jarlens/blob/main/src/main/resources/default-thresholds.yaml) lists them with comments. They are heuristic values, not validated against independent data. Override some of them with `--thresholds`:

```bash
java -jar jarlens-<version>.jar -i myapp.jar --thresholds my-thresholds.yaml -o reports/
```

```yaml
# my-thresholds.yaml: a metric id, and the parts to change
weightedMethodsPerClass:
  acceptable: "<= 80"                       # above 80: god class (default 50)
  severity: [">= 160: HIGH", ">= 120: MEDIUM", "else: LOW"]
accessorRatio:
  classification: [">= 0.6: DATA_HOLDER"]
lcom4:
  colors: ["> 4: HIGH", "> 2: MEDIUM", "else: LOW", "missing: NONE"]
```

A threshold has up to five parts, all optional:

| Part | Meaning |
|---|---|
| `colors` | the color of a value: `NONE`, `LOW`, `MEDIUM`, `HIGH` (the names say how large a value is, not whether that is good) |
| `acceptable` | one condition. A value outside it is a violation |
| `severity` | `LOW`, `MEDIUM`, `HIGH` or `CRITICAL`, asked only for a violation |
| `healthPoints` | the points a value adds to a health score |
| `classification` | a label: a grade, or `DATA_HOLDER` |

A rule is a list of steps checked in order. The first step that holds wins. A step is `"<condition>: <outcome>"` with the condition `> n`, `>= n`, `< n`, `<= n`, `between a and b` (both ends included), `equals n` or `else`. `"missing: <outcome>"` covers a value that is undefined. `acceptable` is one condition without an outcome.

Merge rules: a metric the file does not name keeps its defaults. Of a metric the file names, the parts it gives replace the default parts as a whole and the other parts stay. An unknown metric id, an unknown part, a malformed rule, an unknown color or severity, broken YAML or a missing file stops the run with a message that names the file, before any report is written.

## Suppression

A violation that is true but expected for the kind of class is not dropped: it stays in `violations.*` with a reason, and the summary counts it in `raw` but leaves it out of `afterFilter` (see [Suppressed violations](reports/violations.md#suppressed-violations)). The rules are the `suppression:` section next to the metric ids. A part you name replaces the default part as a whole. An empty list switches that rule off.

```yaml
suppression:
  godClass:
    kinds: [DataClass, Record, Enum, Annotation, Synthetic, Companion]   # reason kind:<Kind>
    maxCbo: "<= -1"                  # rule:wmc-cbo, off by default; "<= 15" suppresses a big class with CBO of 15 or less
  lowCohesionClass:
    kinds: [DataClass, Record, Enum, Object, Companion, FileFacade, Synthetic]
    entityAnnotations: [Entity, Embeddable, DynamoDbBean, JsonProperty, Serializable]   # rule:entity-accessors
  highCouplingClass:
    kinds: [Synthetic]
  unstablePackage:
    afferent: "equals 0"             # a leaf package: nobody depends on it ...
    efferent: ">= 1"                 # ... and it depends on something (reason leaf-package)
  dataPackage:
    share: ">= 0.5"                  # Data Class Share of a data package
  highComplexityMethod:
    generatedMethods: true           # a generated method is not reported (reason generated-method)
```

The class kinds are those of the `Kind` column (see [Class Kinds](bytecode.md#class-kinds)). An unknown kind, rule or part, a wrong shape and a malformed condition stop the run with a message that names the file, the rule and the part. `rule:entity-accessors` also needs the accessor ratio of a data holder (`accessorRatio` above) and one of the `entityAnnotations` among the framework reasons of the class.

## List lengths

Five numbers decide what a list holds. A part you name replaces the default part. Each is a whole number from 1, except `complexAndWidelyUsedMinWmc`, which starts at 0.

```yaml
summaryLists:
  zoneOfPainMinClasses: 5       # Zone of Pain leaves out packages of fewer classes
  mostDependentMinClasses: 3    # Packages with most dependencies leaves out packages of fewer classes
  topCriticalCount: 10          # entries of topCritical in the violation catalog
  complexAndWidelyUsedMinWmc: 0         # Complex and widely used leaves out classes of a lower WMC (0: no minimum)
  complexAndWidelyUsedTangleFactor: 2   # Complex and widely used: impact times this for a class in a class tangle (1: off)
```

A file without the section uses the defaults shown here.

## Dominant method and broad classes

The summary lists classes that deserve a human look: a pre-selection, never a verdict. The rules are data in the thresholds. A part you name replaces the default part.

```yaml
reviewCandidates:
  maxMethodCc: ">= 20"        # a dominant method: the most complex method of the class ...
  topMethodCc: ">= 15"        # ... whose top method has this complexity ...
  topMethodMaxLocals: ">= 16" # ... and number of local variable slots pass the flat switch filter
  wmc: ">= 100"               # a broad class: this many weighted methods ...
  methodCount: ">= 40"        # ... in this many methods
```

The parts `topMethodCc` and `topMethodMaxLocals` make the flat switch filter: a method with a high complexity but few local variable slots is a table of cases, not tangled logic. Their old names `hotspotMethodCc` and `hotspotMaxLocals` are still read, with a warning on stderr. A file that names an old and its new name stops the run.

See [Dominant method and broad classes](reports/summary.md#dominant-method-and-broad-classes). Unknown parts (also `rows`, which `--top` replaced) and a malformed condition stop the run with a message that names the file and the part.

## Distributions

The percentiles of the summary and their population. A part you name replaces the default part.

```yaml
distributions:
  logicKinds: [Class, Object, FileFacade, Abstract]   # the classes the class metrics are taken over
  methodExclude: [lambda, generated, getter, setter, bodiless]   # kept out of the method population
  minN: 30            # fewer entities than this: the population is flagged small (lowN)
  confidence: 0.95    # level of every interval, above 0 and below 1
```

`methodExclude` takes `lambda`, `generated`, `bodiless` (abstract and native), `constructor`, `getter`, `setter`, `factory` and `delegate`. The default keeps constructors. The limit of a metric is the `acceptable` range of `weightedMethodsPerClass`, `couplingBetweenObjects` and `cyclomaticComplexity`. Remove it and the metric has no limit and no shares. An unknown kind or method type, a `minN` below 1 and a `confidence` outside 0 to 1 stop the run with a message that names the file and the part. See [Distributions](reports/summary.md#distributions). `minN` 30 is a convenience, not a statistical limit.
