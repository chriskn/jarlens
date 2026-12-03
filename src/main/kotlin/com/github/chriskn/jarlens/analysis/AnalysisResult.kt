package com.github.chriskn.jarlens.analysis

import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.ExternalDependency
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.findings.HealthScores
import com.github.chriskn.jarlens.model.findings.ViolationCatalog
import com.github.chriskn.jarlens.model.graph.CodeGraph
import com.github.chriskn.jarlens.model.jar.JarSummary
import com.github.chriskn.jarlens.model.metrics.MetricValues
import com.github.chriskn.jarlens.model.structure.CycleComponents
import com.github.chriskn.jarlens.model.structure.DsmClusters
import com.github.chriskn.jarlens.model.structure.DsmLayers
import com.github.chriskn.jarlens.model.summary.ReportSummary
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig

sealed class AnalysisResult {
    data class Success(
        val packages: List<Package>,
        val cycles: List<List<String>>, // Each cycle is list of package names (package-level cycles)
        val classCycles: List<List<String>>, // Each cycle is list of class names (class-level cycles)
        val graph: CodeGraph, // The code graph: every class and package relation the reports show
        val dsmLayers: DsmLayers, // The packages in layers and tangles (layered DSM)
        val dsmClusters: DsmClusters, // The packages in modules by common prefix (clustered DSM)
        val packageCycleCounts: Map<String, Int>, // Package name -> number of package cycles it belongs to
        val classCycleCounts: Map<String, Int>, // Class name -> number of class cycles it belongs to
        // Class name -> the values of its methods, in the order of Class.methods
        val methodValues: Map<String, List<MetricValues>>,
        val classValues: Map<String, MetricValues>, // Class name -> the values of its class metrics
        val packageValues: Map<String, MetricValues>, // Package name -> the values of its package metrics
        val jarValues: MetricValues, // The values of the JAR metrics
        val thresholds: ThresholdConfig, // The thresholds the reports judge the values with
        val violations: ViolationCatalog, // What the thresholds find wrong: the findings of the Judgment
        val summary: JarSummary, // The JAR values under the names of the summary columns
        val health: HealthScores, // The health scores and violation counts the thresholds give
        val report: ReportSummary, // Provenance, violation and class counts, the worst methods, classes, packages
        val warnings: List<String> = emptyList(),
        val cycleComponents: CycleComponents = CycleComponents.NONE, // The tangles of the packages and the classes
        // The dependencies on classes outside the JAR; the graph does not hold them
        val externalDependencies: List<ExternalDependency> = emptyList()
    ) : AnalysisResult() {
        /** The class metrics of [cls], from the Metrics stage. */
        fun valuesOf(cls: Class): MetricValues = classValues.getValue(cls.name)

        /** The package metrics of [pkg], from the Metrics stage. */
        fun valuesOf(pkg: Package): MetricValues = packageValues.getValue(pkg.name)
    }

    data class Failure(val error: String) : AnalysisResult()
}
