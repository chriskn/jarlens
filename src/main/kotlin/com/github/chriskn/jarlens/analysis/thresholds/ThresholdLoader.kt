package com.github.chriskn.jarlens.analysis.thresholds

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.charleskorn.kaml.YamlException
import com.charleskorn.kaml.YamlList
import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlScalar
import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.metrics.ValueDescriptor
import com.github.chriskn.jarlens.model.thresholds.Condition
import com.github.chriskn.jarlens.model.thresholds.DistributionRules
import com.github.chriskn.jarlens.model.thresholds.ExcludedMethod
import com.github.chriskn.jarlens.model.thresholds.ReviewCandidateRules
import com.github.chriskn.jarlens.model.thresholds.RuleSyntax
import com.github.chriskn.jarlens.model.thresholds.RuleSyntaxException
import com.github.chriskn.jarlens.model.thresholds.SummaryListRules
import com.github.chriskn.jarlens.model.thresholds.SuppressionRules
import com.github.chriskn.jarlens.model.thresholds.Threshold
import com.github.chriskn.jarlens.model.thresholds.ThresholdConfig
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File

/** A threshold config that cannot be used; the message names the file, the metric and the part. */
class ThresholdConfigException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

/** The parts of one threshold as the YAML writes them (see `default-thresholds.yaml`). */
@Serializable
private class RawThreshold {
    var colors: List<String>? = null
    var acceptable: String? = null
    var severity: List<String>? = null
    var healthPoints: List<String>? = null
    var classification: List<String>? = null
}

/**
 * Reads threshold configs: the defaults bundled in the JAR, or a file. The one place that knows the YAML library.
 * Every error stops the run with a [ThresholdConfigException] before a report is written: broken YAML, an unknown
 * metric id or part, and a malformed rule, color, severity or number.
 */
object ThresholdLoader {
    const val DEFAULTS_RESOURCE = "default-thresholds.yaml"
    private const val SUPPRESSION = "suppression"
    private const val REVIEW_CANDIDATES = "reviewCandidates"
    private const val DISTRIBUTIONS = "distributions"
    private const val SUMMARY_LISTS = "summaryLists"
    private val SECTIONS = setOf(SUPPRESSION, REVIEW_CANDIDATES, DISTRIBUTIONS, SUMMARY_LISTS)

    private val yaml = Yaml(configuration = YamlConfiguration(strictMode = true))
    private val serializer = MapSerializer(String.serializer(), RawThreshold.serializer())

    private val knownIds: Set<String> by lazy {
        MetricMetadata.entries.map { it.id }.toSet() + ValueDescriptor.entries.map { it.id } + ThresholdConfig.EXTRA_IDS
    }

    private val bundled: ThresholdConfig by lazy { readDefaults() }

    /** The ids of the thresholds that said component or package cohesion before the tangle names. */
    internal val OLD_METRIC_IDS = mapOf(
        "packageComponentSize" to "packageTangleSize",
        "packageParentChildComponent" to "packageParentChildTangle",
        "classComponentWithinPackage" to "classTangleWithinPackage",
        "classComponentAcrossPackages" to "classTangleAcrossPackages",
        "jarPackageComponentPercent" to "jarPackageTanglePercentWithoutParentChild",
        "jarAvgPackageCohesion" to "jarAvgRelationalCohesion"
    )

    /** The defaults of this JarLens version, read once. */
    fun defaults(): ThresholdConfig = bundled

    private fun readDefaults(): ThresholdConfig {
        // The file is bundled in the JAR; a missing resource is a packaging error
        val text = ThresholdLoader::class.java.classLoader.getResource(DEFAULTS_RESOURCE).readText(Charsets.UTF_8)
        return parse(text, DEFAULTS_RESOURCE)
    }

    /** The defaults with the overrides of the file at [path] applied (`--thresholds`). */
    fun withOverrides(path: String, onWarning: (String) -> Unit = {}): ThresholdConfig =
        defaults().overriddenBy(load(path, onWarning))

    /** The thresholds of the file at [path]; [onWarning] hears about names that are read but out of date. */
    fun load(path: String, onWarning: (String) -> Unit = {}): ThresholdConfig {
        val file = File(path)
        if (!file.isFile) throw ThresholdConfigException("Thresholds file not found: $path")
        return parse(file.readText(Charsets.UTF_8), path, onWarning)
    }

