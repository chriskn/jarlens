---
title: "Method metrics: cyclomatic complexity"
description: "Method-level metrics in JarLens: cyclomatic complexity, instruction count, loops and nesting, fan-in and fan-out."
---

# Method metrics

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
| **Kind** | what the method does, see [Method Kinds](../bytecode.md#method-kinds) |
| **ATFD** | fields of unrelated classes of the JAR that the method reads or writes, see [ATFD](#atfd) |
| **ATFD Resolved** | ATFD plus data reached through abstract accessors, see [ATFD Resolved](#atfd-resolved) |
| **Is Static** | the method is static (the descriptor doesn't show it) |
| **Has Body** | false for abstract and native methods (`Instructions` = 0) |
| **Is Generated** | the method is [generated](../bytecode.md#generated-methods) |
| **Enclosing Method** | for a lambda body: name and descriptor of the method of the same class that creates it (for nested lambdas, the outer lambda). For the methods of a Kotlin lambda compiled to a class, such as a suspend lambda: the method that creates the class. Sum a method's CC with its lambdas' through this column |
| **First Line** | smallest line number of the method in the source file |
| **Declaring Class** | the class the method was compiled into: the class itself, or the anonymous class (always merged into its host) or nested class (with `--merge-nested`) it comes from. One class can hold several methods with the same name and descriptor, such as the `run()` of two anonymous `Runnable`s; the declaring class tells them apart. `Declaring Class` in `violations.csv` and `declaringClass` in `violations.json` (method violations) |

The method kinds (`CONSTRUCTOR`, `GETTER`, `SETTER`, `FACTORY`, `DELEGATE`, `OTHER`) are defined in [How JarLens reads bytecode](../bytecode.md#method-kinds).

### ATFD

**Access To Foreign Data** (Lanza & Marinescu) counts the fields of unrelated classes that a class uses. A field counts if a method reads or writes it directly, or calls its [`GETTER` or `SETTER`](../bytecode.md#method-kinds). The getter and the setter of one field count once.

| Counted | Java | Kotlin |
|---------|------|--------|
| field through an accessor | `account.getOwner()`, `account.setOwner(o)`, record accessor, `map(Account::getOwner)` | `account.owner`, `lateinit var`, data class property and `componentN` |
| field directly | `account.balance` | `@JvmField` property |
| static state that is not final | `Account.openCount`, static getter | `object` `var`, companion `var`, top-level `var` and `lateinit var` |

Not counted:
- **Constants:** `static final` fields, enum constants, `const val`, and the `val`s of objects, companions and files.
- **Related classes:** the class itself, its nested, anonymous and local classes, its lambdas, and all their supertypes. An inner class reading its outer class, or a subclass reading an inherited field, is not foreign.
- **Outside the JAR:** JDK and library fields (`point.x`, `list.size()`).
- **Methods that are not plain accessors:** a getter with logic, a lazy-init getter, a custom Kotlin getter, `by lazy`, and calls through an interface or an abstract method, because the implementation is not known statically (see [ATFD Resolved](#atfd-resolved)).

Notes:
- **ATFD Classes** counts the classes declaring those fields. With `--merge-nested`, a foreign nested class counts as its top-level class.
- Classes removed with `--exclude` do not count, as for Ce.
- Kotlin extension functions in a file facade (`*Kt`) read their receiver's properties, which counts as foreign data.
- Lanza & Marinescu flag a God Class when `ATFD > 5`, `WMC ≥ 47` and `TCC < 1/3`. The rule can be applied with `ATFD` or with `ATFD Resolved`. The JarLens God Class violation is `WMC > 100`.

### ATFD Resolved

`ATFD Resolved` adds the data a class reaches through calls to interface or abstract methods whose implementations in the JAR are all plain getters or setters. On interface-heavy code this is most of the data access. `ATFD` itself does not include these calls.

- The implementations are the classes of the JAR (without excluded ones) that have the called type among their supertypes and declare the method with a body. If one has logic, or there is none, the call is not counted.
- The fields behind the implementations follow the ATFD rules above (constants, related classes, exclusions).
- **One implementation:** the call stands for its field, as a direct access would.
- **Several implementations:** the call reads one datum at run time, so it counts once, for the type declaring the abstract method. The getter and setter of one abstract property count once, as for a field.
- `ATFD Classes Resolved` counts the classes behind `ATFD Resolved`.

| Java | Kotlin | ATFD Resolved |
|------|--------|---------------|
| `node.getType()`, `Node` has one implementation with a plain getter | interface property with one implementation | its field |
| `shape.getName()`, two implementations with plain getters | `shape.name`, two implementations | 1 for `Shape` |
| `named.getName()`, the implementation computes the name | custom getter in the implementation | not counted |
