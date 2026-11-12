# 🔍 Jarlens

**JAR Lens** - A powerful static analysis tool for Java/Kotlin bytecode that reveals architectural insights, coupling metrics, and circular dependencies in your compiled JARs.

[![Java 21+](https://img.shields.io/badge/Java-21%2B-orange.svg)](https://www.oracle.com/java/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3.0-purple.svg)](https://kotlinlang.org/)

> **Warning**
> Jarlens is 100% LLM generated and only reviewed and tested from a Product Owner perspective. 
No guarantees for anything.

## 🎯 What is Jarlens?

Jarlens analyzes compiled Java/Kotlin bytecode to provide deep insights into your codebase architecture:

- 📊 **Package & Class Metrics** - Coupling (Ca/Ce), Instability, Distance from Main Sequence, Abstractness
- 🔄 **Cycle Detection** - Find circular dependencies at package and class level
- 🗺️ **Interactive Visualizations** - DSM (Dependency Structure Matrix), graph views, treemaps, scatter plots
- 📈 **Health Scores** - LCOM4 cohesion, complexity metrics, inheritance depth (DIT/NOC)
- 📤 **Multiple Export Formats** - HTML (interactive), JSON, CSV, Excel, LLM-optimized JSON

**Perfect for:**
- Architecture reviews and refactoring planning
- Identifying problematic coupling and circular dependencies
- Code quality gates in CI/CD pipelines
- Generating documentation for legacy codebases
- Feeding analysis data to LLMs for architectural insights

## 🚀 Quick Start

### Prerequisites

- Java 21 or higher
- A compiled JAR file to analyze

### Installation

```bash
git clone https://github.com/yourusername/jarlens.git
cd jarlens
./gradlew shadowJar
# JAR will be at: build/libs/jarlens-0.6.1-all.jar
```

### Basic Usage

```bash
# Analyze a JAR and generate an interactive HTML report
java -jar jarlens.jar -i myapp.jar -o output/

# Open output/report.html in your browser to explore results
```

## 📖 Usage Examples

### Generate All Report Types

```bash
java -jar jarlens.jar \
  -i myapp.jar \
  -o reports/ \
  --for-all
```

**Generates:**

**Human reports:**
- `report.html` - Interactive HTML report
- `metrics.xlsx` - Excel workbook with all metrics
- `packages.csv` - Package metrics CSV
- `classes.csv` - Class metrics CSV
- `methods.csv` - Method metrics CSV (one row per method)
- `metrics-legend.csv` - Description of every column of `packages.csv`, `classes.csv` and `methods.csv`
- `package-cycles.txt` - Package cycle details
- `class-cycles.txt` - Class cycle details

**App report:**
- `app-data.json` - Structured JSON for tools/automation

**LLM report:**
- `analysis.json` - LLM-optimized JSON with recommendations

### Analyze Specific Audiences

```bash
# Human-readable reports (default if no --for specified)
# Generates: report.html, metrics.xlsx, packages.csv, classes.csv, methods.csv, metrics-legend.csv, package-cycles.txt, class-cycles.txt
java -jar jarlens.jar -i myapp.jar --for human -o output/

# Machine-readable JSON for CI/CD pipelines
# Generates: app-data.json
java -jar jarlens.jar -i myapp.jar --for app -o output/

# LLM-optimized JSON with architectural recommendations
# Generates: analysis.json
java -jar jarlens.jar -i myapp.jar --for llm -o output/
```

### Server-Optimized Mode (for Large JARs)

For very large JARs (e.g., Hibernate, Spring Boot fat JARs), use server mode to split data into lazy-loaded chunks. **Note:** `--server` flag only affects `--for human` reports.

```bash
java -jar jarlens.jar \
  -i large-app.jar \
  -o reports/ \
  --for human \
  --server
```

**Creates:**
- `index.html` - HTML template (loads data dynamically)
- `data/packages.json` or `data/packages.json.gz` - Package metrics (compressed if >5KB)
- `data/classes.json` or `data/classes.json.gz` - Class details
- `data/graph.json` or `data/graph.json.gz` - Cytoscape graph data
- `data/dsm.json` or `data/dsm.json.gz` - DSM matrix
- `data/cycles.json` or `data/cycles.json.gz` - Cycle information

Files over 5KB are automatically gzip-compressed to reduce size.

**To view:** Start a local HTTP server in the output directory:
```bash
cd reports/
python -m http.server 8000
# Open http://localhost:8000 in browser
```

### Filter Unwanted Code

Exclude generated code, test utilities, or third-party packages from analysis:

```bash
# Exclude by package prefix
java -jar jarlens.jar \
  -i myapp.jar \
  --exclude-package com.generated \
  --exclude-package com.sun.proxy \
  --exclude-package org.springframework \
  -o reports/

# Exclude by class pattern (supports * wildcard)
java -jar jarlens.jar \
  -i myapp.jar \
  --exclude-class '*$Builder' \
  --exclude-class '*Test' \
  --exclude-class '*Mock*' \
  -o reports/

# Combine both
java -jar jarlens.jar \
  -i myapp.jar \
  --exclude-package com.generated \
  --exclude-class '*$*$*' \
  -o reports/
```

`--exclude-class` patterns support only `*` as a wildcard; every other character (`.`, `$`, `[`, `?`, ...) matches literally. Exclusions are applied before `--merge-nested`, so a pattern such as `*$Builder` also works together with `--merge-nested`, and with `--merge-nested` the nested classes of an excluded class are excluded too. Excluded classes are removed completely: they don't appear in any metric, edge or cycle.

### Merge Inner Classes

Simplify the report by merging nested/inner classes with their parent:

```bash
java -jar jarlens.jar \
  -i myapp.jar \
  --merge-nested \
  -o reports/
```

This merges named nested classes — companion objects, data class helpers, sealed class variants — into their parent. Without this flag, each nested class appears as a separate row in the report.

**Always merged (regardless of flag):** anonymous classes, lambda classes and local classes (`MyClass$1`, `MyClass$myMethod$1`, `MyClass$1Helper`). They are implementation details and are merged into their nearest enclosing class (`Outer$Inner$1` merges into `Outer$Inner`). Merging them never changes dependencies on named nested classes.

**Always filtered (regardless of flag):** Kotlin compiler-generated artifacts whose bytecode structure inflates metrics with no real design information:

| Pattern | What it is | Why filtered |
|---|---|---|
| `$WhenMappings` | Ordinal lookup table for `when` on enums | `<clinit>` uses try/catch per enum constant, inflating CC artificially |
| `$$serializer` | kotlinx.serialization plugin output | 8 boilerplate methods (~15–23 WMC) per `@Serializable` class |
| `$DefaultImpls` | Java 7 compatibility holder for interface default methods | Static shim with no independent design meaning |

These filters are safe on Java JARs too — the patterns don't appear in Java bytecode, so the filter is a no-op.

> **Note for Kotlin projects:** recommend running with `--merge-nested` so companion objects and sealed class variants are attributed to their parent class. Without the flag they appear as separate classes (e.g., `MyClass$Companion` with its own Ca/Ce), which can mislead coupling analysis.

### View Version

```bash
java -jar jarlens.jar --version
# Output: 0.6.1
```

### View Help

```bash
java -jar jarlens.jar --help
```

## 📊 What You Get

### Interactive HTML Report

The HTML report is a self-contained file (works offline) with these sections:

#### 1. Summary Dashboard
- **Overview Cards**: Total packages, classes, methods, lines of code
- **Health Score**: Overall codebase health (0-10 scale)
- **Cycle Count**: Number of circular dependencies found
- **Quick Stats**: Average metrics across packages

#### 2. Package Metrics Table
- **Sortable Columns**: Click any header to sort by that metric
- **Color-Coded Cells**: Red (problematic) → Yellow (warning) → Green (healthy)
- **Search & Filter**: Find specific packages quickly
- **Expandable Rows**: Click package name to see all classes inside
- **Metric Tooltips**: Hover over column headers for metric explanations

**Columns:**
- Package Name
- Classes Count
- Ca (Afferent Coupling)
- Ce (Efferent Coupling)
- Instability (I)
- Abstractness (A)
- Distance from Main Sequence (D)
- Relational Cohesion (H)
- Cycles (count of cycles this package participates in)

#### 3. Interactive Dependency Graph
- **Cytoscape.js Visualization**: Drag, zoom, pan to explore
- **Layout Algorithms**: 
  - Force-directed (default) - Natural clustering
  - Hierarchical (dagre) - Top-down flow
  - Circular - Arrange in circle
  - Concentric - Rings by metric
- **Color Coding**: Nodes colored by selected metric (instability, coupling, health)
- **Search**: Type to highlight matching packages
- **Export**: Download as PNG image
- **Fullscreen Mode**: Maximize graph for detailed exploration

#### 4. DSM (Dependency Structure Matrix)
- **Interactive Matrix**: Shows all package-to-package dependencies
- **Multiple Orderings**:
  - Alphabetical - Sorted by package name
  - Layered - Topological sort (minimize feedback arcs)
  - Clustered - Group tightly coupled packages
- **Cycle Highlighting**: Red cells indicate circular dependencies
- **Zoom Controls**: Scale matrix for large codebases
- **Canvas Rendering**: Smooth performance even for 1000+ packages
- **Tooltips**: Hover over cell to see dependency details

#### 5. Cycles Analysis
- **Package Cycles**: Circular dependencies between packages
- **Class Cycles**: Circular dependencies between classes
- **Expandable Details**: Click to see full cycle path
- **Impact Assessment**: Number of classes involved
- **Severity Indicators**: Color-coded by cycle length

#### 6. Class Details Table
- **All Classes**: Complete list with drill-down
- **Per-Class Metrics**: DIT, NOC, CBO, LCOM4, RFC, WMC
- **Dependency Breakdown**: See what each class depends on
- **Method List**: Expand to see all methods and their calls

### JSON Output (--for app → app-data.json)

Structured JSON for tool integration and automation. Abbreviated:

```json
{
  "timestamp": "2026-11-11T14:00:00Z",
  "totalPackages": 42,
  "totalClasses": 387,
  "cycleCount": 3,
  "packages": [
    {
      "name": "com.myapp.service",
      "afferentCoupling": 8,
      "efferentCoupling": 12,
      "instability": 0.6,
      "relationalCohesion": 2.4,
      "classes": [
        {
          "name": "com.myapp.service.UserService",
          "weightedMethodsPerClass": 35,
          "lackOfCohesionOfMethods4": 1,
          "tightClassCohesion": null,
          "cycleCount": 1,
          "methods": [
            { "name": "findUser", "cyclomaticComplexity": 4, "instructionCount": 52,
              "loopCount": 1, "maxLoopNestingDepth": 1, "fanIn": 3, "fanOut": 2 }
          ]
        }
      ]
    }
  ],
  "packageDependencies": [{ "from": "com.myapp.service", "to": "com.myapp.repository", "classCount": 5 }],
  "cycles": [["com.myapp.repository", "com.myapp.service", "com.myapp.repository"]]
}
```

Undefined values are `null` (see [N/A values](#na-values)).

### LLM-Optimized JSON (--for llm → analysis.json)

Analysis results plus a violation catalogue with impact and suggestions. Top-level sections: `metadata`, `summary`, `health` (four 0-100 scores with grades), `violations` (summary, by category, by package, top critical), `packages` (package, class and method metrics with violations), `dependencies` and `cycles` (package and class cycles with severity).

> **Note:** for large JARs this file is big (Hibernate: ~190 MB) and doesn't fit an LLM context yet. The report structure will be reworked in a later release.

### CSV Output (--for human → packages.csv, classes.csv, methods.csv)

`packages.csv` (one row per package), `classes.csv` (one row per class) and `methods.csv` (one row per method) contain a header row followed by data rows only, so they load directly into spreadsheet tools, pandas or R. Every column is described in `metrics-legend.csv` (`File, Column, Description`). Numbers use `.` as decimal separator; undefined values are written as `N/A`.

`packages.csv` ends with `Instability, Abstractness, Distance, Cycles` and `classes.csv` with `Cycles`, the same values as in the HTML report. `Cycles` is the number of cycles in `package-cycles.txt` or `class-cycles.txt` that the package or class is part of.

`methods.csv` columns: `Package, Class, Method, Descriptor, Visibility, Is Lambda, Kind, Cyclomatic Complexity, Instructions, Loops, Max Loop Nesting, Switch Cases, Max Stack, Max Locals, Parameters, Fan-In, Fan-Out, Coupling, Distinct Called Classes, ATFD`. Use it to tell one large flat `switch` (high CC, many Switch Cases) from one tangled method (high CC, nested loops, few cases). A large JAR has tens of thousands of rows (Hibernate: ~76,000).

### Excel Output (--for human → metrics.xlsx)

Multi-sheet workbook automatically generated with human reports:
- **Summary** - Overview dashboard with statistics
- **Packages** - Package-level metrics
- **Classes** - Class-level metrics  
- **Methods** - One row per method, with numeric metric cells, an autofilter and a frozen header row
- **Dependencies** - All dependencies with types
- **Cycles** - Circular dependency details

### Text Output (--for human → package-cycles.txt, class-cycles.txt)

Human-readable lists of all detected cycles (see [Cycles](#cycles)), one closed path per line:

**package-cycles.txt:**
```
Package-Level Circular Dependencies
============================================================

Total package cycles detected: 2

com.myapp.repository -> com.myapp.service -> com.myapp.repository
com.myapp.model -> com.myapp.util -> com.myapp.model
```

`class-cycles.txt` has the same layout with fully qualified class names.

## 📐 Metrics Reference

### Package-Level Metrics

| Metric | Symbol | Description | Interpretation |
|--------|--------|-------------|----------------|
| **Afferent Coupling** | Ca | Number of class-to-class dependencies from classes in other packages into this package | Higher = more responsibility, harder to change |
| **Efferent Coupling** | Ce | Number of class-to-class dependencies from this package to classes in other packages | Higher = more fragile, depends on many things |
| **Instability** | I | `Ce / (Ca + Ce)` - Ratio of outgoing to total coupling | 0 = maximally stable, 1 = maximally unstable |
| **Abstractness** | A | Ratio of abstract classes to total classes | 0 = concrete, 1 = fully abstract |
| **Distance from Main Sequence** | D | `abs(A + I - 1)` - How far from ideal balance | 0 = ideal, >0.3 = problematic |
| **Relational Cohesion** | H | `(R + 1) / N`, R = dependencies between classes of the package, N = classes | <1.5 = low cohesion, >4.0 = high cohesion |

#### The Main Sequence

The **Main Sequence** is the ideal balance between abstractness and stability:

- **Zone of Pain** (I=0, A=0): Highly stable but concrete - rigid, hard to extend
- **Zone of Uselessness** (I=1, A=1): Abstract but unstable - no real implementation
- **Main Sequence** (A + I ≈ 1): Ideal balance - stable packages are abstract, unstable packages are concrete

**Good packages** have D < 0.3 (close to the main sequence).

#### Interpreting Instability

- **I ≈ 0 (Stable)**: Package is depended upon by many, depends on few. Should be abstract (interfaces) to allow flexibility.
- **I ≈ 0.5 (Balanced)**: Moderate dependencies both ways.
- **I ≈ 1 (Unstable)**: Package depends on many, depended upon by few. Can be concrete (implementations).

**Examples:**
- Database utility package: Should be stable (I ≈ 0) and abstract (A ≈ 1)
- Main application entry point: Can be unstable (I ≈ 1) and concrete (A ≈ 0)

### Class-Level Metrics

| Metric | Description | Good Range | Interpretation |
|--------|-------------|------------|----------------|
| **DIT** | Depth of Inheritance Tree - how many ancestors | 2-5 | <2 = no reuse, >5 = too complex |
| **NOC** | Number of Children - direct subclasses | 0-10 | >10 = god class or over-abstraction |
| **CBO** | Coupling Between Objects - distinct classes this class uses **or** is used by (union of Ca and Ce). The outgoing-only count is the `Ce` column | <20 | >20 = high coupling, fragile |
| **LCOM4** | Lack of Cohesion in Methods v4 - connected components of methods linked by shared instance fields or calls | 1-3 | 1 = perfect cohesion, >4 = split class |
| **TCC** | Tight Class Cohesion - share of method pairs using a common instance field. N/A without instance fields or with fewer than 2 methods | >0.5 | <0.2 = low cohesion |
| **RFC** | Response For Class - total methods that can be called | <50 | >50 = complex, hard to test |
| **Constructors / Getters / Setters / Factories / Delegates** | Number of methods of each [kind](#method-kinds). Kotlin data class `componentN` and `copy` are not counted | - | - |
| **Accessor Ratio** | Getters + setters over behavioural methods (methods with a body; constructors, `<clinit>`, lambdas and Kotlin data class methods excluded). N/A without behavioural methods | - | close to 1 = data holder |
| **Delegation Ratio** | Delegates over behavioural methods. N/A without behavioural methods | - | close to 1 = facade or wrapper |
| **ATFD** | Access To Foreign Data - distinct fields of unrelated classes of the JAR that the class reads or writes, directly or through getters and setters. See [ATFD](#atfd) | ≤5 | >5 with WMC ≥ 47 and TCC < 1/3 = God Class (Lanza & Marinescu) |
| **ATFD Classes** | distinct classes whose fields make up ATFD | - | - |
| **WMC** | Weighted Methods per Class - sum of cyclomatic complexity of the class's methods (compiler-generated bridge/synthetic methods excluded, lambda bodies included) | <50 | >50 = complex class |

#### Interpreting LCOM4

LCOM4 counts the number of connected components in a class:

- **LCOM4 = 1**: Perfect cohesion - all methods use related fields
- **LCOM4 = 2**: Two distinct responsibilities - consider splitting
- **LCOM4 ≥ 4**: Multiple unrelated responsibilities - definitely split

**Example:**
```java
class UserManager {
    // Component 1: User CRUD
    User findUser(String id) { ... }
    void saveUser(User u) { ... }
    
    // Component 2: Email sending (unrelated!)
    void sendEmail(String to) { ... }
}
// LCOM4 = 2, should split into UserRepository and EmailService
```

#### Interpreting DIT

- **DIT = 0-1**: No inheritance, may miss abstraction opportunities
- **DIT = 2-3**: Good use of inheritance
- **DIT = 4-5**: Deep hierarchy, still manageable
- **DIT > 5**: Too deep, hard to understand behavior

### Health Score Calculation

The overall health (0-100) is the average of four component scores (each 0-100):

| Component | Inputs and points |
|---|---|
| **Coupling** | average package instability (10-50), average class CBO (5-30), number of package cycles (0, 1-2, 3+: 20/10/0) |
| **Complexity** | average class WMC (10-40), average method CC (10-40), maximum class WMC (<50: 20, <100: 10, else 0) |
| **Cohesion** | average LCOM4 (10-60), average relational cohesion H (1.5-4.0: 40, 1.0-1.5: 25, <1.0: 10, >4.0: 20) |
| **Design quality** | share of packages in cycles (0 %: 40, <10 %: 30, <20 %: 15, else 0) + average distance from the main sequence D (<0.2: 60, <0.4: 40, <0.6: 20, else 10; 30 if no package has coupling data) |

Grades: 90+ excellent, 70+ good, 50+ acceptable, below 50 poor. Violation totals count each finding once.

### Dependency Types

Each class-to-class edge has the strongest type found between the two classes (INHERITANCE > COMPOSITION > ANNOTATION > DEPENDENCY):

| Type | Created by | Example |
|------|-----------|---------|
| **INHERITANCE** | `extends` / `implements` | `class Dog extends Animal` |
| **COMPOSITION** | field type, including generic type arguments | `List<Order> orders` |
| **ANNOTATION** | annotation on a class, field, method or parameter (any retention) | `@Entity class User` |
| **DEPENDENCY** | method calls, field access, `new`, casts, `instanceof`, class literals, method references, parameter/return/`throws` types and generic signatures of methods, catch types | `User find(UserId id) throws NotFound` |

Only classes inside the analyzed JAR count; dependencies on the JDK and third-party libraries are ignored.

### Cycles

Cycles are derived from the strongly connected components ("tangles") of the dependency graph. For every edge inside a tangle, the shortest cycle through that edge is reported, so every cyclic edge and every package or class in a tangle appears in at least one listed cycle. The result doesn't depend on the order of classes in the JAR. Each cycle is a closed path starting at its alphabetically first node, e.g. `a -> b -> a`; its length is the number of distinct nodes.

### N/A Values

Some metrics are undefined for some classes or packages. They are written as `N/A` in CSV, Excel and HTML and as `null` in JSON:

- **Instability** when Ca = Ce = 0 (nothing depends on it and it depends on nothing inside the JAR)
- **TCC** when the class has no instance fields or fewer than 2 methods
- **Accessor Ratio** and **Delegation Ratio** when the class has no behavioural methods (interfaces with only abstract methods, classes with only constructors)
- **Distance from the main sequence** when instability is N/A

LCOM4 is 1 for classes without instance fields (no state to split).

### Method Metrics

| Metric | Description |
|--------|-------------|
| **Cyclomatic complexity** | 1 + conditional branches + catch clauses + switch cases. `finally`/`synchronized` handlers and switch gaps are not counted. Known limitation: a `switch` on a String is counted twice (javac compiles it to two switches) |
| **Instructions** | bytecode instructions |
| **Loops / Max Loop Nesting** | loops (backward jumps grouped by loop header) and their deepest nesting |
| **Max Stack / Max Locals** | JVM operand stack depth and local variable slots |
| **Switch Cases** | cases of `tableswitch`/`lookupswitch` instructions; default branch and tableswitch gaps are not counted |
| **Fan-in / Fan-out** | calls from / to other methods inside the JAR; calls to inherited methods are attributed to the declaring class |
| **Distinct Called Classes** | distinct classes inside the JAR that the method calls, excluding its own class |
| **Is Lambda** | the method is the compiled body of a lambda (`lambda$...`), not a declared method |
| **Kind** | what the method does, see [Method Kinds](#method-kinds) |
| **ATFD** | fields of unrelated classes of the JAR that the method reads or writes, see [ATFD](#atfd) |

#### Method Kinds

The kind comes from the **bytecode shape** of the method, never from its name. The same rules apply to Java and Kotlin. Anything that does not match exactly is `OTHER`: a getter with a side effect, a setter with validation, a fluent setter (`return this`), a method with two calls.

| Kind | Rule | Java example | Kotlin example |
|------|------|--------------|----------------|
| `CONSTRUCTOR` | `<init>` | `Foo() {}` | `class Foo(val x: Int)` |
| `GETTER` | returns one field of its own class, nothing else | `int getX() { return x; }`, record accessor | `val x`, `var x`, `lateinit var x`, `object` and companion properties, top-level properties |
| `SETTER` | stores its only parameter in one field of its own class, nothing else | `void setX(int x) { this.x = x; }` | `var x` (the compiler-inserted parameter null check is ignored) |
| `FACTORY` | creates and returns an instance of **another** type, from parameters, fields and constants | `static Shape circle() { return new Circle(); }` | `fun circle(): Shape = Circle()` |
| `DELEGATE` | forwards to exactly one instance method of another class **of the JAR**, nothing else | `int run(int x) { return svc.run(x); }` | `class X(svc: Svc) : Svc by svc`, `fun run(x: String) = svc.run(x)` |
| `OTHER` | everything else | `getX() { return x > 0 ? x : 0; }`, `name.trim()`, `static Foo of() { return new Foo(); }` | custom getter or setter, `by lazy`, companion `create()` returning the outer class, `list.toList()` |

Notes:
- Calls into the JDK or libraries are not delegation (`name.trim()`, `list.size()`), and neither are static calls. Delegation depends on the JAR boundary: a library that wraps its own types heavily shows higher delegation ratios.
- Creating the own type is not a factory, so Java `static Foo of()` and a Kotlin companion `create()` are `OTHER`.
- Kotlin delegated properties (`by lazy`, `Delegates.observable`) are `OTHER`.
- A Kotlin data class and a Java record with the same properties get the same counts and ratios: `componentN` and `copy` are skipped.
- Constructors of merged anonymous and local classes count for the host class, like method count and WMC.

#### ATFD

**Access To Foreign Data** (Lanza & Marinescu) counts the fields of unrelated classes that a class uses. A field counts if a method reads or writes it directly, or calls its [`GETTER` or `SETTER`](#method-kinds). The getter and the setter of one field count once.

| Counted | Java | Kotlin |
|---------|------|--------|
| field through an accessor | `account.getOwner()`, `account.setOwner(o)`, record accessor, `map(Account::getOwner)` | `account.owner`, `lateinit var`, data class property and `componentN` |
| field directly | `account.balance` | `@JvmField` property |
| static state that is not final | `Account.openCount`, static getter | `object` `var`, companion `var`, top-level `var` and `lateinit var` |

Not counted:
- **Constants:** `static final` fields, enum constants, `const val`, and the `val`s of objects, companions and files.
- **Related classes:** the class itself, its nested, anonymous and local classes, its lambdas, and all their supertypes. An inner class reading its outer class, or a subclass reading an inherited field, is not foreign.
- **Outside the JAR:** JDK and library fields (`point.x`, `list.size()`).
- **Methods that are not plain accessors:** a getter with logic, a lazy-init getter, a custom Kotlin getter, `by lazy`, and calls through an interface or an abstract method, because the implementation is not known statically.

Notes:
- **ATFD Classes** counts the classes declaring those fields. With `--merge-nested`, a foreign nested class counts as its top-level class.
- Classes removed with `--exclude` do not count, as for Ce.
- Kotlin extension functions in a file facade (`*Kt`) read their receiver's properties, which counts as foreign data.
- Lanza & Marinescu flag a God Class when `ATFD > 5`, `WMC ≥ 47` and `TCC < 1/3`. The JarLens God Class violation is still `WMC > 50`.

---

## 🆕 Changes in 0.6.1

`packages.csv` and the Packages sheet now include `Abstractness`, `Distance` and `Cycles`, and `classes.csv` and the Classes sheet include `Cycles`, as in the HTML report. `app-data.json` packages gain `abstractness` and `distance`. The new columns are appended at the end; all other columns and values are unchanged.

## 🆕 Changes in 0.6.0

0.6.0 adds new metrics and outputs. **All 0.5.0 metrics and their values are unchanged**, so 0.5.0 and 0.6.0 numbers are comparable. New columns are appended at the end of `classes.csv` and the Classes sheet. See the [CHANGELOG](CHANGELOG.md) for details.

- **Per-method export:** `methods.csv` and a "Methods" sheet in `metrics.xlsx`, one row per method, with switch cases, distinct called classes and a lambda flag as new method metrics.
- **[Method kinds](#method-kinds):** every method is a `CONSTRUCTOR`, `GETTER`, `SETTER`, `FACTORY`, `DELEGATE` or `OTHER`, from its bytecode shape, for Java and Kotlin. Per class: the count of each kind, plus the Accessor Ratio and Delegation Ratio.
- **[ATFD](#atfd):** Access To Foreign Data per method and per class, plus ATFD Classes, the third metric of the Lanza & Marinescu God Class rule (with WMC and TCC). The God Class violation itself is unchanged (`WMC > 50`).
- The HTML reports are unchanged.

## 🆕 Changes in 0.5.0

0.5.0 fixes 22 bugs found in a review of 0.4.1 ([details](JARLENS_ANALYSIS.md)). **Numbers from 0.4.x are not comparable with 0.5.0.** The most visible changes:

- More dependencies: method signatures, `throws`, generics, method references, annotations and class literals now create edges, so Ca/Ce/CBO/I and cycles change for most classes.
- Cycles are complete and deterministic (see [Cycles](#cycles)); 0.4.x listed an order-dependent subset with malformed paths.
- Package Ca/Ce/I are identical in every output format.
- Instruction count includes calls, field access and object creation; cyclomatic complexity no longer counts `finally`/`synchronized` handlers or switch gaps.
- Bridge, accessor and other compiler-generated methods are no longer counted in method counts, WMC and RFC; calls to inherited methods are kept.
- LCOM4 links methods that call each other; TCC is N/A without instance fields; static fields don't count for cohesion.
- `maxNestingDepth` is replaced by `loopCount` and `maxLoopNestingDepth`.
- CSV descriptions moved to `metrics-legend.csv`; the health score has no placeholder points.

## ⚙️ Metric Design Decisions

These decisions reflect deliberate tradeoffs — documented here so future changes are made with the same intent.

### Constructor Handling

**Public, non-synthetic constructors are counted as methods for size and API surface metrics.**

| Metric | Constructors included? | Rationale |
|--------|------------------------|-----------|
| `publicMethodCount` (NPM) | ✅ Yes | A public constructor is part of the class's public interface |
| `weightedMethodsPerClass` (WMC) | ✅ Yes | Constructor body is real, executable complexity |
| `totalInstructionCount` / `averageMethodComplexity` | ✅ Yes | Constructor instructions count as class size |
| `lackOfCohesionOfMethods4` (LCOM4) | ❌ No | Constructors assign all fields → would make every class look perfectly cohesive |
| `tightClassCohesion` (TCC) | ❌ No | Same reason as LCOM4 — cohesion should measure behavioral method relationships only |

**Which constructors are excluded entirely:**
- `isSynthetic = true` — Kotlin/Java compiler-generated constructors (e.g., serialization, delegation)
- Descriptor contains `DefaultConstructorMarker` — Kotlin default-parameter constructor overloads

### averageMethodComplexity (AMC)

Jarlens computes AMC as **average cyclomatic complexity across methods**, not as average instruction count (which is what ckjm's AMC measures per Bansiya & Davis 2002).

The cyclomatic complexity definition is more useful for the goal of identifying classes with consistently complex methods. If you need a size-based metric, use `totalInstructionCount / methodCount`.

### Scope: DIT, RFC, Ce, CBO

Jarlens only tracks classes and calls **within the analyzed JAR**. External dependencies (JDK, Kotlin stdlib, third-party libraries) are not part of the coupling graph.

| Metric | jarlens scope | ckjm scope |
|--------|--------------|------------|
| `depthOfInheritance` (DIT) | Walks superclass chain within the JAR only | Walks full JDK hierarchy — enums get DIT=2 (Object→Enum→Class), jarlens gives DIT=1 |
| `responseForClass` (RFC) | Methods in class + internal method calls only | Also counts all JDK calls |
| `efferentCoupling` (Ce) | Unique jar-internal classes this class depends on | Also counts JDK coupling |
| `couplingBetweenObjects` (CBO) | Union of Ca + Ce (jar-internal only) | ≈ Ce only (follows C&K original) |

This design keeps metrics focused on the architecture you control. If two jarlens numbers look lower than ckjm, the difference is almost always stdlib coupling.

