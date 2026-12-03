package com.github.chriskn.jarlens.architecture

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.analysis.components.CycleComponentCalculator
import com.github.chriskn.jarlens.analysis.structure.TarjanScc
import com.github.chriskn.jarlens.pipeline.Step
import com.tngtech.archunit.base.DescribedPredicate.not
import com.tngtech.archunit.core.domain.JavaClass
import com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf
import com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage
import com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage
import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.ArchCondition
import com.tngtech.archunit.lang.ArchRule
import com.tngtech.archunit.lang.CompositeArchRule
import com.tngtech.archunit.lang.ConditionEvents
import com.tngtech.archunit.lang.SimpleConditionEvent
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import com.tngtech.archunit.library.Architectures.layeredArchitecture
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices
import io.kotest.core.spec.style.FunSpec

private const val MAIN = "Main"
private const val CLI = "Cli"
private const val EXPORT = "Export"
private const val ANALYSIS = "Analysis"
private const val PARSER = "Parser"
private const val READER = "Reader"
private const val FILTER = "Filter"
private const val PIPELINE = "Pipeline"
private const val MODEL = "Model"

/** Rule 1: cli → export / analysis → parser / reader → filter → pipeline → model; a layer is only used from above. */
private val layers: ArchRule = layeredArchitecture().consideringOnlyDependenciesInLayers()
    .layer(MAIN).definedBy("com.github.chriskn.jarlens")
    .layer(CLI).definedBy("com.github.chriskn.jarlens.cli..")
    .layer(EXPORT).definedBy("com.github.chriskn.jarlens.export..")
    .layer(ANALYSIS).definedBy("com.github.chriskn.jarlens.analysis..")
    .layer(PARSER).definedBy("com.github.chriskn.jarlens.parser..")
    .layer(READER).definedBy("com.github.chriskn.jarlens.reader..")
    .layer(FILTER).definedBy("com.github.chriskn.jarlens.filter..")
    .optionalLayer(PIPELINE).definedBy("com.github.chriskn.jarlens.pipeline..")
    .layer(MODEL).definedBy("com.github.chriskn.jarlens.model..")
    .whereLayer(MAIN).mayNotBeAccessedByAnyLayer()
    .whereLayer(CLI).mayOnlyBeAccessedByLayers(MAIN)
    .whereLayer(EXPORT).mayOnlyBeAccessedByLayers(MAIN, CLI)
    .whereLayer(ANALYSIS).mayOnlyBeAccessedByLayers(MAIN, CLI)
    .whereLayer(PARSER).mayOnlyBeAccessedByLayers(MAIN, CLI, EXPORT, ANALYSIS)
    .whereLayer(READER).mayOnlyBeAccessedByLayers(MAIN, CLI, EXPORT, ANALYSIS)
    .whereLayer(FILTER).mayOnlyBeAccessedByLayers(MAIN, CLI, EXPORT, ANALYSIS, PARSER, READER)
    .whereLayer(PIPELINE).mayOnlyBeAccessedByLayers(MAIN, CLI, EXPORT, ANALYSIS, PARSER, READER, FILTER)
    .whereLayer(MODEL).mayOnlyBeAccessedByLayers(MAIN, CLI, EXPORT, ANALYSIS, PARSER, READER, FILTER, PIPELINE)
    // The one door from the writers to the analysis: the result they write. The class and its nested classes
    // (Success, Failure); no other class of the analysis.
    .ignoreDependency(
        resideInAPackage("com.github.chriskn.jarlens.export.."),
        belongToAnyOf(AnalysisResult::class.java)
    )

/** Rule 4: a library may only be used where it belongs. */
private fun library(libraryPackage: String, allowedClasses: String): ArchRule =
    noClasses().that().haveNameNotMatching(allowedClasses)
        .should().dependOnClassesThat().resideInAPackage(libraryPackage)

private val otherJarLensPackagesThanExportAndModel =
    resideInAPackage("com.github.chriskn.jarlens..")
        .and(not(resideInAnyPackage("com.github.chriskn.jarlens.export..", "com.github.chriskn.jarlens.model..")))
        .and(not(belongToAnyOf(AnalysisResult::class.java)))

/** A class and the classes the Kotlin compiler derives from it (file facade, nested, lambdas). */
private fun compiled(vararg qualifiedNames: String): String =
    qualifiedNames.joinToString("|", "(", ")(Kt)?(\\$.*)?") { Regex.escape(it) }

/**
 * Rule 2b: the packages of JarLens at every level and the dependencies between them. A group of two or more packages
 * that depend on each other in a cycle must be a parent with its direct children (the definition of the reports,
 * `CycleComponentCalculator.parentChildPackages`); any other cycle fails and names its packages.
 */
