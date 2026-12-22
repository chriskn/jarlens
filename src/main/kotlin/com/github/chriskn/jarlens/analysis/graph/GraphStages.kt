package com.github.chriskn.jarlens.analysis.graph

import com.github.chriskn.jarlens.analysis.AnalysisStep
import com.github.chriskn.jarlens.model.code.ExternalDependency
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.graph.CodeGraph
import com.github.chriskn.jarlens.model.graph.JarInfo
import com.github.chriskn.jarlens.model.jar.JarContents
import com.github.chriskn.jarlens.parser.ParsedClass
import com.github.chriskn.jarlens.pipeline.ResultKey
import com.github.chriskn.jarlens.pipeline.Stage
import java.io.File

/**
 * The Model stage, sequential: it builds the domain model of the analysed classes: conversion (BuildDomainModel), DIT
 * and NOC (Inheritance), the method call graph (CallGraph), the code graph of packages and classes (BuildCodeGraph)
 * and the dependencies on classes outside the JAR (ExternalDependencies).
 */
object GraphStages {
    private val DOMAIN_MODEL = ResultKey<List<Package>>("domainModel")
    private val WITH_INHERITANCE = ResultKey<List<Package>>("withInheritance")

    /** The packages of the analysis: the result of the Model stage. */
    val PACKAGES = ResultKey<List<Package>>("packages")

    /** The dependencies of the classes on classes outside the JAR. */
    val EXTERNAL_DEPENDENCIES = ResultKey<List<ExternalDependency>>("externalDependencies")

    /** The code graph of packages and classes. */
    val CODE_GRAPH = ResultKey<CodeGraph>("codeGraph")

    /**
     * The Model stage; it reads the classes the analysis sees (the JAR's classes after filtering and merging) under
     * [analysedClasses], all parsed classes of the JAR under [jarClasses] (what is outside the JAR is external), and
     * the path ([jarPath]) and contents ([contents]) of the JAR for the code graph.
     */
    fun model(
        analysedClasses: ResultKey<List<ParsedClass>>,
        jarClasses: ResultKey<List<ParsedClass>>,
        jarPath: ResultKey<String>,
        contents: ResultKey<JarContents>
    ): Stage =
        Stage(
            "Model",
            listOf(
                AnalysisStep(
                    "BuildDomainModel",
                    DOMAIN_MODEL,
                    setOf(analysedClasses)
                ) { DomainModel.build(it[analysedClasses]) },
                AnalysisStep("Inheritance", WITH_INHERITANCE, setOf(DOMAIN_MODEL, analysedClasses)) {
                    DomainModel.withInheritance(it[DOMAIN_MODEL], it[analysedClasses])
                },
                AnalysisStep("CallGraph", PACKAGES, setOf(WITH_INHERITANCE, analysedClasses)) {
                    DomainModel.withCallGraph(it[WITH_INHERITANCE], it[analysedClasses])
                },
                AnalysisStep("BuildCodeGraph", CODE_GRAPH, setOf(PACKAGES, analysedClasses, jarPath, contents)) {
                    CodeGraphs.build(
                        it[PACKAGES],
                        it[analysedClasses],
                        JarInfo(File(it[jarPath]).name, it[contents].serviceEntries)
                    )
                },
                AnalysisStep(
                    "ExternalDependencies",
                    EXTERNAL_DEPENDENCIES,
                    setOf(PACKAGES, analysedClasses, jarClasses)
                ) {
                    ExternalDependencies.build(it[PACKAGES], it[analysedClasses], it[jarClasses])
                }
            )
        )
}
