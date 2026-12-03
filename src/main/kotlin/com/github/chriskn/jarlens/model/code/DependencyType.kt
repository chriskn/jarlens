package com.github.chriskn.jarlens.model.code

/**
 * UML-style semantic dependency types representing architectural relationships between classes.
 *
 * Priority order (highest to lowest):
 * 1. INHERITANCE - Strongest coupling (is-a relationship)
 * 2. COMPOSITION - Strong coupling (has-a relationship via field types)
 * 3. ANNOTATION - Metadata relationship
 * 4. DEPENDENCY - Weakest coupling (uses-a relationship)
 */
enum class DependencyType {
    INHERITANCE, // extends/implements - inheritance relationship
    COMPOSITION, // has-a relationship - field type declarations
    DEPENDENCY, // uses-a relationship - method calls, parameters, local variables, instantiation
    ANNOTATION // annotation usage - metadata relationship
}