private class PackageCyclesAreParentAndChildren : ArchCondition<JavaClass>(
    "have only parent and child package cycles"
) {
    private val dependencies = HashMap<String, MutableSet<String>>()

    override fun init(allObjectsToTest: Collection<JavaClass>) {
        val own = allObjectsToTest.map { it.name }.toSet()
        dependencies.clear()
        allObjectsToTest.forEach { cls ->
            val targets = dependencies.getOrPut(cls.packageName) { HashSet() }
            cls.directDependenciesFromSelf
                .map { it.targetClass }
                .filter { it.name in own && it.packageName != cls.packageName }
                .forEach { target ->
                    targets.add(target.packageName)
                    dependencies.getOrPut(target.packageName) { HashSet() }
                }
        }
    }

    override fun check(item: JavaClass, events: ConditionEvents) = Unit

    override fun finish(events: ConditionEvents) {
        val graph = dependencies.mapValues { (_, targets) -> targets.sorted() }
        TarjanScc(graph).components().filter { it.size >= 2 }.forEach { component ->
            val members = component.sorted()
            val arcs = members.flatMap { from ->
                graph.getValue(from).filter { it in component }.map { CycleComponentCalculator.Edge(from, it, 1) }
            }
            if (!CycleComponentCalculator.parentChildPackages(members, arcs)) {
                events.add(
                    SimpleConditionEvent.violated(
                        members,
                        "Packages ${members.joinToString()} depend on each other in a cycle that is not a parent " +
                            "with its direct children"
                    )
                )
            }
        }
    }
}

/**
 * The target rules of `18-ARCHITECTURE.md` diagram 1. None has a violation left, so every one is checked plainly.
 */
private val RULES: Map<String, ArchRule> = mapOf(
    "rule 1: layers cli, export/analysis, parser/reader, filter, pipeline, model; each used only from above" to layers,
    "rule 2: no cycles between the top-level packages" to
        slices().matching("com.github.chriskn.jarlens.(*)..").should().beFreeOfCycles(),
    "rule 2b: a package cycle at any level is a parent with its direct children" to
        classes().should(PackageCyclesAreParentAndChildren()).allowEmptyShould(true),
    "rule 3a: the model uses only itself, the JDK, the Kotlin standard library, JGraphT, kotlinx.serialization" to
        noClasses().that().resideInAPackage("com.github.chriskn.jarlens.model..")
            .should().dependOnClassesThat().resideOutsideOfPackages(
                "com.github.chriskn.jarlens.model..",
                "java..",
                "kotlin..",
                "org.jetbrains.annotations..",
                "org.jgrapht..",
                "kotlinx.serialization.."
            ),
    "rule 3b: the model does not use kotlinx.serialization" to
        noClasses().that().resideInAPackage("com.github.chriskn.jarlens.model..")
            .should().dependOnClassesThat().resideInAPackage("kotlinx.serialization.."),
    "rule 4a: ASM only in reader and parser" to
        noClasses().that().resideOutsideOfPackages(
            "com.github.chriskn.jarlens.reader..",
            "com.github.chriskn.jarlens.parser.."
        )
            .should().dependOnClassesThat().resideInAPackage("org.objectweb.asm.."),
    "rule 4b: JGraphT only in model.graph and analysis" to
        noClasses().that().resideOutsideOfPackages(
            "com.github.chriskn.jarlens.model.graph..",
            "com.github.chriskn.jarlens.analysis.."
        )
            .should().dependOnClassesThat().resideInAPackage("org.jgrapht.."),
    "rule 4c: kaml only in the threshold loader" to
        library("com.charleskorn.kaml..", ".*\\.ThresholdLoader(Kt)?(\\$.*)?"),
    "rule 4d: POI only in the Excel writer" to
        library(
            "org.apache.poi..",
            compiled(
                "com.github.chriskn.jarlens.export.table.excel.ExcelExporter",
                "com.github.chriskn.jarlens.export.table.excel.ExcelCells"
            )
        ),
    "rule 4e: kotlinx.html only in the HTML writers" to
        library(
            "kotlinx.html..",
            compiled("com.github.chriskn.jarlens.export.html.HtmlReportGenerator")
        ),
    // Judgment is data in model.thresholds; parsing and reading know nothing of it (the colors and texts of the writers
    // and the CLI that loads a config are the other users)
    "rule 5: only model, analysis, export and cli use thresholds" to
        noClasses().that().resideOutsideOfPackages(
            "com.github.chriskn.jarlens.model..",
            "com.github.chriskn.jarlens.analysis..",
            "com.github.chriskn.jarlens.export..",
            "com.github.chriskn.jarlens.cli.."
        ).should().dependOnClassesThat().resideInAPackage("com.github.chriskn.jarlens.model.thresholds.."),
    "rule 6: steps live in reader, parser or analysis and use no other step" to
        CompositeArchRule.of(
            classes().that().implement(Step::class.java)
                .should().resideInAnyPackage(
                    "com.github.chriskn.jarlens.reader..",
                    "com.github.chriskn.jarlens.parser..",
                    "com.github.chriskn.jarlens.analysis.."
                )
                .allowEmptyShould(true)
        ).and(
            noClasses().that().implement(Step::class.java)
                .should().dependOnClassesThat().implement(Step::class.java)
                .allowEmptyShould(true)
        ),
    "rule 7: export uses no other JarLens package than the model and the AnalysisResult" to
        noClasses().that().resideInAPackage("com.github.chriskn.jarlens.export..")
            .should().dependOnClassesThat(otherJarLensPackagesThanExportAndModel)
)

class ArchitectureTest : FunSpec({

    val classes: JavaClasses = ClassFileImporter()
        .withImportOption(ImportOption.DoNotIncludeTests())
        .importPackages("com.github.chriskn.jarlens")

    RULES.forEach { (description, rule) ->
        test(description) {
            rule.`as`(description).check(classes)
        }
    }
})
