package com.jarlens.architecture

import com.jarlens.pipeline.Step
import com.tngtech.archunit.base.DescribedPredicate.not
import com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage
import com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage
import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.ArchRule
import com.tngtech.archunit.lang.CompositeArchRule
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import com.tngtech.archunit.library.Architectures.layeredArchitecture
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices
import com.tngtech.archunit.library.freeze.FreezingArchRule
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.util.Properties

private const val MAIN = "Main"
private const val CLI = "Cli"
private const val EXPORT = "Export"
private const val ANALYZER = "Analyzer"
private const val PARSER = "Parser"
private const val READER = "Reader"
private const val FILTER = "Filter"
private const val PIPELINE = "Pipeline"
private const val MODEL = "Model"

/** Rule 1: cli → export / analyzer → parser / reader → filter → pipeline → model; a layer is only used from above. */
private val layers: ArchRule = layeredArchitecture().consideringOnlyDependenciesInLayers()
    .layer(MAIN).definedBy("com.jarlens")
    .layer(CLI).definedBy("com.jarlens.cli..")
    .layer(EXPORT).definedBy("com.jarlens.export..")
    .layer(ANALYZER).definedBy("com.jarlens.analyzer..")
    .layer(PARSER).definedBy("com.jarlens.parser..")
    .layer(READER).definedBy("com.jarlens.reader..")
    .layer(FILTER).definedBy("com.jarlens.filter..")
    .optionalLayer(PIPELINE).definedBy("com.jarlens.pipeline..")
    .layer(MODEL).definedBy("com.jarlens.model..")
    .whereLayer(MAIN).mayNotBeAccessedByAnyLayer()
    .whereLayer(CLI).mayOnlyBeAccessedByLayers(MAIN)
    .whereLayer(EXPORT).mayOnlyBeAccessedByLayers(MAIN, CLI)
    .whereLayer(ANALYZER).mayOnlyBeAccessedByLayers(MAIN, CLI)
    .whereLayer(PARSER).mayOnlyBeAccessedByLayers(MAIN, CLI, EXPORT, ANALYZER)
    .whereLayer(READER).mayOnlyBeAccessedByLayers(MAIN, CLI, EXPORT, ANALYZER)
    .whereLayer(FILTER).mayOnlyBeAccessedByLayers(MAIN, CLI, EXPORT, ANALYZER, PARSER, READER)
    .whereLayer(PIPELINE).mayOnlyBeAccessedByLayers(MAIN, CLI, EXPORT, ANALYZER, PARSER, READER, FILTER)
    .whereLayer(MODEL).mayOnlyBeAccessedByLayers(MAIN, CLI, EXPORT, ANALYZER, PARSER, READER, FILTER, PIPELINE)

/** Rule 4: a library may only be used where it belongs. */
private fun library(libraryPackage: String, allowedClasses: String): ArchRule =
    noClasses().that().haveNameNotMatching(allowedClasses)
        .should().dependOnClassesThat().resideInAPackage(libraryPackage)

private val otherJarLensPackagesThanExportAndModel =
    resideInAPackage("com.jarlens..").and(not(resideInAnyPackage("com.jarlens.export..", "com.jarlens.model..")))

/** A class and the classes the Kotlin compiler derives from it (file facade, nested, lambdas). */
private fun compiled(vararg qualifiedNames: String): String =
    qualifiedNames.joinToString("|", "(", ")(Kt)?(\\$.*)?") { Regex.escape(it) }

/**
 * The target rules of `18-ARCHITECTURE.md` diagram 1 (18-02 step 1b, `18-02-PLAN.md`). Today's violations are frozen
 * in `src/test/resources/archunit_store/`: a new violation fails, a fixed one leaves the store, and the store only
 * shrinks. Rule 5 (judgment in one place) follows in 18-05, when the threshold classes exist.
 */
