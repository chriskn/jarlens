package com.jarlens.export.dto

import com.jarlens.model.Visibility
import kotlinx.serialization.Serializable

/**
 * Data transfer object for class-level coupling and complexity metrics.
 * Materializes computed properties from domain model Class.
 */
@Serializable
data class ClassMetricsDto(
    val name: String,
    val visibility: Visibility,
    val isAbstract: Boolean,
    val isInterface: Boolean,
    val isEnum: Boolean,
    val kind: String, // Class kind label: Class, Interface, Abstract, Enum, Record, DataClass, Object, ...
    val frameworkInstantiated: List<String>, // services, spi-factory, bean, annotation:<Name>; empty if none
    val instability: Double?, // null if no dependencies (Ca + Ce = 0)
    val afferentCoupling: Int,
    val efferentCoupling: Int,
    val internalCoupling: Int,
    val methodCount: Int,
    val publicMethodCount: Int,
    val methods: List<MethodMetricsDto>,
    val cycleCount: Int, // Number of class-level cycles this class participates in
    val depthOfInheritance: Int, // DIT
    val numberOfChildren: Int, // NOC
    val weightedMethodsPerClass: Int,
    val averageMethodComplexity: Double,
    val maxMethodComplexity: Int,
    val lackOfCohesionOfMethods4: Int,
    val averageMethodParameterCount: Double,
    val maxMethodParameterCount: Int,
    val totalInstructionCount: Int,
    val responseForClass: Int,
    val couplingBetweenObjects: Int,
    val tightClassCohesion: Double?, // null if undefined (no instance fields or fewer than 2 methods)
    val maxMethodStack: Int,
    val maxMethodLocals: Int,
    val constructorCount: Int,
    val getterCount: Int,
    val setterCount: Int,
    val factoryCount: Int,
    val delegateCount: Int,
    val accessorRatio: Double?, // null if the class has no behavioural methods
    val delegationRatio: Double?, // null if the class has no behavioural methods
    val atfd: Int, // Access To Foreign Data: distinct foreign fields
    val atfdClasses: Int, // Distinct classes declaring those fields
    val generatedMethodCount: Int, // Compiler-generated methods, including synthetic ones not in methodCount
    val atfdResolved: Int, // ATFD plus fields behind abstract accessors with plain implementations
    val atfdClassesResolved: Int // Distinct classes declaring those fields
)
