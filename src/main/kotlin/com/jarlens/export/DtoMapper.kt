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
import com.jarlens.model.MetricMetadata
import com.jarlens.model.MetricValues
import com.jarlens.model.Package
import com.jarlens.model.PackageDependency
import java.time.Instant

/**
 * Extension functions to convert domain models to Data Transfer Objects (DTOs).
 * DTOs materialize computed properties for serialization.
 */

/**
 * Convert AnalysisResult.Success to AnalysisReportDto.
 */
fun AnalysisResult.Success.toReportDto(): AnalysisReportDto {
    return AnalysisReportDto(
        timestamp = Instant.now().toString(),
        totalPackages = packages.size,
        totalClasses = packages.sumOf { it.classes.size },
        cycleCount = cycles.size,
        packages = packages.map { it.toDto(valuesOf(it), this.classCycleCounts, methodValues, classValues) },
        packageDependencies = graph.packageDependencies().map { it.toDto() },
        cycles = cycles
    )
}

/**
 * Convert Package to PackageMetricsDto.
 * Materializes the package values of the Metrics stage: instability, abstractness, distance, afferentCoupling,
 * efferentCoupling, internalDependencies, relationalCohesion, complexity aggregations.
 */
fun Package.toDto(
    values: MetricValues,
    classCycleCounts: Map<String, Int>,
    methodValues: Map<String, List<MetricValues>>,
    classValues: Map<String, MetricValues>
): PackageMetricsDto {
    return PackageMetricsDto(
        name = name,
        instability = values[MetricMetadata.INSTABILITY_PKG].takeUnless { it.isNaN() },
        abstractness = values[MetricMetadata.ABSTRACTNESS].takeUnless { it.isNaN() },
        distance = values[MetricMetadata.DISTANCE].takeUnless { it.isNaN() },
        dataClassShare = values[MetricMetadata.DATA_CLASS_SHARE].takeUnless { it.isNaN() },
        afferentCoupling = values.int(MetricMetadata.AFFERENT_COUPLING_PKG),
        efferentCoupling = values.int(MetricMetadata.EFFERENT_COUPLING_PKG),
        classCount = values.int(MetricMetadata.CLASS_COUNT),
        publicClassCount = values.int(MetricMetadata.PUBLIC_CLASS_COUNT),
        protectedClassCount = values.int(MetricMetadata.PROTECTED_CLASS_COUNT),
        packagePrivateClassCount = values.int(MetricMetadata.PACKAGE_PRIVATE_CLASS_COUNT),
        privateClassCount = values.int(MetricMetadata.PRIVATE_CLASS_COUNT),
        internalDependencies = values.int(MetricMetadata.INTERNAL_DEPENDENCIES),
        relationalCohesion = values[MetricMetadata.RELATIONAL_COHESION],
        classes = classes.map {
            it.toDto(classCycleCounts[it.name] ?: 0, classValues.getValue(it.name), methodValues.getValue(it.name))
        },
        averageClassWMC = values[MetricMetadata.AVG_CLASS_WMC],
        maxClassWMC = values.int(MetricMetadata.MAX_CLASS_WMC),
        averageClassLCOM4 = values[MetricMetadata.AVG_LCOM4],
        maxMethodComplexity = values.int(MetricMetadata.MAX_METHOD_CC_PKG),
        totalInstructionCount = values.int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_PKG),
        averageInstructionCount = values[MetricMetadata.AVG_INSTRUCTION_COUNT_PKG],
        maxInstructionCount = values.int(MetricMetadata.MAX_INSTRUCTION_COUNT_PKG)
    )
}

/**
 * Convert Package to PackageSummaryDto without nested class data.
 * Used in multi-file reports where class data is provided separately.
 */
fun Package.toSummaryDto(values: MetricValues, cycleCount: Int): PackageSummaryDto {
    return PackageSummaryDto(
        name = name,
        instability = values[MetricMetadata.INSTABILITY_PKG].takeUnless { it.isNaN() },
        afferentCoupling = values.int(MetricMetadata.AFFERENT_COUPLING_PKG),
        efferentCoupling = values.int(MetricMetadata.EFFERENT_COUPLING_PKG),
        classCount = values.int(MetricMetadata.CLASS_COUNT),
        publicClassCount = values.int(MetricMetadata.PUBLIC_CLASS_COUNT),
        protectedClassCount = values.int(MetricMetadata.PROTECTED_CLASS_COUNT),
        packagePrivateClassCount = values.int(MetricMetadata.PACKAGE_PRIVATE_CLASS_COUNT),
        privateClassCount = values.int(MetricMetadata.PRIVATE_CLASS_COUNT),
        internalDependencies = values.int(MetricMetadata.INTERNAL_DEPENDENCIES),
        relationalCohesion = values[MetricMetadata.RELATIONAL_COHESION],
        cycleCount = cycleCount,
        averageClassWMC = values[MetricMetadata.AVG_CLASS_WMC],
        maxClassWMC = values.int(MetricMetadata.MAX_CLASS_WMC),
        averageClassLCOM4 = values[MetricMetadata.AVG_LCOM4],
        maxMethodComplexity = values.int(MetricMetadata.MAX_METHOD_CC_PKG),
        totalInstructionCount = values.int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_PKG),
        averageInstructionCount = values[MetricMetadata.AVG_INSTRUCTION_COUNT_PKG],
        maxInstructionCount = values.int(MetricMetadata.MAX_INSTRUCTION_COUNT_PKG)
    )
}

