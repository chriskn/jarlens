# Changelog

## 0.6.1 – Main Sequence and Cycles in CSV and Excel

Patch release: the CSV, Excel and JSON outputs now contain the package and class columns that only the HTML report showed. All 0.6.0 values are unchanged.

### Output changes
- **`packages.csv` and the "Packages" sheet:** `Abstractness`, `Distance` and `Cycles` are appended after `Instability`. They show the values of the HTML report, which were missing from the CSV and Excel output so far. `Cycles` is the number of package cycles the package is part of.
- **`classes.csv` and the "Classes" sheet:** `Cycles` is appended after `ATFD Classes`, the number of class cycles the class is part of (as in the HTML report and `cycleCount` in `app-data.json`).
- **`app-data.json`:** packages gain `abstractness` and `distance` (`null` when instability is undefined).
- All existing columns and fields keep their position and values.

## 0.6.0 – Method Kinds and ATFD

New metrics for role and God Class analysis: per-method export, method kinds and ATFD (feature requests 2.2, 2.3 and 2.1).

0.5.0 and 0.6.0 numbers **are comparable**: all 0.5.0 metrics and their values are unchanged. This was checked on hibernate-core 7.3, where the following match 0.5.0 exactly:
- `packages.csv`;
- the 0.5.0 columns of `classes.csv`;
- both cycle files;
- every 0.5.0 field of `app-data.json` and `analysis.json`.

The HTML reports are unchanged.

### Output changes
- **New file `methods.csv` and new "Methods" sheet in `metrics.xlsx`** (after "Classes"): one row per method.
  - **Columns:** package, class, method, descriptor, visibility, lambda flag, kind, CC, instructions, loops, max loop nesting, switch cases, max stack, max locals, parameters, fan-in, fan-out, coupling, distinct called classes and ATFD.
  - **Sheet:** numeric cells, an autofilter and a frozen header row.
  - **Which methods:** synthetic methods are not listed (excluded since 0.5.0). Lambda bodies are listed, with `Is Lambda` set to true.
- **`classes.csv` and the "Classes" sheet:** nine columns are appended after `NOC`: `Constructors`, `Getters`, `Setters`, `Factories`, `Delegates`, `Accessor Ratio`, `Delegation Ratio`, `ATFD` and `ATFD Classes`. All existing columns keep their position.
- **`metrics-legend.csv`** describes every new column.
- **`app-data.json`:**
  - Methods gain `declaringClass`, `isLambda`, `kind`, `switchCaseCount`, `distinctCalledClasses` and `atfd`.
  - Classes gain `constructorCount`, `getterCount`, `setterCount`, `factoryCount`, `delegateCount`, `accessorRatio`, `delegationRatio`, `atfd` and `atfdClasses`.
- **`analysis.json`:**
  - Methods gain `isLambda` and `kind`, and their metrics gain `switchCaseCount`, `distinctCalledClasses` and `atfd`.
  - Class metrics gain the same nine fields as in `app-data.json`.
- **JSON method lists:** the same methods are listed as in 0.5.0.

### New metrics
- **Per method:**
  - `Switch Cases`: cases of `tableswitch` and `lookupswitch` instructions, without the default branch and tableswitch gaps.
  - `Distinct Called Classes`: distinct classes of the JAR the method calls, excluding its own class.
  - `Is Lambda`: the method is the compiled body of a lambda.
  - `Kind` and `ATFD`, see below.
