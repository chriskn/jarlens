---
title: "Package metrics: Ca, Ce, instability, abstractness"
description: "Afferent and efferent coupling, instability, abstractness and distance from the main sequence of a package, as JarLens computes them."
---

# Package metrics

| Metric | Symbol | Description | Interpretation |
|--------|--------|-------------|----------------|
| **Afferent Coupling** | Ca | Number of class-to-class dependencies from classes in other packages into this package | Higher = more responsibility, harder to change |
| **Efferent Coupling** | Ce | Number of class-to-class dependencies from this package to classes in other packages | Higher = more fragile, depends on many things |
| **Instability** | I | `Ce / (Ca + Ce)` - Ratio of outgoing to total coupling | 0 = maximally stable, 1 = maximally unstable |
| **Abstractness** | A | Ratio of abstract classes to total classes | 0 = concrete, 1 = fully abstract |
| **Distance from Main Sequence** | D | `abs(A + I - 1)` - How far from ideal balance | 0 = ideal, >0.3 = problematic |
| **Relational Cohesion** | H | `(R + 1) / N`, R = dependencies between classes of the package, N = classes | <1.5 = low cohesion, >4.0 = high cohesion |
| **Data Class Share** | - | Share of classes that hold data: [kind](../bytecode.md#class-kinds) `DataClass` or `Record`, or Accessor Ratio ≥ 0.5, each class once; interfaces count in the denominator | high with A ≈ 0 and I ≈ 0 = data package (DTOs, domain model): the Zone of Pain is expected there |

### The Main Sequence

The **Main Sequence** is the ideal balance between abstractness and stability:

- **Zone of Pain** (I=0, A=0): Highly stable but concrete - rigid, hard to extend
- **Zone of Uselessness** (I=1, A=1): Abstract but unstable - no real implementation
- **Main Sequence** (A + I ≈ 1): Ideal balance - stable packages are abstract, unstable packages are concrete

**Good packages** have D < 0.3 (close to the main sequence).

### Interpreting Instability

- **I ≈ 0 (Stable)**: Package is depended upon by many, depends on few. Should be abstract (interfaces) to allow flexibility.
- **I ≈ 0.5 (Balanced)**: Moderate dependencies both ways.
- **I ≈ 1 (Unstable)**: Package depends on many, depended upon by few. Can be concrete (implementations).

**Examples:**
- Database utility package: Should be stable (I ≈ 0) and abstract (A ≈ 1)
- Main application entry point: Can be unstable (I ≈ 1) and concrete (A ≈ 0)
