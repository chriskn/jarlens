package com.jarlens.analysis.graph

import com.jarlens.analysis.structure.CycleDetector
import com.jarlens.analysis.structure.cycleMembershipCounts
import com.jarlens.analysis.structure.dsm.DsmClusterer
import com.jarlens.analysis.structure.dsm.DsmPartitioner
import com.jarlens.model.code.ExternalDependency
import com.jarlens.model.code.Package
import com.jarlens.model.graph.CodeGraph
import com.jarlens.model.graph.JarInfo
import com.jarlens.model.jar.JarContents
import com.jarlens.model.structure.DsmClusters
import com.jarlens.model.structure.DsmLayers
import com.jarlens.parser.ParsedClass
import com.jarlens.pipeline.ResultKey
import com.jarlens.pipeline.Results
import com.jarlens.pipeline.Stage
import com.jarlens.pipeline.Step
import java.io.File

/** A step of the Model, Structure or Metrics stage. */
internal class AnalysisStep<T : Any>(
    override val name: String,
    override val produces: ResultKey<T>,
    override val needs: Set<ResultKey<*>>,
    private val compute: (Results) -> T
) : Step<T> {
    override fun run(results: Results): T = compute(results)
}

/**
 * The Model and Structure stages, both sequential.
 * - **Model** builds the domain model of the shaped classes: dependency sets and conversion (BuildDomainModel), DIT and
 *   NOC (Inheritance), the method call graph (CallGraph) and the code graph of packages and classes (BuildCodeGraph).
 * - **Structure** derives the package dependencies, package and class cycles, the layers and clusters of the package
 *   DSM, the cycle membership counts, and the package metrics. PackageMetrics is transitional;
 *   it moves into the Metrics stage in 18-04.
 */
object ModelAndStructure {
    private val DOMAIN_MODEL = ResultKey<List<Package>>("domainModel")
    private val WITH_INHERITANCE = ResultKey<List<Package>>("withInheritance")

    /** The packages of the analysis: the result of the Model stage. */
    val PACKAGES = ResultKey<List<Package>>("packages")

    /** The dependencies of the classes on classes outside the JAR. */
    val EXTERNAL_DEPENDENCIES = ResultKey<List<ExternalDependency>>("externalDependencies")

    /** The code graph of packages and classes. */
    val CODE_GRAPH = ResultKey<CodeGraph>("codeGraph")

    val PACKAGE_CYCLES = ResultKey<List<List<String>>>("packageCycles")
    val CLASS_CYCLES = ResultKey<List<List<String>>>("classCycles")
    val PACKAGE_CYCLE_COUNTS = ResultKey<Map<String, Int>>("packageCycleCounts")
    val CLASS_CYCLE_COUNTS = ResultKey<Map<String, Int>>("classCycleCounts")
    val DSM_LAYERS = ResultKey<DsmLayers>("dsmLayers")
    val DSM_CLUSTERS = ResultKey<DsmClusters>("dsmClusters")

    /**
     * The Model stage; it reads the shaped classes under [shaped], all parsed classes of the JAR under [jarClasses]
     * (what is outside the JAR is external), and the path ([jarPath]) and contents ([contents]) of the JAR for the
     * code graph.
     */
    fun model(
        shaped: ResultKey<List<ParsedClass>>,
        jarClasses: ResultKey<List<ParsedClass>>,
        jarPath: ResultKey<String>,
        contents: ResultKey<JarContents>
    ): Stage =
        Stage(
            "Model",
            listOf(
                AnalysisStep("BuildDomainModel", DOMAIN_MODEL, setOf(shaped)) { DomainModel.build(it[shaped]) },
                AnalysisStep("Inheritance", WITH_INHERITANCE, setOf(DOMAIN_MODEL)) {
                    DomainModel.withInheritance(it[DOMAIN_MODEL])
                },
                AnalysisStep("CallGraph", PACKAGES, setOf(WITH_INHERITANCE, shaped)) {
                    DomainModel.withCallGraph(it[WITH_INHERITANCE], it[shaped])
                },
                AnalysisStep("BuildCodeGraph", CODE_GRAPH, setOf(PACKAGES, shaped, jarPath, contents)) {
                    CodeGraphs.build(
                        it[PACKAGES],
                        it[shaped],
                        JarInfo(File(it[jarPath]).name, it[contents].serviceEntries)
                    )
                },
                AnalysisStep("ExternalDependencies", EXTERNAL_DEPENDENCIES, setOf(PACKAGES, shaped, jarClasses)) {
                    ExternalDependencies.build(it[PACKAGES], it[shaped], it[jarClasses])
                }
            )
        )

    /** The Structure stage; it reads the packages under [PACKAGES] and the code graph under [CODE_GRAPH]. */
    fun structure(): Stage = Stage(
        "Structure",
        listOf(
            AnalysisStep("PackageCycles", PACKAGE_CYCLES, setOf(CODE_GRAPH)) {
                CycleDetector().detectCycles(it[CODE_GRAPH].packageGraph())
            },
            AnalysisStep("ClassCycles", CLASS_CYCLES, setOf(CODE_GRAPH)) {
                CycleDetector().detectCycles(it[CODE_GRAPH].classDependencyGraph())
            },
            AnalysisStep("PackageCycleCounts", PACKAGE_CYCLE_COUNTS, setOf(PACKAGE_CYCLES)) {
                cycleMembershipCounts(it[PACKAGE_CYCLES])
            },
            AnalysisStep("ClassCycleCounts", CLASS_CYCLE_COUNTS, setOf(CLASS_CYCLES)) {
                cycleMembershipCounts(it[CLASS_CYCLES])
            },
            AnalysisStep("DsmLayers", DSM_LAYERS, setOf(PACKAGES, CODE_GRAPH)) {
                DsmPartitioner().partitionByLayers(it[PACKAGES], it[CODE_GRAPH].packageDependencies())
            },
            AnalysisStep("DsmClusters", DSM_CLUSTERS, setOf(PACKAGES, CODE_GRAPH)) {
                DsmClusterer().clusterByModularity(it[PACKAGES], it[CODE_GRAPH].packageDependencies())
            }
        )
    )
}
