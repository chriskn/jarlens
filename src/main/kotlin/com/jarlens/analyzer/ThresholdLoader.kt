package com.jarlens.analyzer

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.charleskorn.kaml.YamlException
import com.jarlens.model.MetricMetadata
import com.jarlens.model.ValueDescriptor
import com.jarlens.model.thresholds.RuleSyntax
import com.jarlens.model.thresholds.RuleSyntaxException
import com.jarlens.model.thresholds.Threshold
import com.jarlens.model.thresholds.ThresholdConfig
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

    private val yaml = Yaml(configuration = YamlConfiguration(strictMode = true))
    private val serializer = MapSerializer(String.serializer(), RawThreshold.serializer())

    private val knownIds: Set<String> by lazy {
        MetricMetadata.entries.map { it.id }.toSet() + ValueDescriptor.entries.map { it.id } + ThresholdConfig.EXTRA_IDS
    }

    private val bundled: ThresholdConfig by lazy { readDefaults() }

    /** The defaults of this JarLens version, read once. */
    fun defaults(): ThresholdConfig = bundled

    private fun readDefaults(): ThresholdConfig {
        // The file is bundled in the JAR; a missing resource is a packaging error
        val text = ThresholdLoader::class.java.classLoader.getResource(DEFAULTS_RESOURCE).readText(Charsets.UTF_8)
        return parse(text, DEFAULTS_RESOURCE)
    }

    /** The defaults with the overrides of the file at [path] applied (`--thresholds`). */
    fun withOverrides(path: String): ThresholdConfig = defaults().overriddenBy(load(path))

    /** The thresholds of the file at [path]. */
    fun load(path: String): ThresholdConfig {
        val file = File(path)
        if (!file.isFile) throw ThresholdConfigException("Thresholds file not found: $path")
        return parse(file.readText(Charsets.UTF_8), path)
    }

    /** The thresholds written in [text]; [source] names the file in error messages. */
    fun parse(text: String, source: String): ThresholdConfig {
        val raw = try {
            yaml.decodeFromString(serializer, text)
        } catch (e: YamlException) {
            throw ThresholdConfigException("$source: ${e.message}", e)
        }
        return ThresholdConfig(raw.mapValues { (id, parts) -> threshold(id, parts, source) })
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
}
