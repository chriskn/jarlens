# How JarLens reads bytecode

JarLens reads the class files of a JAR and derives its facts mainly from the bytecode shape: access flags, instructions, descriptors and the `kotlin.Metadata` annotation. Names matter only for nested, anonymous and compiler-generated classes. The rules on this page decide how classes and methods are classified and which dependencies exist. The metrics built on them are described under [Metrics](metrics/index.md).

## Dependency types

Each class-to-class edge has the strongest type found between the two classes (INHERITANCE > COMPOSITION > ANNOTATION > DEPENDENCY):

| Type | Created by | Example |
|------|-----------|---------|
| **INHERITANCE** | `extends` / `implements` | `class Dog extends Animal` |
| **COMPOSITION** | field type, including generic type arguments | `List<Order> orders` |
| **ANNOTATION** | annotation on a class, field, method or parameter (any retention) | `@Entity class User` |
| **DEPENDENCY** | method calls, field access, `new`, casts, `instanceof`, class literals, method references, parameter/return/`throws` types and generic signatures of methods, catch types | `User find(UserId id) throws NotFound` |

Only classes inside the analyzed JAR count; dependencies on the JDK and third-party libraries are ignored.

## Merged and filtered classes

**Named nested classes** are merged into their parent only with `--merge-nested` (see the [CLI reference](cli.md)).

**Always merged (regardless of flag):** anonymous classes, lambda classes and local classes (`MyClass$1`, `MyClass$myMethod$1`, `MyClass$1Helper`). They are implementation details and are merged into their nearest enclosing class (`Outer$Inner$1` merges into `Outer$Inner`). Merging them never changes dependencies on named nested classes.

**Always filtered (regardless of flag):** Kotlin compiler-generated artifacts whose bytecode structure inflates metrics with no real design information:

| Pattern | What it is | Why filtered |
|---|---|---|
| `$WhenMappings` | Ordinal lookup table for `when` on enums | `<clinit>` uses try/catch per enum constant, inflating CC artificially |
| `$$serializer` | kotlinx.serialization plugin output | 8 boilerplate methods (~15–23 WMC) per `@Serializable` class |
| `$DefaultImpls` | Java 7 compatibility holder for interface default methods | Static shim with no independent design meaning |

These filters are safe on Java JARs too — the patterns don't appear in Java bytecode, so the filter is a no-op.

## Class Kinds

`Kind` comes from the access flags, the superclass and `kotlin.Metadata`. The first rule that matches wins:

| Kind | Rule | Example |
|------|------|---------|
| `Annotation` | `ACC_ANNOTATION` | `@interface Marker`, `annotation class Marker` |
| `Interface` | `ACC_INTERFACE` | Java and Kotlin interfaces |
| `Enum` | `ACC_ENUM` | `enum Color`, `enum class Color` |
| `Record` | superclass `java.lang.Record` | `record Point(int x, int y)` |
| `FileFacade` | `kotlin.Metadata` kind 2, 4 or 5 | `ApplicationKt` (top-level functions and properties), `@JvmMultifileClass` facades and their parts |
| `Synthetic` | `kotlin.Metadata` kind 3, or `ACC_SYNTHETIC` | Kotlin lambda classes, `$WhenMappings`, javac switch maps |
| `Companion` | Kotlin class held by its outer class in a `static final` field named like it | `companion object`, `companion object Factory` |
| `Object` | Kotlin class with a `public static final INSTANCE` of its own type | `object Registry`, `data object Empty` |
| `DataClass` | Kotlin class with `component1()` and a `copy` returning its own type | `data class Point(val x: Int)` |
| `Abstract` | `ACC_ABSTRACT` | abstract and sealed classes |
| `Class` | everything else | |

The Kotlin kinds need `kotlin.Metadata`, so a Java singleton with an `INSTANCE` field stays a `Class`. Anonymous and synthetic classes are merged into their host, so `Synthetic` rarely appears in `classes.csv`. With `--merge-nested` a merged class keeps the kind of its top-level class. In `violations.csv` and `violations.json`, a violation of a class or method carries the kind (`Class Kind`, `classKind`), so file facades, companions and data classes can be told apart in the violation lists. Method violations also carry the method's JVM descriptor (`Descriptor`) and its declaring class (`Declaring Class`, since 0.7.1), which tell overloads and methods of merged classes apart.

## Generated Methods

A method is generated when it is:
- synthetic or a bridge, including Kotlin `$default` stubs, but not a lambda body;
- `componentN()`, `copy` returning the own type, or `copy$default` of a `DataClass`;
- `equals`, `hashCode` or `toString` of a `DataClass` or `Record`, also when written by hand;
- the static `values()` or `valueOf(String)` of an `Enum`.

Generated methods are not behavioural, so they don't lower the Accessor Ratio: a Kotlin data class or a record with plain properties has Accessor Ratio 1.0. WMC and Method Count are unchanged. `Generated Methods` counts all of them per class, including synthetic methods, which are not in Method Count or `methods.csv`.

## Framework Instantiated

Classes that a framework creates often have Ca = 0, although they are used. `Framework Instantiated` lists why a class is created by a framework, in this order:

| Reason | Detection |
|--------|-----------|
| `services` | listed in a `META-INF/services` file of the JAR |
| `spi-factory` | returned by a public method of a `services` class (interfaces and abstract classes too) |
| `bean` | returned by a `@Bean` or `@Produces` method |
| `annotation:<Name>` | the first [framework annotation](cli.md#framework-annotations) on the class, then its methods, then its fields, e.g. `annotation:Component`, `annotation:Path`, `annotation:JsonProperty` |

At most one `annotation:` reason is reported: the column is evidence that a framework creates the class, not a list of its annotations. Nested classes inherit nothing (the `$Builder` of a `@Component` is not flagged); with `--merge-nested` the reasons of nested classes are united into the top-level class. Excluded classes are not reported and create nothing.

Known limitation: classes registered in code (Spring default strategies, Ktor `install(...)`, class names in configuration files) leave no trace in bytecode and are not detected. On library JARs the column therefore marks few classes; its target is application code.

## Method Kinds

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

## Constructors

**Which constructors are excluded entirely:**
- `isSynthetic = true` — Kotlin/Java compiler-generated constructors (e.g., serialization, delegation)
- Descriptor contains `DefaultConstructorMarker` — Kotlin default-parameter constructor overloads
