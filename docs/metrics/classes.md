---
title: "Class metrics: WMC, CBO, LCOM4, DIT, RFC"
description: "Class-level metrics in JarLens: weighted methods per class, coupling between objects, lack of cohesion (LCOM4), TCC, inheritance depth and more."
---

# Class metrics

| Metric | Description | Good Range | Interpretation |
|--------|-------------|------------|----------------|
| **DIT** | Depth of Inheritance Tree - how many ancestors | 2-5 | <2 = no reuse, >5 = too complex |
| **NOC** | Number of Children - direct subclasses | 0-10 | >10 = god class or over-abstraction |
| **CBO** | Coupling Between Objects - distinct classes this class uses **or** is used by (union of Ca and Ce). The outgoing-only count is the `Ce` column | <20 | >20 = high coupling, fragile |
| **LCOM4** | Lack of Cohesion in Methods v4 - connected components of methods linked by shared instance fields or calls | 1-3 | 1 = perfect cohesion, >4 = split class |
| **TCC** | Tight Class Cohesion - share of method pairs using a common instance field. Undefined without instance fields or with fewer than 2 methods | >0.5 | <0.2 = low cohesion |
| **RFC** | Response For Class - total methods that can be called | <50 | >50 = complex, hard to test |
| **Constructors / Getters / Setters / Factories / Delegates** | Number of methods of each [kind](../bytecode.md#method-kinds). Kotlin data class `componentN` and `copy` are not counted | - | - |
| **Accessor Ratio** | Getters + setters over behavioural methods: methods with a body, without constructors, `<clinit>`, lambdas and [generated methods](../bytecode.md#generated-methods). Undefined without behavioural methods | - | close to 1 = data holder |
| **Delegation Ratio** | Delegates over behavioural methods. Undefined without behavioural methods | - | close to 1 = facade or wrapper |
| **ATFD** | Access To Foreign Data - distinct fields of unrelated classes of the JAR that the class reads or writes, directly or through getters and setters. See [ATFD](methods.md#atfd) | ≤5 | >5 with WMC ≥ 47 and TCC < 1/3 = God Class (Lanza & Marinescu) |
| **ATFD Classes** | distinct classes whose fields make up ATFD | - | - |
| **ATFD Resolved / ATFD Classes Resolved** | ATFD plus data reached through interface or abstract accessors whose implementations are all plain. See [ATFD Resolved](methods.md#atfd-resolved) | - | ≥ ATFD |
| **Kind** | The kind of the class, derived from the bytecode. See [Class Kinds](../bytecode.md#class-kinds) | - | - |
| **Generated Methods** | compiler-generated methods, including synthetic ones that are not in Method Count. See [Generated Methods](../bytecode.md#generated-methods) | - | - |
| **Framework Instantiated** | how a framework creates the class, e.g. `services;spi-factory`, `annotation:Path`. Empty if not detected. See [Framework Instantiated](../bytecode.md#framework-instantiated) | - | set with Ca = 0 = used by the framework, not unused |
| **WMC** | Weighted Methods per Class - sum of cyclomatic complexity of the class's methods (compiler-generated bridge/synthetic methods excluded, lambda bodies included) | <=100 | >100 = god class |

The rules for `Kind`, `Generated Methods` and `Framework Instantiated` are described in [How JarLens reads bytecode](../bytecode.md#class-kinds).

### Interpreting LCOM4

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

### Interpreting DIT

- **DIT = 0-1**: No inheritance, may miss abstraction opportunities
- **DIT = 2-3**: Good use of inheritance
- **DIT = 4-5**: Deep hierarchy, still manageable
- **DIT > 5**: Too deep, hard to understand behavior
