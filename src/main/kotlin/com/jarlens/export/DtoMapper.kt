package com.jarlens.export

import com.jarlens.export.dto.AnalysisReportDto
import com.jarlens.export.dto.ClassMetricsDto
import com.jarlens.export.dto.MethodMetricsDto
import com.jarlens.export.dto.PackageDependencyDto
import com.jarlens.export.dto.PackageMetricsDto
import com.jarlens.export.dto.PackageSummaryDto
import com.jarlens.model.AnalysisResult
import com.jarlens.model.Class
import com.jarlens.model.Method
import com.jarlens.model.Package
import com.jarlens.model.PackageDependency
import com.jarlens.model.Visibility
import java.time.Instant

/**
 * Extension functions to convert domain models to Data Transfer Objects (DTOs).
 * DTOs materialize computed properties for serialization.
 */

/**
 * Convert AnalysisResult.Success to AnalysisReportDto.
 */
fun AnalysisResult.Success.toReportDto(): AnalysisReportDto {
    val classCycleCounts = cycleMembershipCounts(classCycles)
    return AnalysisReportDto(
        timestamp = Instant.now().toString(),
        totalPackages = packages.size,
        totalClasses = packages.sumOf { it.classes.size },
        cycleCount = cycles.size,
        packages = packages.map { it.toDto(packageMetrics, classCycleCounts) },
        packageDependencies = packageDependencies.map { it.toDto() },
        cycles = cycles
    )
}

/**
 * Number of cycles each node belongs to. Cycles are closed paths (`[A, B, A]`),
 * so each cycle counts once per distinct node.
 */
fun cycleMembershipCounts(cycles: List<List<String>>): Map<String, Int> =
    cycles.flatMap { it.toSet() }.groupingBy { it }.eachCount()

/**
 * Convert Package to PackageMetricsDto.
 * Materializes computed properties: instability, abstractness, distance, afferentCoupling, efferentCoupling,
 * internalDependencies, relationalCohesion, complexity aggregations.
 */
fun Package.toDto(
    packageMetrics: Map<String, com.jarlens.model.PackageLevelMetrics>,
    classCycleCounts: Map<String, Int> = emptyMap()
): PackageMetricsDto {
    val metrics = packageMetrics[name]
    val classWMCs = classes.map { it.weightedMethodsPerClass }
    val classLCOM4s = classes.map { it.lackOfCohesionOfMethods4 }
    val instructionCounts = classes.map { it.totalInstructionCount }

    return PackageMetricsDto(
        name = name,
        instability = if (instability.isNaN()) null else instability,
        abstractness = metrics?.abstractness?.takeUnless { it.isNaN() },
        distance = metrics?.distance?.takeUnless { it.isNaN() },
        dataClassShare = metrics?.dataClassShare?.takeUnless { it.isNaN() },
        afferentCoupling = afferentCoupling,
        efferentCoupling = efferentCoupling,
        classCount = classes.size,
        publicClassCount = classes.count { it.visibility == Visibility.PUBLIC },
        protectedClassCount = classes.count { it.visibility == Visibility.PROTECTED },
        packagePrivateClassCount = classes.count { it.visibility == Visibility.PACKAGE_PRIVATE },
        privateClassCount = classes.count { it.visibility == Visibility.PRIVATE },
        internalDependencies = metrics?.internalDependencies ?: 0,
        relationalCohesion = metrics?.relationalCohesion ?: 0.0,
        classes = classes.map { it.toDto(classCycleCounts[it.name] ?: 0) },
        averageClassWMC = if (classWMCs.isEmpty()) 0.0 else classWMCs.average(),
        maxClassWMC = classWMCs.maxOrNull() ?: 0,
        averageClassLCOM4 = if (classLCOM4s.isEmpty()) 0.0 else classLCOM4s.average(),
        maxMethodComplexity = classes.flatMap { it.methods }
            .maxOfOrNull { it.cyclomaticComplexity } ?: 0,
        totalInstructionCount = instructionCounts.sum(),
        averageInstructionCount = if (instructionCounts.isEmpty()) 0.0 else instructionCounts.average(),
        maxInstructionCount = instructionCounts.maxOrNull() ?: 0
    )
}

/**
 * Convert Package to PackageSummaryDto without nested class data.
 * Used in multi-file reports where class data is provided separately.
 */
