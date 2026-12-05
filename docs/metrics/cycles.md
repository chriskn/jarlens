---
title: "Dependency cycles and tangles"
description: "How JarLens finds package and class dependency cycles, groups them into tangles and ranks the dependencies to cut first."
---

# Cycles

Cycles are found on the dependency edges described in [How JarLens reads bytecode](../bytecode.md#dependency-types).

Cycles are derived from the strongly connected components ("tangles") of the dependency graph. For every edge inside a tangle, the shortest cycle through that edge is reported, so every cyclic edge and every package or class in a tangle appears in at least one listed cycle. The result doesn't depend on the order of classes in the JAR. Each cycle is a closed path starting at its alphabetically first node, e.g. `a -> b -> a`; its length is the number of distinct nodes.
