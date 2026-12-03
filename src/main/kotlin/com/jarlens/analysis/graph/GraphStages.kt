package com.jarlens.analysis.graph

import com.jarlens.analysis.AnalysisStep
import com.jarlens.model.code.ExternalDependency
import com.jarlens.model.code.Package
import com.jarlens.model.graph.CodeGraph
import com.jarlens.model.graph.JarInfo
import com.jarlens.model.jar.JarContents
import com.jarlens.parser.ParsedClass
import com.jarlens.pipeline.ResultKey
import com.jarlens.pipeline.Stage
import java.io.File

/**
 * The Model stage, sequential: it builds the domain model of the shaped classes: conversion (BuildDomainModel), DIT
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
     * The Model stage; it reads the shaped classes under [shaped], all parsed classes of the JAR under [jarClasses]
     * (what is outside the JAR is external), and the path ([jarPath]) and contents ([contents]) of the JAR for the
     * code graph.
     */
    fun model(
        // TODO Refactor: shaped is not understandeble. rename. fix comments. make suggestions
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
}
