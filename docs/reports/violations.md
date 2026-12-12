---
title: "Violations report"
description: "The violations JarLens reports: columns, severities, circular dependencies, and suppressed findings for data classes and generated code."
---

# Violations

One row per violation: `ID, Type, Severity, Category, Package, Class, Method, Descriptor, Declaring Class, Class Kind, Metric, Value, Threshold, Unit, Title, Cycle, Suppressed, Framework Instantiated`. For a circular dependency, `ID` is the id of its [cycle component](graph.md#cycle-components) (`PKGSCC_nnn`, `CLSSCC_nnn`), `Value` its size and `Cycle` its hubs (joined with semicolons, an array in JSON, empty for other violations). There is one such violation per component, not one per path (the paths stay in `package-cycles.txt`). Package tangles are CRITICAL from 3 packages, HIGH for 2, MEDIUM for a package with its direct sub-packages. Class tangles are MEDIUM within one package, HIGH from 3 classes across packages, never CRITICAL, and an outer class with only its nested classes has none (severities are the thresholds `packageComponentSize`, `packageParentChildComponent`, `classComponentWithinPackage`, `classComponentAcrossPackages`). `Suppressed` is explained [below](#suppressed-violations), and `Framework Instantiated` lists how a framework creates the class (joined with semicolons, an array in JSON). The entity files carry no violations. Join on `Class` and `Method` (and `Descriptor`, which tells overloads apart).

## Suppressed violations

`Suppressed` holds the reason a violation is expected for the kind of class, and is empty for a finding:

| Reason | Violation | When |
|---|---|---|
| `kind:<Kind>` | `GOD_CLASS`, `LOW_COHESION_CLASS`, `HIGH_COUPLING_CLASS` | the class is of a kind that rule names (a data class, record, enum, ...) |
| `rule:wmc-cbo` | `GOD_CLASS` | WMC is over its limit but CBO is at most `maxCbo`: a big class that is not coupled. Off by default (`maxCbo: "<= -1"`) |
| `rule:entity-accessors` | `LOW_COHESION_CLASS` | a framework entity (`annotation:Entity`, `DynamoDbBean`, ...) with the accessor ratio of a data holder |
| `generated-method` | `HIGH_COMPLEXITY_METHOD` | the method is generated (data class, record and enum members) |
| `leaf-package` | `UNSTABLE_PACKAGE` | nobody depends on the package (Ca = 0) and it depends on something (Ce of 1 or more) |

A suppressed violation stays in the file, so nothing is lost and the filter can be audited. Only `-ep` and `-ec` remove a class. The summary counts `godClasses`, `highCouplingClasses`, `lowCohesionClasses` and `complexMethods` twice: `raw` is every violation of the type and `afterFilter` leaves out the suppressed ones. `largestClasses` and `topMethods` skip a class whose God class violation, or a method whose complexity violation, is suppressed, and the section `suppressedInTopLists` says how many were passed over. The rules are the `suppression:` section of the [thresholds](../thresholds.md#suppression).
