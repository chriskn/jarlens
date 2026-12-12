---
title: "Sources and related work"
description: "The publications behind the JarLens metrics (Chidamber and Kemerer, McCabe, Martin, Lanza and Marinescu) and related tools for Java and Kotlin bytecode, coupling, cycles and software metrics."
---

# Sources and related work

The metrics of JarLens follow these publications. Where JarLens deviates, the metric page says so. The thresholds and the health score are JarLens' own.

| Metric or method | Source |
|---|---|
| WMC, DIT, NOC, CBO, RFC | Chidamber and Kemerer (1994) |
| Cyclomatic complexity | McCabe (1976) |
| Ca, Ce, instability, abstractness, distance from the main sequence, relational cohesion | Martin (2002) |
| LCOM4 | Hitz and Montazeri (1995) |
| TCC | Bieman and Kang (1995) |
| ATFD and the God Class rule (ATFD, WMC, TCC) | Lanza and Marinescu (2006) |
| Strongly connected components (tangles, cycle components) | Tarjan (1972) |

## References

- Bieman, J. M., Kang, B.-K.: Cohesion and reuse in an object-oriented system. Proceedings of the ACM Symposium on Software Reusability, 259-262, 1995. [doi:10.1145/223427.211856](https://doi.org/10.1145/223427.211856)
- Chidamber, S. R., Kemerer, C. F.: A metrics suite for object oriented design. IEEE Transactions on Software Engineering 20(6), 476-493, 1994. [doi:10.1109/32.295895](https://doi.org/10.1109/32.295895)
- Hitz, M., Montazeri, B.: Measuring coupling and cohesion in object-oriented systems. Proceedings of the International Symposium on Applied Corporate Computing, Monterrey, 1995.
- Lanza, M., Marinescu, R.: Object-Oriented Metrics in Practice. Springer, 2006. [doi:10.1007/3-540-39538-5](https://doi.org/10.1007/3-540-39538-5)
- Martin, R. C.: Agile Software Development: Principles, Patterns, and Practices. Prentice Hall, 2002.
- McCabe, T. J.: A complexity measure. IEEE Transactions on Software Engineering SE-2(4), 308-320, 1976. [doi:10.1109/TSE.1976.233837](https://doi.org/10.1109/TSE.1976.233837)
- Tarjan, R.: Depth-first search and linear graph algorithms. SIAM Journal on Computing 1(2), 146-160, 1972. [doi:10.1137/0201010](https://doi.org/10.1137/0201010)

## Related tools

- [jdeps](https://docs.oracle.com/en/java/javase/21/docs/specs/man/jdeps.html): the JDK tool that lists the dependencies of class files.
- [Sonargraph](https://www.hello2morrow.com/products/sonargraph): architecture checks and cycle metrics.
- [JArchitect](https://www.jarchitect.com/) and [NDepend](https://www.ndepend.com/): coupling metrics and dependency graphs for Java and .NET.
- [jQAssistant](https://jqassistant.org/): a graph database model of a code base.
- [Emerge](https://github.com/glato/emerge): dependency graph visualization.
- [CK](https://github.com/mauricioaniche/ck): Chidamber and Kemerer metrics from Java source code.
- [Understand](https://scitools.com/): metrics for many languages.

## Used Libraries

- [ASM](https://asm.ow2.io/): reads the bytecode.
- [JGraphT](https://jgrapht.org/): the dependency graph and its cycles.
- [Clikt](https://ajalt.github.io/clikt/): the command line.
- [kotlinx.html](https://github.com/Kotlin/kotlinx.html) and [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization): the HTML and JSON reports.
- [Apache POI](https://poi.apache.org/): the Excel report.
- [Kotest](https://kotest.io/) and [ArchUnit](https://www.archunit.org/): the tests.
- [MkDocs](https://www.mkdocs.org/) with [Material for MkDocs](https://squidfunk.github.io/mkdocs-material/): this documentation.
