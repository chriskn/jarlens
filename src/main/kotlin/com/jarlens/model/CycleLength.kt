package com.jarlens.model

/**
 * Number of distinct nodes in a cycle. Cycles are closed paths (`[A, B, A]` has length 2);
 * open paths are counted the same way.
 */
fun List<String>.cycleLength(): Int = toSet().size
