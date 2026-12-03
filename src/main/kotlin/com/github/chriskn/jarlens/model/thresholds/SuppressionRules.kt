package com.github.chriskn.jarlens.model.thresholds

import com.github.chriskn.jarlens.model.code.ClassKind

/**
 * The rules that mark a violation as expected for the kind of class (the `suppression:` section of the thresholds):
 * the violation stays in the report with a reason, and is left out of the counts after the filter. A part that is
 * null is not set: that rule does not fire. A rule is data, like every threshold, and `--thresholds` can change it.
 *
 * - [godClassKinds], [lowCohesionKinds], [highCouplingKinds]: classes of these kinds are not reported for that
 *   violation (`kind:<Kind>`).
 * - [godClassMaxCbo]: a class that breaks the WMC limit but whose CBO satisfies this condition is big, not coupled
 *   (`rule:wmc-cbo`).
 * - [entityAnnotations]: simple names of framework annotations that mark an entity-like class; with the accessor
 *   ratio of a data holder such a class is not reported for low cohesion (`rule:entity-accessors`).
 * - [leafAfferent], [leafEfferent]: a package whose Ca and Ce satisfy these conditions is a leaf (`leaf-package`).
 * - [dataPackageShare]: a package whose Data Class Share satisfies this condition is a data package.
 * - [generatedMethods]: a generated method is not reported for complexity (`generated-method`).
 */
data class SuppressionRules(
    val godClassKinds: Set<ClassKind>? = null,
    val godClassMaxCbo: Condition? = null,
    val lowCohesionKinds: Set<ClassKind>? = null,
    val entityAnnotations: Set<String>? = null,
    val highCouplingKinds: Set<ClassKind>? = null,
    val leafAfferent: Condition? = null,
    val leafEfferent: Condition? = null,
    val dataPackageShare: Condition? = null,
    val generatedMethods: Boolean? = null
) {
    /** These rules with the parts of [overrides] that are set; a part is replaced as a whole. */
    fun overriddenBy(overrides: SuppressionRules) = SuppressionRules(
        godClassKinds = overrides.godClassKinds ?: godClassKinds,
        godClassMaxCbo = overrides.godClassMaxCbo ?: godClassMaxCbo,
        lowCohesionKinds = overrides.lowCohesionKinds ?: lowCohesionKinds,
        entityAnnotations = overrides.entityAnnotations ?: entityAnnotations,
        highCouplingKinds = overrides.highCouplingKinds ?: highCouplingKinds,
        leafAfferent = overrides.leafAfferent ?: leafAfferent,
        leafEfferent = overrides.leafEfferent ?: leafEfferent,
        dataPackageShare = overrides.dataPackageShare ?: dataPackageShare,
        generatedMethods = overrides.generatedMethods ?: generatedMethods
    )

    /** The rules that are set, as id and text, for the thresholds a report echoes; [describe] writes a condition. */
    fun entries(describe: (Condition) -> String): List<Pair<String, String>> = listOfNotNull(
        godClassKinds?.let { "suppression.godClass.kinds" to it.joinToString(";") { kind -> kind.label } },
        godClassMaxCbo?.let { "suppression.godClass.maxCbo" to describe(it) },
        lowCohesionKinds?.let { "suppression.lowCohesionClass.kinds" to it.joinToString(";") { kind -> kind.label } },
        entityAnnotations?.let { "suppression.lowCohesionClass.entityAnnotations" to it.joinToString(";") },
        highCouplingKinds?.let { "suppression.highCouplingClass.kinds" to it.joinToString(";") { kind -> kind.label } },
        leafAfferent?.let { "suppression.unstablePackage.afferent" to describe(it) },
        leafEfferent?.let { "suppression.unstablePackage.efferent" to describe(it) },
        dataPackageShare?.let { "suppression.dataPackage.share" to describe(it) },
        generatedMethods?.let { "suppression.highComplexityMethod.generatedMethods" to it.toString() }
    )
}