fun Package.toSummaryDto(
    packageMetrics: Map<String, com.jarlens.model.PackageLevelMetrics>,
    cycleCount: Int
): PackageSummaryDto {
    val metrics = packageMetrics[name]
    val classWMCs = classes.map { it.weightedMethodsPerClass }
    val classLCOM4s = classes.map { it.lackOfCohesionOfMethods4 }
    val instructionCounts = classes.map { it.totalInstructionCount }

    return PackageSummaryDto(
        name = name,
        instability = if (instability.isNaN()) null else instability,
        afferentCoupling = afferentCoupling,
        efferentCoupling = efferentCoupling,
        classCount = classes.size,
        publicClassCount = classes.count { it.visibility == Visibility.PUBLIC },
        protectedClassCount = classes.count { it.visibility == Visibility.PROTECTED },
        packagePrivateClassCount = classes.count { it.visibility == Visibility.PACKAGE_PRIVATE },
        privateClassCount = classes.count { it.visibility == Visibility.PRIVATE },
        internalDependencies = metrics?.internalDependencies ?: 0,
        relationalCohesion = metrics?.relationalCohesion ?: 0.0,
        cycleCount = cycleCount,
        averageClassWMC = if (classWMCs.isEmpty()) 0.0 else classWMCs.average(),
        maxClassWMC = classWMCs.maxOrNull() ?: 0,
        averageClassLCOM4 = if (classLCOM4s.isEmpty()) 0.0 else classLCOM4s.average(),
        maxMethodComplexity = classes.flatMap { it.methods }
            .maxOfOrNull { it.cyclomaticComplexity } ?: 0,
        totalInstructionCount = instructionCounts.sum(),
        averageInstructionCount = if (instructionCounts.isEmpty()) 0.0 else instructionCounts.average(),
        maxInstructionCount = instructionCounts.maxOrNull() ?: 0
    )
}

/**
 * Convert Class to ClassMetricsDto.
 * Materializes computed properties: instability, afferentCoupling, efferentCoupling, complexity metrics.
 */
fun Class.toDto(cycleCount: Int = 0): ClassMetricsDto {
    return ClassMetricsDto(
        name = name,
        visibility = visibility,
        isAbstract = isAbstract,
        isInterface = isInterface,
        isEnum = isEnum,
        kind = kind.label,
        frameworkInstantiated = frameworkInstantiated,
        instability = if (instability.isNaN()) null else instability,
        afferentCoupling = afferentCoupling,
        efferentCoupling = efferentCoupling,
        internalCoupling = internalCoupling,
        methodCount = methods.size,
        publicMethodCount = publicMethodCount,
        methods = methods.map { it.toDto(name) },
        cycleCount = cycleCount,
        depthOfInheritance = depthOfInheritance,
        numberOfChildren = numberOfChildren,
        weightedMethodsPerClass = weightedMethodsPerClass,
        averageMethodComplexity = averageMethodComplexity,
        maxMethodComplexity = maxMethodComplexity,
        lackOfCohesionOfMethods4 = lackOfCohesionOfMethods4,
        averageMethodParameterCount = averageMethodParameterCount,
        maxMethodParameterCount = maxMethodParameterCount,
        totalInstructionCount = totalInstructionCount,
        responseForClass = responseForClass,
        couplingBetweenObjects = couplingBetweenObjects,
        tightClassCohesion = tightClassCohesion.takeUnless { it.isNaN() },
        maxMethodStack = maxMethodStack,
        maxMethodLocals = maxMethodLocals,
        constructorCount = constructorCount,
        getterCount = getterCount,
        setterCount = setterCount,
        factoryCount = factoryCount,
        delegateCount = delegateCount,
        accessorRatio = accessorRatio.takeUnless { it.isNaN() },
        delegationRatio = delegationRatio.takeUnless { it.isNaN() },
        atfd = atfd,
        atfdClasses = atfdClasses,
        generatedMethodCount = generatedMethodCount,
        atfdResolved = atfdResolved,
        atfdClassesResolved = atfdClassesResolved
    )
}

/**
 * Convert Method to MethodMetricsDto.
 * Materializes computed properties: fanIn, fanOut, couplingFactor, complexity metrics.
 * Includes visibility for API surface analysis.
 * Converts NaN couplingFactor to null for JSON compatibility.
 * @param hostClass Fully qualified name of the class the method is reported in, the declaring class of a
 *   method without one (see [com.jarlens.model.Class.declaringClassOf])
 */
fun Method.toDto(hostClass: String): MethodMetricsDto {
    return MethodMetricsDto(
        name = name,
        descriptor = descriptor,
        declaringClass = declaringClass ?: hostClass,
        isLambda = isLambda,
        kind = kind,
        visibility = visibility,
        fanIn = fanIn,
        fanOut = fanOut,
        couplingFactor = if (couplingFactor.isNaN()) null else couplingFactor,
        cyclomaticComplexity = cyclomaticComplexity,
        instructionCount = instructionCount,
        loopCount = loopCount,
        maxLoopNestingDepth = maxLoopNestingDepth,
        switchCaseCount = switchCaseCount,
        distinctCalledClasses = distinctCalledClasses,
        atfd = atfd,
        atfdResolved = atfdResolved,
        maxStack = maxStack,
        maxLocals = maxLocals,
        parameterCount = parameterCount,
        isStatic = isStatic,
        hasBody = hasBody,
        isGenerated = isGenerated,
        enclosingMethod = enclosingMethod,
        firstLine = firstLine
    )
}

/**
 * Convert PackageDependency to PackageDependencyDto.
 */
fun PackageDependency.toDto(): PackageDependencyDto {
    return PackageDependencyDto(
        from = from,
        to = to,
        classCount = classCount
    )
}
