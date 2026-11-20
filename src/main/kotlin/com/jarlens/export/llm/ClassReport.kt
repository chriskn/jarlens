package com.jarlens.export.llm

import kotlinx.serialization.Serializable

/**
 * Detailed report for a single class.
 */
@Serializable
data class ClassReport(
    val name: String,
    val type: ClassType,
    val kind: String, // Class kind label: Class, Interface, Abstract, Enum, Record, DataClass, Object, ...
    val visibility: String,
    val frameworkInstantiated: List<String>, // services, spi-factory, bean, annotation:<Name>; empty if none
    val metrics: ClassMetrics,
    val violations: List<ViolationDto>,
    val methods: List<MethodReport>
)

/**
 * Type of class.
 */
@Serializable
enum class ClassType { CLASS, INTERFACE, ABSTRACT_CLASS, ENUM }

/**
 * Metrics for a class.
 * Nullable fields represent metrics that may be undefined (e.g., instability when no coupling exists).
 */
@Serializable
data class ClassMetrics(
    val wmc: Int,
    val lcom4: Int,
    val cbo: Int,
    val rfc: Int,
    val methodCount: Int,
    val publicMethodCount: Int,
    val afferentCoupling: Int,
    val efferentCoupling: Int,
    val internalCoupling: Int,
    val instability: Double?, // Null when Ca + Ce = 0
    val tcc: Double?, // null if undefined (no instance fields or fewer than 2 methods)
    val averageMethodComplexity: Double,
    val maxMethodComplexity: Int,
    val averageMethodParameterCount: Double,
    val maxMethodParameterCount: Int,
    val totalInstructionCount: Int,
    val dit: Int,
    val noc: Int,
    val maxMethodStack: Int,
    val maxMethodLocals: Int,
    val constructorCount: Int,
    val getterCount: Int,
    val setterCount: Int,
    val factoryCount: Int,
    val delegateCount: Int,
    val accessorRatio: Double?, // Null when the class has no behavioural methods
    val delegationRatio: Double?, // Null when the class has no behavioural methods
    val atfd: Int, // Access To Foreign Data: distinct foreign fields
    val atfdClasses: Int, // Distinct classes declaring those fields
    val generatedMethodCount: Int, // Compiler-generated methods, including synthetic ones not in methodCount
    val atfdResolved: Int, // ATFD plus fields behind abstract accessors with plain implementations
    val atfdClassesResolved: Int // Distinct classes declaring those fields
)