- **Method kinds:**
  - Every method is classified from its bytecode shape, never from its name, as `CONSTRUCTOR`, `GETTER`, `SETTER`, `FACTORY`, `DELEGATE` or `OTHER`.
  - Java and Kotlin are classified alike: record accessors, Kotlin properties including `lateinit`, `object`, companion and top-level properties, and class delegation with `by`. Kotlin parameter null checks are ignored.
  - A factory creates and returns an instance of another type. A delegate forwards to exactly one instance method of another class of the JAR.
  - See [Method Kinds](README.md#method-kinds) for the rules.
- **Per class, from the kinds:**
  - `Constructors`, `Getters`, `Setters`, `Factories` and `Delegates`.
  - `Accessor Ratio` (getters and setters) and `Delegation Ratio` (delegates), both over behavioural methods: methods with a body, without constructors, `<clinit>` and lambdas. Both are `N/A` (`null` in JSON) for a class without behavioural methods.
  - Kotlin data class `componentN` and `copy` are not counted, so a data class and a record with the same properties match.
- **ATFD (Access To Foreign Data, Lanza & Marinescu):**
  - `ATFD` per class: the distinct fields of unrelated classes of the JAR that the class reads or writes, directly or through getters and setters. `ATFD Classes`: the classes declaring those fields. `ATFD` per method as well.
  - Not counted:
    - `static final` fields: constants, enum constants, and Kotlin `object` and companion `val`s;
    - the class's own nest (its nested, anonymous and local classes and its lambdas) and all their supertypes;
    - fields outside the JAR;
    - fields of classes removed with `--exclude`, as for Ce.
  - With `--merge-nested`, a foreign nested class counts as its top-level class.
  - See [ATFD](README.md#atfd) for the rules.
- **God Class:** the violation is unchanged (`WMC > 50`). The Lanza & Marinescu rule (`ATFD > 5`, `WMC ≥ 47`, `TCC < 1/3`) can be applied to the exported columns.

### Fixes
- The `Coupling` description said "Fan-In + Fan-Out". It is Fan-Out / (Fan-In + Fan-Out).

### Docs
- **CBO:** the CSV legend, Excel and HTML tooltips, and the code docs now define CBO as the union of Ca and Ce: classes that use this class or are used by it. The outgoing-only count is the `Ce` column. The calculation and thresholds are unchanged.
- **README:**
  - The scope section no longer mentions the removed `DependencyFilter`.
  - New sections Method Kinds and ATFD, with Java and Kotlin examples.
  - New rows in the class and method metric tables, the `methods.csv` columns, and a 0.6.0 summary.

### Known limitations
- **ATFD counts only plain getters and setters.** These are not counted:
  - getters with logic, such as lazy initialization or default values;
  - custom Kotlin getters and `by lazy` properties;
  - accessors called through an interface or an abstract method.

  On six real JARs, 29–49% of the calls to `get*` and `is*` methods of other JAR classes are counted.
- **Kotlin extension functions** in a file facade (`*Kt`) read their receiver's properties, which counts as foreign data.
- **Kotlin default values:** field accesses in `$default` stubs and default-argument constructors are not counted, like their complexity.
- **Delegation depends on the JAR boundary:** a library that wraps its own types heavily shows higher delegation ratios.

### Performance
- **Runtime:** hibernate-core 7.3 (7,256 classes, 76,581 methods) with `--for-all` takes 40 s instead of 35 s.
- **Heap:** unchanged. Both versions run with `-Xmx1200m`, because the Methods sheet is streamed to disk while it is written.
- **Output sizes** on hibernate-core:

  | File | 0.5.0 | 0.6.0 |
  |---|---|---|
  | `methods.csv` | - | 15.8 MB |
  | `metrics.xlsx` | 1.8 MB | 7.9 MB |
  | `app-data.json` | 65.5 MB | 92.9 MB |
  | `analysis.json` | 179 MB | 200 MB |

## 0.5.0 – Correct Numbers

0.4.1 and 0.5.0 numbers are **not comparable**. Expect lower WMC, LCOM4 and violation counts, higher instruction counts, and a lower health score.

### Breaking output changes
- `packages.csv` and `classes.csv` contain only the header and data rows. Column descriptions moved to the new `metrics-legend.csv`.
- Method nesting depth is replaced by `loopCount` and `maxLoopNestingDepth` in `app-data.json` and `analysis.json`.
- TCC is `N/A` (CSV, Excel, HTML) or `null` (JSON) for classes without instance fields or with fewer than 2 methods.
- Cognitive complexity was removed. Max Stack and Max Locals were added to all formats and to the HTML report.

### Metric fixes
- **Instructions:** invoke, field, type and invokedynamic instructions are now counted.
- **Synthetic methods:** bridge methods, accessors, `$default` stubs and enum `$values` are excluded. Lambda bodies are still counted.
- **Cyclomatic complexity:**
  - `finally`, `synchronized` and multi-catch no longer inflate CC.
  - Switch counts only real cases.
  - A switch on `String` is still double-counted (known limitation).
- **LCOM4:** methods that call each other are linked, and only instance fields count.
- **Inherited calls:** calls to inherited methods and interface defaults are attributed to the declaring type, so fan-in, fan-out and RFC are fuller.
- **Package Ca/Ce:** only cross-package dependencies are counted, and `app-data.json`, the `--server` report and tooltips now agree with the CSV.
- **Dependencies:**
  - Signature, generic, method-reference and annotation types are now recorded.
  - The hard-coded `java/`, `kotlin/` and similar filter is gone, so JARs that live in those namespaces are analysed.
  - Field access is no longer recorded as a method call.
- **Cycles:**
  - Cycle detection uses SCCs and reports the shortest cycle per cyclic edge.
  - Paths are closed correctly. They no longer read `a -> z -> z`.
  - Cycle length counts distinct nodes.
  - Class cycle membership is now filled in `app-data.json`.
- **Anonymous and local classes:** they merge into their nearest enclosing named class. Named nested classes keep their own edges without `--merge-nested`.
- **Exclusions:** `--exclude-*` globs match literally. Patterns like `Foo[Impl` no longer crash, and exclusion runs before the nested merge.
- **Health score:**
  - Design quality is computed from real data, so it can now be low.
  - Violations are no longer double-counted in the totals.
  - An unreachable cohesion scoring branch is fixed.
- **Performance:** the HTML report's cycle columns are now indexed by node.

### Docs
- The README has updated metric definitions and a "Changes in 0.5.0" section.

### Known gap
- The size of the LLM report is deferred to the report-structure refactor.