/**
 * Convert Class to ClassMetricsDto.
 * Materializes computed properties: instability, afferentCoupling, efferentCoupling, complexity metrics.
 */
fun Class.toDto(cycleCount: Int, values: MetricValues, methodValues: List<MetricValues>): ClassMetricsDto {
    return ClassMetricsDto(
        name = name,
        visibility = visibility,
        isAbstract = isAbstract,
        isInterface = isInterface,
        isEnum = isEnum,
        kind = kind.label,
        frameworkInstantiated = frameworkInstantiated,
        instability = values[MetricMetadata.INSTABILITY_CLASS].takeUnless { it.isNaN() },
        afferentCoupling = values.int(MetricMetadata.AFFERENT_COUPLING_CLASS),
        efferentCoupling = values.int(MetricMetadata.EFFERENT_COUPLING_CLASS),
        internalCoupling = values.int(MetricMetadata.INTERNAL_COUPLING),
        methodCount = methods.size,
        publicMethodCount = values.int(MetricMetadata.PUBLIC_METHOD_COUNT),
        methods = methods.zip(methodValues) { method, methodValues -> method.toDto(name, methodValues) },
        cycleCount = cycleCount,
        depthOfInheritance = depthOfInheritance,
        numberOfChildren = numberOfChildren,
        weightedMethodsPerClass = values.int(MetricMetadata.WEIGHTED_METHODS_PER_CLASS),
        averageMethodComplexity = values[MetricMetadata.AVG_METHOD_COMPLEXITY],
        maxMethodComplexity = values.int(MetricMetadata.MAX_METHOD_COMPLEXITY),
        lackOfCohesionOfMethods4 = values.int(MetricMetadata.LCOM4),
        averageMethodParameterCount = values[MetricMetadata.AVG_METHOD_PARAMETER_COUNT],
        maxMethodParameterCount = values.int(MetricMetadata.MAX_METHOD_PARAMETER_COUNT),
        totalInstructionCount = values.int(MetricMetadata.TOTAL_INSTRUCTION_COUNT_CLASS),
        responseForClass = values.int(MetricMetadata.RESPONSE_FOR_CLASS),
        couplingBetweenObjects = values.int(MetricMetadata.COUPLING_BETWEEN_OBJECTS),
        tightClassCohesion = values[MetricMetadata.TIGHT_CLASS_COHESION].takeUnless { it.isNaN() },
        maxMethodStack = values.int(MetricMetadata.MAX_STACK_CLASS),
        maxMethodLocals = values.int(MetricMetadata.MAX_LOCALS_CLASS),
        constructorCount = values.int(MetricMetadata.CONSTRUCTOR_COUNT),
        getterCount = values.int(MetricMetadata.GETTER_COUNT),
        setterCount = values.int(MetricMetadata.SETTER_COUNT),
        factoryCount = values.int(MetricMetadata.FACTORY_COUNT),
        delegateCount = values.int(MetricMetadata.DELEGATE_COUNT),
        accessorRatio = values[MetricMetadata.ACCESSOR_RATIO].takeUnless { it.isNaN() },
        delegationRatio = values[MetricMetadata.DELEGATION_RATIO].takeUnless { it.isNaN() },
        atfd = values.int(MetricMetadata.ATFD_CLASS),
        atfdClasses = values.int(MetricMetadata.ATFD_CLASSES),
        generatedMethodCount = generatedMethodCount,
        atfdResolved = values.int(MetricMetadata.ATFD_RESOLVED_CLASS),
        atfdClassesResolved = values.int(MetricMetadata.ATFD_CLASSES_RESOLVED)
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
fun Method.toDto(hostClass: String, values: MetricValues): MethodMetricsDto {
    return MethodMetricsDto(
        name = name,
        descriptor = descriptor,
        declaringClass = declaringClass ?: hostClass,
        isLambda = isLambda,
        kind = kind,
        visibility = visibility,
        fanIn = values.int(MetricMetadata.FAN_IN),
        fanOut = values.int(MetricMetadata.FAN_OUT),
        couplingFactor = values[MetricMetadata.COUPLING_FACTOR].takeUnless { it.isNaN() },
        cyclomaticComplexity = values.int(MetricMetadata.CYCLOMATIC_COMPLEXITY),
        instructionCount = values.int(MetricMetadata.INSTRUCTION_COUNT),
        loopCount = values.int(MetricMetadata.LOOP_COUNT),
        maxLoopNestingDepth = values.int(MetricMetadata.MAX_LOOP_NESTING_DEPTH),
        switchCaseCount = values.int(MetricMetadata.SWITCH_CASE_COUNT),
        distinctCalledClasses = values.int(MetricMetadata.DISTINCT_CALLED_CLASSES),
        atfd = values.int(MetricMetadata.ATFD_METHOD),
        atfdResolved = values.int(MetricMetadata.ATFD_RESOLVED_METHOD),
        maxStack = values.int(MetricMetadata.MAX_STACK),
        maxLocals = values.int(MetricMetadata.MAX_LOCALS),
        parameterCount = values.int(MetricMetadata.PARAMETER_COUNT),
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
