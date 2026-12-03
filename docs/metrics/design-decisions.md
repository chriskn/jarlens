# Design decisions

These decisions reflect deliberate tradeoffs — documented here so future changes are made with the same intent.

## Constructor Handling

**Public, non-synthetic constructors are counted as methods for size and API surface metrics.**

| Metric | Constructors included? | Rationale |
|--------|------------------------|-----------|
| `publicMethodCount` (NPM) | ✅ Yes | A public constructor is part of the class's public interface |
| `weightedMethodsPerClass` (WMC) | ✅ Yes | Constructor body is real, executable complexity |
| `totalInstructionCount` / `averageMethodComplexity` | ✅ Yes | Constructor instructions count as class size |
| `lackOfCohesionOfMethods4` (LCOM4) | ❌ No | Constructors assign all fields → would make every class look perfectly cohesive |
| `tightClassCohesion` (TCC) | ❌ No | Same reason as LCOM4 — cohesion should measure behavioral method relationships only |

**Which constructors are excluded entirely** is described in [How JarLens reads bytecode](../bytecode.md#constructors).

## averageMethodComplexity (AMC)

JarLens computes AMC as **average cyclomatic complexity across methods**, not as average instruction count (which is what ckjm's AMC measures per Bansiya & Davis 2002).

The cyclomatic complexity definition is more useful for the goal of identifying classes with consistently complex methods. If you need a size-based metric, use `totalInstructionCount / methodCount`.

## Scope: DIT, RFC, Ce, CBO

JarLens only tracks classes and calls **within the analyzed JAR**. External dependencies (JDK, Kotlin stdlib, third-party libraries) are not part of the coupling graph.

| Metric | JarLens scope | ckjm scope |
|--------|--------------|------------|
| `depthOfInheritance` (DIT) | Walks superclass chain within the JAR only | Walks full JDK hierarchy — enums get DIT=2 (Object→Enum→Class), jarlens gives DIT=1 |
| `responseForClass` (RFC) | Methods in class + internal method calls only | Also counts all JDK calls |
| `efferentCoupling` (Ce) | Unique jar-internal classes this class depends on | Also counts JDK coupling |
| `couplingBetweenObjects` (CBO) | Union of Ca + Ce (jar-internal only) | ≈ Ce only (follows C&K original) |