private val RULES: Map<String, ArchRule> = mapOf(
    "rule 1: layers cli, export/analyzer, parser/reader, filter, pipeline, model; each used only from above" to layers,
    "rule 2: no cycles between the top-level packages" to
        slices().matching("com.jarlens.(*)..").should().beFreeOfCycles(),
    "rule 3a: the model uses only itself, the JDK, the Kotlin standard library, JGraphT, kotlinx.serialization" to
        noClasses().that().resideInAPackage("com.jarlens.model..")
            .should().dependOnClassesThat().resideOutsideOfPackages(
                "com.jarlens.model..",
                "java..",
                "kotlin..",
                "org.jetbrains.annotations..",
                "org.jgrapht..",
                "kotlinx.serialization.."
            ),
    // Due at the end of phase 19, when the LLM report DTOs of model.llm move to their writer (PO, 2026-11-15)
    "rule 3b: the model does not use kotlinx.serialization" to
        noClasses().that().resideInAPackage("com.jarlens.model..")
            .should().dependOnClassesThat().resideInAPackage("kotlinx.serialization.."),
    "rule 4a: ASM only in reader and parser" to
        noClasses().that().resideOutsideOfPackages("com.jarlens.reader..", "com.jarlens.parser..")
            .should().dependOnClassesThat().resideInAPackage("org.objectweb.asm.."),
    "rule 4b: JGraphT only in model.graph and analyzer" to
        noClasses().that().resideOutsideOfPackages("com.jarlens.model.graph..", "com.jarlens.analyzer..")
            .should().dependOnClassesThat().resideInAPackage("org.jgrapht.."),
    "rule 4c: kaml only in the threshold loader" to
        library("com.charleskorn.kaml..", ".*\\.ThresholdLoader(Kt)?(\\$.*)?"),
    "rule 4d: POI only in the Excel writer" to
        library("org.apache.poi..", compiled("com.jarlens.export.ExcelExporter")),
    "rule 4e: kotlinx.html only in the HTML writers" to
        library(
            "kotlinx.html..",
            compiled("com.jarlens.export.HtmlReportGenerator", "com.jarlens.export.MultiFileReportGenerator")
        ),
    // Judgment is data in model.thresholds; parsing and reading know nothing of it (the colors and texts of the writers
    // and the CLI that loads a config are the other users)
    "rule 5: only model, analyzer, export and cli use thresholds" to
        noClasses().that().resideOutsideOfPackages(
            "com.jarlens.model..",
            "com.jarlens.analyzer..",
            "com.jarlens.export..",
            "com.jarlens.cli.."
        ).should().dependOnClassesThat().resideInAPackage("com.jarlens.model.thresholds.."),
    "rule 6: steps live in reader, parser or analyzer and use no other step" to
        CompositeArchRule.of(
            classes().that().implement(Step::class.java)
                .should().resideInAnyPackage("com.jarlens.reader..", "com.jarlens.parser..", "com.jarlens.analyzer..")
                .allowEmptyShould(true)
        ).and(
            noClasses().that().implement(Step::class.java)
                .should().dependOnClassesThat().implement(Step::class.java)
                .allowEmptyShould(true)
        ),
    "rule 7: export uses no other JarLens package than the model" to
        noClasses().that().resideInAPackage("com.jarlens.export..")
            .should().dependOnClassesThat(otherJarLensPackagesThanExportAndModel)
)

private val FROZEN = setOf("rule 3b: the model does not use kotlinx.serialization")

class ArchitectureTest : FunSpec({

    val classes: JavaClasses = ClassFileImporter()
        .withImportOption(ImportOption.DoNotIncludeTests())
        .importPackages("com.jarlens")

    RULES.forEach { (description, rule) ->
        test(description) {
            // Only rule 3b is still frozen (due at the end of phase 19); the others have no violation left
            if (description in FROZEN) {
                FreezingArchRule.freeze(rule.`as`(description)).check(classes)
            } else {
                rule.`as`(description).check(classes)
            }
        }
    }

    test("a frozen violation stays known when only a signature changes, not when the dependency changes") {
        val matcher = SignatureIgnoringLineMatcher()
        val frozen = "Constructor <a.B.<init>(x.C, boolean)> calls constructor <r.R.<init>()> in (B.kt:23)"
        val otherParameters = "Constructor <a.B.<init>(boolean)> calls constructor <r.R.<init>()> in (B.kt:19)"
        val otherTarget = "Constructor <a.B.<init>(boolean)> calls constructor <r.S.<init>()> in (B.kt:23)"
        val lambda = "Method <a.B.run\$lambda\$0()> calls <r.R.go()>"
        val otherLambdaNumber = "Method <a.B.run\$lambda\$3()> calls <r.R.go()>"
        val otherMethod = "Method <a.B.parse()> calls <r.R.go()>"

        matcher.matches(frozen, otherParameters) shouldBe true
        matcher.matches(lambda, otherLambdaNumber) shouldBe true
        matcher.matches(frozen, otherTarget) shouldBe false
        matcher.matches(lambda, otherMethod) shouldBe false
    }

    test("the frozen violations are never refrozen") {
        val properties = Properties()
        checkNotNull(ArchitectureTest::class.java.classLoader.getResourceAsStream("archunit.properties"))
            .use { properties.load(it) }
        properties.getProperty("freeze.refreeze", "false").trim().toBoolean() shouldBe false
    }
})