    /** The thresholds written in [text]; [source] names the file in messages, [onWarning] hears about old names. */
    fun parse(text: String, source: String, onWarning: (String) -> Unit = {}): ThresholdConfig {
        val (read, sections) = try {
            split(text)
        } catch (e: YamlException) {
            throw ThresholdConfigException("$source: ${e.message}", e)
        }
        val raw = renamedMetrics(read, source, onWarning)
        return ThresholdConfig(
            raw.mapValues { (id, parts) -> threshold(id, parts, source) },
            sections[SUPPRESSION]?.let { SectionReader(source, SUPPRESSION).suppression(it) } ?: SuppressionRules(),
            sections[REVIEW_CANDIDATES]
                ?.let { SectionReader(source, REVIEW_CANDIDATES, onWarning).reviewCandidates(it) }
                ?: ReviewCandidateRules(),
            sections[DISTRIBUTIONS]?.let { SectionReader(source, DISTRIBUTIONS).distributions(it) }
                ?: DistributionRules(),
            sections[SUMMARY_LISTS]?.let { SectionReader(source, SUMMARY_LISTS).summaryLists(it) }
                ?: SummaryListRules()
        )
    }

    /** The metrics under their current ids; an old id is read with a warning, and both in one file stop the run. */
    private fun renamedMetrics(
        raw: Map<String, RawThreshold>,
        source: String,
        onWarning: (String) -> Unit
    ): Map<String, RawThreshold> {
        val current = raw.toMutableMap()
        OLD_METRIC_IDS.forEach { (old, new) ->
            val value = current.remove(old) ?: return@forEach
            if (new in current) {
                throw ThresholdConfigException("$source: metric '$old' is the old name of '$new', name only '$new'")
            }
            current[new] = value
            onWarning("$source: $old is now $new. The old name will be removed in a later release")
        }
        return current
    }

    /** The metric entries, and the sections that are not metrics (suppression and the rules of the summary). */
    private fun split(text: String): Pair<Map<String, RawThreshold>, Map<String, YamlNode>> {
        val node = yaml.parseToYamlNode(text)
        if (node !is YamlMap) return yaml.decodeFromString(serializer, text) to emptyMap()
        val metrics = YamlMap(node.entries.filterKeys { it.content !in SECTIONS }, node.path)
        val sections = node.entries.filterKeys { it.content in SECTIONS }.mapKeys { it.key.content }
        return yaml.decodeFromYamlNode(serializer, metrics) to sections
    }

    private fun threshold(id: String, raw: RawThreshold, source: String): Threshold {
        if (id !in knownIds) throw ThresholdConfigException("$source: unknown metric '$id'")
        fun <T> part(name: String, build: () -> T): T = try {
            build()
        } catch (e: RuleSyntaxException) {
            throw ThresholdConfigException("$source: metric '$id', part '$name': ${e.message}", e)
        }
        return Threshold(
            colors = raw.colors?.let { part("colors") { RuleSyntax.parseRule(it, RuleSyntax::parseColor) } },
            acceptable = raw.acceptable?.let { part("acceptable") { RuleSyntax.parseCondition(it) } },
            severity = raw.severity?.let { part("severity") { RuleSyntax.parseRule(it, RuleSyntax::parseSeverity) } },
            healthPoints = raw.healthPoints?.let {
                part("healthPoints") { RuleSyntax.parseRule(it, RuleSyntax::parsePoints) }
            },
            classification = raw.classification?.let {
                part("classification") { RuleSyntax.parseRule(it, RuleSyntax::parseLabel) }
            }
        )
    }

