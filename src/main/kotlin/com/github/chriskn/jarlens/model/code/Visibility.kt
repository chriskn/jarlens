package com.github.chriskn.jarlens.model.code

/**
 * Represents the visibility level of a class member (field, method, constructor).
 *
 * Maps to JVM access flags:
 * - PUBLIC: ACC_PUBLIC flag set (0x0001)
 * - PROTECTED: ACC_PROTECTED flag set (0x0004)
 * - PACKAGE_PRIVATE: No visibility flag set (Java default, package-private)
 * - PRIVATE: ACC_PRIVATE flag set (0x0002)
 */
enum class Visibility {
    PUBLIC,
    PROTECTED,
    PACKAGE_PRIVATE,
    PRIVATE
}
