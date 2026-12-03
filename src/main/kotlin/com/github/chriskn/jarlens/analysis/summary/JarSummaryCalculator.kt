package com.github.chriskn.jarlens.analysis.summary

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.jar.JarSummary
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.metrics.MetricValues
import java.time.LocalDateTime

/**
 * The JAR summary of the reports: the JAR values of the Metrics stage under the names of the summary columns.
 */
object JarSummaryCalculator {
    /**
     * Read the JAR-level summary from the JAR values of a successful analysis result.
     * @param result The successful analysis result
     * @param jarName Name of the JAR file being analyzed
     * @return JarSummary containing 35 columns of aggregated metrics
     */
    fun calculate(result: AnalysisResult.Success, jarName: String): JarSummary = calculate(result.jarValues, jarName)

    /** The summary of the JAR [values] of the Metrics stage. */
    fun calculate(values: MetricValues, jarName: String): JarSummary {
        return JarSummary(
            jarName = jarName,
            analysisDate = LocalDateTime.now(),
            packages = values.int(MetricMetadata.JAR_PACKAGES),
            classes = values.int(MetricMetadata.JAR_CLASSES),
            abstractClasses = values.int(MetricMetadata.JAR_ABSTRACT_CLASSES),
            interfaces = values.int(MetricMetadata.JAR_INTERFACES),
            enums = values.int(MetricMetadata.JAR_ENUMS),
            methods = values.int(MetricMetadata.JAR_METHODS),
            publicMethods = values.int(MetricMetadata.JAR_PUBLIC_METHODS),
            protectedMethods = values.int(MetricMetadata.JAR_PROTECTED_METHODS),
            packagePrivateMethods = values.int(MetricMetadata.JAR_PACKAGE_PRIVATE_METHODS),
            privateMethods = values.int(MetricMetadata.JAR_PRIVATE_METHODS),
            totalInstructions = values[MetricMetadata.JAR_TOTAL_INSTRUCTIONS].toLong(),
            avgInstructionsPerClass = values[MetricMetadata.JAR_AVG_INSTRUCTIONS_PER_CLASS],
            maxInstructionsPerClass = values[MetricMetadata.JAR_MAX_INSTRUCTIONS_PER_CLASS].toLong(),
            cycles = values.int(MetricMetadata.JAR_CYCLES),
            packagesInCycles = values.int(MetricMetadata.JAR_PACKAGES_IN_CYCLES),
            packageTanglePercent = values[MetricMetadata.JAR_PACKAGE_TANGLE_PERCENT],
            avgCa = values[MetricMetadata.JAR_AVG_CA],
            maxCa = values.int(MetricMetadata.JAR_MAX_CA),
            avgCe = values[MetricMetadata.JAR_AVG_CE],
            maxCe = values.int(MetricMetadata.JAR_MAX_CE),
            avgInstability = values[MetricMetadata.JAR_AVG_INSTABILITY],
            minInstability = values[MetricMetadata.JAR_MIN_INSTABILITY],
            maxInstability = values[MetricMetadata.JAR_MAX_INSTABILITY],
            avgCBO = values[MetricMetadata.JAR_AVG_CBO],
            maxCBO = values.int(MetricMetadata.JAR_MAX_CBO),
            avgWMC = values[MetricMetadata.JAR_AVG_WMC],
            maxWMC = values.int(MetricMetadata.JAR_MAX_WMC),
            avgMethodCC = values[MetricMetadata.JAR_AVG_METHOD_CC],
            maxMethodCC = values.int(MetricMetadata.JAR_MAX_METHOD_CC),
            avgLCOM4 = values[MetricMetadata.JAR_AVG_LCOM4],
            maxLCOM4 = values.int(MetricMetadata.JAR_MAX_LCOM4),
            avgPackageCohesion = values[MetricMetadata.JAR_AVG_PACKAGE_COHESION],
            publicClassesPercent = values[MetricMetadata.JAR_PUBLIC_CLASSES_PERCENT]
        )
    }
}
