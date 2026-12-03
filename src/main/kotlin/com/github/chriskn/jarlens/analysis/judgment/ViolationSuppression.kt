package com.github.chriskn.jarlens.analysis.judgment

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.ClassKind
import com.github.chriskn.jarlens.model.findings.Violation
import com.github.chriskn.jarlens.model.findings.ViolationType
import com.github.chriskn.jarlens.model.metrics.MetricMetadata
import com.github.chriskn.jarlens.model.thresholds.SuppressionRules

/**
 * Marks the violations that are expected for the kind of class, by the rules of the thresholds (`suppression:`): the
 * violation stays in the catalog with its reason (`kind:<Kind>`, `rule:wmc-cbo`, `rule:entity-accessors`,
 * `generated-method`, `leaf-package`) and is left out of the counts after the filter. A rule that is not set does not
 * fire. [isDataHolder] says whether an accessor ratio is that of a class that holds data.
 */
internal class ViolationSuppression(
    private val rules: SuppressionRules,
    private val isDataHolder: (Double) -> Boolean = { false }
) {
    /** What the rules of a class violation need to know about the class. */
    data class ClassFacts(
        val kind: ClassKind,
        val cbo: Double,
        val dataHolder: Boolean,
        val frameworkReasons: List<String>
    )

    /** The reason a [type] violation of a class with [facts] is expected, or null if it is a finding. */
    fun classReason(type: ViolationType, facts: ClassFacts): String? = when (type) {
        ViolationType.GOD_CLASS ->
            kindReason(rules.godClassKinds, facts.kind)
                ?: WMC_CBO.takeIf { rules.godClassMaxCbo?.test(facts.cbo) == true }
        ViolationType.LOW_COHESION_CLASS ->
            kindReason(rules.lowCohesionKinds, facts.kind)
                ?: ENTITY_ACCESSORS.takeIf { facts.dataHolder && isEntity(facts.frameworkReasons) }
        ViolationType.HIGH_COUPLING_CLASS -> kindReason(rules.highCouplingKinds, facts.kind)
        else -> null
    }

    fun methodReason(generated: Boolean): String? =
        GENERATED_METHOD.takeIf { generated && rules.generatedMethods == true }

    fun packageReason(afferent: Double, efferent: Double): String? =
        LEAF_PACKAGE.takeIf {
            rules.leafAfferent?.test(afferent) == true && rules.leafEfferent?.test(efferent) == true
        }

    /** The [violations] with their reason and the framework reasons of their class. */
    fun mark(result: AnalysisResult.Success, violations: List<Violation>): List<Violation> {
        val classes = result.packages.flatMap { it.classes }.associateBy { it.name }
        return violations.map { violation ->
            val cls = violation.location.`class`?.let { classes[it] }
            val reason = when {
                violation.type == ViolationType.HIGH_COMPLEXITY_METHOD && cls != null ->
                    methodReason(isGenerated(cls, violation))
                cls != null -> classReason(violation.type, factsOf(result, cls))
                violation.type == ViolationType.UNSTABLE_PACKAGE -> packageReasonOf(result, violation)
                else -> null
            }
            violation.copy(suppressed = reason, frameworkInstantiated = cls?.frameworkInstantiated.orEmpty())
        }
    }

    private fun factsOf(result: AnalysisResult.Success, cls: Class): ClassFacts {
        val values = result.valuesOf(cls)
        return ClassFacts(
            kind = cls.kind,
            cbo = values[MetricMetadata.COUPLING_BETWEEN_OBJECTS],
            dataHolder = isDataHolder(values[MetricMetadata.ACCESSOR_RATIO]),
            frameworkReasons = cls.frameworkInstantiated
        )
    }

    private fun isGenerated(cls: Class, violation: Violation): Boolean =
        cls.methods.any {
            it.name == violation.location.method && it.descriptor == violation.location.descriptor &&
                cls.declaringClassOf(it) == (violation.location.declaringClass ?: cls.name) && it.isGenerated
        }

    private fun packageReasonOf(result: AnalysisResult.Success, violation: Violation): String? =
        result.packages.firstOrNull { it.name == violation.location.`package` }?.let { pkg ->
            val values = result.valuesOf(pkg)
            packageReason(
                values[MetricMetadata.AFFERENT_COUPLING_PKG],
                values[MetricMetadata.EFFERENT_COUPLING_PKG]
            )
        }

    private fun kindReason(kinds: Set<ClassKind>?, kind: ClassKind): String? =
        "kind:${kind.label}".takeIf { kinds?.contains(kind) == true }

    /** An entity-like class: one of the framework reasons is an annotation in the list of entity annotations. */
    private fun isEntity(frameworkReasons: List<String>): Boolean {
        val annotations = rules.entityAnnotations.orEmpty()
        return frameworkReasons.any { it.startsWith(ANNOTATION) && it.removePrefix(ANNOTATION) in annotations }
    }

    private companion object {
        const val ANNOTATION = "annotation:"
        const val WMC_CBO = "rule:wmc-cbo"
        const val ENTITY_ACCESSORS = "rule:entity-accessors"
        const val GENERATED_METHOD = "generated-method"
        const val LEAF_PACKAGE = "leaf-package"
    }
}