    /**
     * Reads the `suppression:` section of a thresholds file (see `default-thresholds.yaml`) into [SuppressionRules].
     * A rule or a part the section does not know, a value of the wrong shape, an unknown class kind and a malformed
     * condition stop the run with a [ThresholdConfigException] that names the file, the rule and the part.
     */
    private class SectionReader(
        private val source: String,
        private val section: String,
        private val onWarning: (String) -> Unit = {}
    ) {
        fun suppression(node: YamlNode): SuppressionRules {
            val groups = map(node, null, RULES.keys)

            fun group(name: String): Group? = groups[name]?.let { Group(name, map(it, name, RULES.getValue(name))) }

            val godClass = group("godClass")
            val lowCohesion = group("lowCohesionClass")
            val highCoupling = group("highCouplingClass")
            val unstable = group("unstablePackage")
            val dataPackage = group("dataPackage")
            val complexity = group("highComplexityMethod")
            return SuppressionRules(
                godClassKinds = godClass?.kinds(),
                godClassMaxCbo = godClass?.condition("maxCbo"),
                lowCohesionKinds = lowCohesion?.kinds(),
                entityAnnotations = lowCohesion?.names("entityAnnotations"),
                highCouplingKinds = highCoupling?.kinds(),
                leafAfferent = unstable?.condition("afferent"),
                leafEfferent = unstable?.condition("efferent"),
                dataPackageShare = dataPackage?.condition("share"),
                generatedMethods = complexity?.flag("generatedMethods")
            )
        }

        fun reviewCandidates(node: YamlNode): ReviewCandidateRules {
            val parts = Group(null, renamed(map(node, null, REVIEW_PARTS + OLD_REVIEW_PARTS.keys, flat = true)))
            return ReviewCandidateRules(
                maxMethodCc = parts.condition("maxMethodCc"),
                topMethodCc = parts.condition("topMethodCc"),
                topMethodMaxLocals = parts.condition("topMethodMaxLocals"),
                wmc = parts.condition("wmc"),
                methodCount = parts.condition("methodCount")
            )
        }

        /** The parts of the review candidates under their current names; an old name is read with a warning. */
        private fun renamed(parts: Map<String, YamlNode>): Map<String, YamlNode> {
            val current = parts.toMutableMap()
            OLD_REVIEW_PARTS.forEach { (old, new) ->
                val value = current.remove(old) ?: return@forEach
                if (new in current) throw failure(null, old, "$old is the old name of $new, name only $new")
                current[new] = value
                onWarning(
                    "$source: $section.$old is now $section.$new. The old name will be removed in a later release"
                )
            }
            return current
        }

        fun distributions(node: YamlNode): DistributionRules {
            val parts = Group(null, map(node, null, DISTRIBUTION_PARTS, flat = true))
            return DistributionRules(
                logicKinds = parts.kinds("logicKinds", nonEmpty = true),
                methodExclude = parts.methodTypes("methodExclude"),
                minN = parts.number("minN", DistributionRules.MAX_MIN_N),
                confidence = parts.fraction("confidence")
            )
        }

        fun summaryLists(node: YamlNode): SummaryListRules {
            val parts = Group(null, map(node, null, SUMMARY_PARTS, flat = true))
            return SummaryListRules(
                zoneOfPainMinClasses = parts.number("zoneOfPainMinClasses", SummaryListRules.MAX_NUMBER),
                mostDependentMinClasses = parts.number("mostDependentMinClasses", SummaryListRules.MAX_NUMBER),
                topCriticalCount = parts.number("topCriticalCount", SummaryListRules.MAX_NUMBER),
                complexAndWidelyUsedMinWmc = parts.number(
                    "complexAndWidelyUsedMinWmc",
                    SummaryListRules.MAX_NUMBER,
                    min = 0
                ),
                complexAndWidelyUsedTangleFactor = parts.number(
                    "complexAndWidelyUsedTangleFactor",
                    SummaryListRules.MAX_NUMBER
                )
            )
        }

        private fun failure(
            rule: String?,
            part: String?,
            message: String,
            cause: Throwable? = null
        ): ThresholdConfigException {
            val where = listOfNotNull(rule?.let { "rule '$it'" }, part?.let { "part '$it'" }).joinToString(", ")
            return ThresholdConfigException(
                "$source: $section${if (where.isEmpty()) "" else ", $where"}: $message",
                cause
            )
        }

        /** The entries of [node], a map whose keys must be in [known]: the rules, or the parts of a [rule]. */
        private fun map(
            node: YamlNode,
            rule: String?,
            known: Set<String>,
            flat: Boolean = false
        ): Map<String, YamlNode> {
            if (node !is YamlMap) throw failure(rule, null, "expected a map, found ${node.javaClass.simpleName}")
            return node.entries.entries.associate { (key, value) ->
                val name = key.content
                if (name !in known) {
                    throw if (rule == null && !flat) {
                        failure(name, null, "unknown rule, known: ${known.joinToString()}")
                    } else {
                        failure(rule, name, "unknown part, known: ${known.joinToString()}")
                    }
                }
                name to value
            }
        }

        private inner class Group(private val rule: String?, private val parts: Map<String, YamlNode>) {
            fun kinds(part: String = "kinds", nonEmpty: Boolean = false): Set<ClassKind>? = parts[part]?.let { node ->
                val names = strings(node, part)
                if (nonEmpty && names.isEmpty()) throw failure(rule, part, "expected at least one class kind")
                names.map { name ->
                    ClassKind.entries.firstOrNull { it.label == name } ?: throw failure(
                        rule,
                        part,
                        "unknown class kind '$name', known: ${ClassKind.entries.joinToString(", ") { it.label }}"
                    )
                }.toSet()
            }

            fun methodTypes(part: String): Set<ExcludedMethod>? = parts[part]?.let { node ->
                strings(node, part).map { name ->
                    ExcludedMethod.entries.firstOrNull { it.label == name } ?: throw failure(
                        rule,
                        part,
                        "unknown method type '$name', known: ${ExcludedMethod.entries.joinToString(", ") { it.label }}"
                    )
                }.toSet()
            }

            fun fraction(part: String): Double? = parts[part]?.let { node ->
                (node as? YamlScalar)?.content?.toDoubleOrNull()?.takeIf { it > 0.0 && it < 1.0 }
                    ?: throw failure(rule, part, "expected a number above 0 and below 1")
            }

            fun names(part: String): Set<String>? = parts[part]?.let { strings(it, part).toSet() }

            fun condition(part: String): Condition? = parts[part]?.let { node ->
                val text = (node as? YamlScalar)?.content
                    ?: throw failure(rule, part, "expected a condition such as \"<= 15\"")
                try {
                    RuleSyntax.parseCondition(text)
                } catch (e: RuleSyntaxException) {
                    throw failure(rule, part, e.message.orEmpty(), e)
                }
            }

            fun number(part: String, max: Int, min: Int = 1): Int? = parts[part]?.let { node ->
                (node as? YamlScalar)?.content?.toIntOrNull()?.takeIf { it in min..max }
                    ?: throw failure(rule, part, "expected a whole number from $min to $max")
            }

            fun flag(part: String): Boolean? = parts[part]?.let { node ->
                (node as? YamlScalar)?.content?.toBooleanStrictOrNull()
                    ?: throw failure(rule, part, "expected true or false")
            }

            private fun strings(node: YamlNode, part: String): List<String> {
                if (node !is YamlList) throw failure(rule, part, "expected a list")
                return node.items.map { item ->
                    (item as? YamlScalar)?.content ?: throw failure(rule, part, "expected a list of names")
                }
            }
        }

        private companion object {
            val REVIEW_PARTS = setOf("maxMethodCc", "topMethodCc", "topMethodMaxLocals", "wmc", "methodCount")

            /** The names the top method parts had until 0.16.x, and what they are called now. */
            val OLD_REVIEW_PARTS = mapOf("hotspotMethodCc" to "topMethodCc", "hotspotMaxLocals" to "topMethodMaxLocals")
            val DISTRIBUTION_PARTS = setOf("logicKinds", "methodExclude", "minN", "confidence")
            val SUMMARY_PARTS = setOf(
                "zoneOfPainMinClasses",
                "mostDependentMinClasses",
                "topCriticalCount",
                "complexAndWidelyUsedMinWmc",
                "complexAndWidelyUsedTangleFactor"
            )

            /** The rules of the section and the parts each may have. */
            val RULES: Map<String, Set<String>> = mapOf(
                "godClass" to setOf("kinds", "maxCbo"),
                "lowCohesionClass" to setOf("kinds", "entityAnnotations"),
                "highCouplingClass" to setOf("kinds"),
                "unstablePackage" to setOf("afferent", "efferent"),
                "dataPackage" to setOf("share"),
                "highComplexityMethod" to setOf("generatedMethods")
            )
        }
    }
}
