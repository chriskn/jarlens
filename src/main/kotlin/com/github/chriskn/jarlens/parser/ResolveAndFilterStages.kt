package com.github.chriskn.jarlens.parser

import com.github.chriskn.jarlens.model.jar.JarContents
import com.github.chriskn.jarlens.parser.resolve.ClassKindResolver
import com.github.chriskn.jarlens.parser.resolve.ClassMerger
import com.github.chriskn.jarlens.parser.resolve.ForeignDataResolver
import com.github.chriskn.jarlens.parser.resolve.FrameworkResolver
import com.github.chriskn.jarlens.parser.resolve.MethodKindResolver
import com.github.chriskn.jarlens.pipeline.ResultKey
import com.github.chriskn.jarlens.pipeline.Results
import com.github.chriskn.jarlens.pipeline.Stage
import com.github.chriskn.jarlens.pipeline.Step

/** A step of the Resolve or FilterAndMerge stage: new parsed classes from earlier results. */
private class ClassesStep(
    override val name: String,
    override val produces: ResultKey<List<ParsedClass>>,
    override val needs: Set<ResultKey<*>>,
    private val transform: (Results) -> List<ParsedClass>
) : Step<List<ParsedClass>> {
    override fun run(results: Results): List<ParsedClass> = transform(results)
}

/**
 * The Resolve and FilterAndMerge stages. Their steps run one after another; the order is part of the result.
 * - **Resolve** classifies classes and methods while every declaring class is still separate, so companions,
 *   synthetic accessors of other classes and the JAR boundary are known. Foreign data needs the kinds, and the true
 *   declaring classes and supertypes of fields. Framework reasons need the return types of all classes and must not
 *   pass from a nested class to its outer class. A companion's class kind needs its outer class.
 * - **FilterAndMerge** decides which classes the analysis sees: anonymous classes merged, Kotlin artifacts dropped,
 *   user exclusions applied, nested classes merged with `--merge-nested`, and local classes left without host
 *   dropped.
 */
object ResolveAndFilterStages {
    /** Input: the options. */
    val OPTIONS = ResultKey<ParseOptions>("parseOptions")

    val CLASS_KINDS = ResultKey<List<ParsedClass>>("classKinds")
    val METHOD_KINDS = ResultKey<List<ParsedClass>>("methodKinds")
    val FOREIGN_DATA = ResultKey<List<ParsedClass>>("foreignData")
    val FRAMEWORK = ResultKey<List<ParsedClass>>("framework")
    val ANONYMOUS_MERGED = ResultKey<List<ParsedClass>>("anonymousMerged")
    val WITHOUT_KOTLIN_ARTIFACTS = ResultKey<List<ParsedClass>>("withoutKotlinArtifacts")
    val INCLUDED = ResultKey<List<ParsedClass>>("included")
    val NESTED_MERGED = ResultKey<List<ParsedClass>>("nestedMerged")

    /** The classes the analysis sees: the result of the FilterAndMerge stage. */
    val ANALYSED_CLASSES = ResultKey<List<ParsedClass>>("analysedClasses")

    /**
     * Kotlin compiler-generated classes, dropped BEFORE any class merging so their content is never absorbed into
     * parent metrics when --merge-nested runs (after the merge, the methods and CC would already be in the parent):
     * - `$WhenMappings`: ordinal lookup tables for `when` on enums; `<clinit>` uses try/catch per enum constant that
     *   inflates CC artificially;
     * - `$$serializer`: kotlinx.serialization serializer classes; 8 boilerplate methods (~15-23 WMC) per type;
     * - `$DefaultImpls`: Java 7 compatibility holders for interface default methods.
     */
    private val KOTLIN_ARTIFACT_SUFFIXES = listOf("\$WhenMappings", "\$\$serializer", "\$DefaultImpls")

    /** The two stages; they read the parsed classes under [parsed] and the service entries of [contents]. */
    fun stages(parsed: ResultKey<ParsedJar>, contents: ResultKey<JarContents>): List<Stage> =
        listOf(resolve(parsed, contents), filterAndMerge())

    private fun resolve(parsed: ResultKey<ParsedJar>, contents: ResultKey<JarContents>) = Stage(
        "Resolve",
        listOf(
            ClassesStep(
                "ResolveClassKinds",
                CLASS_KINDS,
                setOf(parsed)
            ) { ClassKindResolver.resolve(it[parsed].classes) },
            ClassesStep("ResolveMethodKinds", METHOD_KINDS, setOf(CLASS_KINDS)) {
                MethodKindResolver.resolve(it[CLASS_KINDS])
            },
            ClassesStep("ResolveForeignData", FOREIGN_DATA, setOf(METHOD_KINDS, OPTIONS)) {
                ForeignDataResolver.resolve(it[METHOD_KINDS], it[OPTIONS]::isExcluded)
            },
            ClassesStep("ResolveFramework", FRAMEWORK, setOf(FOREIGN_DATA, contents, OPTIONS)) {
                val options = it[OPTIONS]
                FrameworkResolver.resolve(
                    it[FOREIGN_DATA],
                    it[contents].serviceEntries,
                    options.frameworkAnnotations,
                    options::isExcluded
                )
            }
        )
    )

    private fun filterAndMerge() = Stage(
        "FilterAndMerge",
        listOf(
            // Anonymous and lambda classes are implementation details of their host: always merged
            ClassesStep("MergeAnonymousClasses", ANONYMOUS_MERGED, setOf(FRAMEWORK)) {
                ClassMerger.mergeAnonymousClasses(it[FRAMEWORK])
            },
            ClassesStep("DropKotlinArtifacts", WITHOUT_KOTLIN_ARTIFACTS, setOf(ANONYMOUS_MERGED)) {
                it[ANONYMOUS_MERGED].filterNot(::isKotlinArtifact)
            },
            // Before merging named nested classes, so that patterns on nested classes (e.g. *$Builder) still
            // match with --merge-nested
            ClassesStep("ApplyExclusions", INCLUDED, setOf(WITHOUT_KOTLIN_ARTIFACTS, OPTIONS)) {
                included(it[WITHOUT_KOTLIN_ARTIFACTS], it[OPTIONS])
            },
            ClassesStep("MergeNestedClasses", NESTED_MERGED, setOf(INCLUDED, OPTIONS)) {
                if (it[OPTIONS].mergeNested) ClassMerger.mergeNestedClasses(it[INCLUDED]) else it[INCLUDED]
            },
            // Anonymous and local classes whose enclosing class is not in the JAR
            ClassesStep(
                "DropLocalClasses",
                ANALYSED_CLASSES,
                setOf(NESTED_MERGED)
            ) { it[NESTED_MERGED].filterNot(::isLocal) }
        )
    )

    private fun isKotlinArtifact(parsed: ParsedClass): Boolean =
        KOTLIN_ARTIFACT_SUFFIXES.any { parsed.name.endsWith(it) }

    private fun included(classes: List<ParsedClass>, options: ParseOptions): List<ParsedClass> =
        if (options.exclusionFilter.isEmpty) classes else classes.filter { !options.isExcluded(it.name) }

    private fun isLocal(parsed: ParsedClass): Boolean =
        parsed.innerClassInfo?.isAnonymous == true || parsed.innerClassInfo?.isLocal == true
}
