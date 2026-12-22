package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.FieldRef
import com.github.chriskn.jarlens.model.code.Method
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.AFFERENT_COUPLING_CLASS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.AFFERENT_COUPLING_PKG
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.ATFD_CLASS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.ATFD_CLASSES
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.ATFD_CLASSES_RESOLVED
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.ATFD_METHOD
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.ATFD_RESOLVED_CLASS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.ATFD_RESOLVED_METHOD
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.AVG_CBO_PKG
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.COUPLING_BETWEEN_OBJECTS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.COUPLING_FACTOR
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.DISTINCT_CALLED_CLASSES
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.EFFERENT_COUPLING_CLASS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.EFFERENT_COUPLING_PKG
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.FAN_IN
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.FAN_OUT
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.INSTABILITY_CLASS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.INSTABILITY_PKG
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.INTERNAL_COUPLING
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.INTERNAL_DEPENDENCIES
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_AVG_CA
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_AVG_CBO
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_AVG_CE
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_AVG_INSTABILITY
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_MAX_CA
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_MAX_CBO
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_MAX_CE
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_MAX_INSTABILITY
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.JAR_MIN_INSTABILITY
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.RESPONSE_FOR_CLASS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.TOTAL_COUPLING_CLASS
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.TOTAL_COUPLING_PKG
import com.github.chriskn.jarlens.model.metrics.MetricValues

/**
 * COUPLING: calls between methods, dependencies between classes and packages, and access to foreign data (ATFD).
 * The class and package dependencies are read from the code graph.
 */
internal object CouplingMetrics {
    fun method(method: Method, out: MetricValues.Builder) {
        val fanIn = method.incomingCalls.size
        val fanOut = method.outgoingCalls.size
        out[DISTINCT_CALLED_CLASSES] =
            method.outgoingCalls.filter { it.toClass != it.fromClass }.mapTo(mutableSetOf()) { it.toClass }.size
        out[ATFD_METHOD] = method.foreignDataAccesses.size
        out[ATFD_RESOLVED_METHOD] = (method.foreignDataAccesses + method.resolvedAccessorData).size
        out[FAN_IN] = fanIn
        out[FAN_OUT] = fanOut
        out[COUPLING_FACTOR] = instability(fanOut, fanIn)
    }

    fun cls(input: ClassInput, out: MetricValues.Builder) {
        val cls = input.cls
        val node = checkNotNull(input.graph.classNamed(cls.name)) { "${cls.name} is not in the code graph" }
        val dependents = input.graph.dependentsOf(node).keys
        val dependencies = input.graph.dependenciesOf(node).keys
        val afferent = dependents.size
        val efferent = dependencies.size
        val foreign = cls.methods.flatMapTo(HashSet()) { it.foreignDataAccesses }
        val foreignResolved = cls.methods.flatMapTo(HashSet()) { it.foreignDataAccesses + it.resolvedAccessorData }

        out[AFFERENT_COUPLING_CLASS] = afferent
        out[EFFERENT_COUPLING_CLASS] = efferent
        out[TOTAL_COUPLING_CLASS] = afferent + efferent
        out[INSTABILITY_CLASS] = instability(efferent, afferent)
        out[COUPLING_BETWEEN_OBJECTS] = (dependents + dependencies).size
        out[INTERNAL_COUPLING] = internalCoupling(cls)
        out[RESPONSE_FOR_CLASS] = responseForClass(cls)
        out[ATFD_CLASS] = foreign.size
        out[ATFD_CLASSES] = owners(foreign)
        out[ATFD_RESOLVED_CLASS] = foreignResolved.size
        out[ATFD_CLASSES_RESOLVED] = owners(foreignResolved)
    }

    fun pkg(input: PackageInput, out: MetricValues.Builder) {
        out[INTERNAL_DEPENDENCIES] = internalDependencies(input)
        out[AFFERENT_COUPLING_PKG] = input.afferent
        out[EFFERENT_COUPLING_PKG] = input.efferent
        out[TOTAL_COUPLING_PKG] = input.afferent + input.efferent
        out[INSTABILITY_PKG] = instability(input.efferent, input.afferent)
        out[AVG_CBO_PKG] = average(input.classes.map { it.int(COUPLING_BETWEEN_OBJECTS) })
    }

    fun jar(input: JarInput, out: MetricValues.Builder) {
        val afferent = input.packageValues.map { it.int(AFFERENT_COUPLING_PKG) }
        val efferent = input.packageValues.map { it.int(EFFERENT_COUPLING_PKG) }
        val instabilities = input.packageValues.map { it[INSTABILITY_PKG] }.filter { !it.isNaN() }
        val cbos = input.classes.map { it.int(COUPLING_BETWEEN_OBJECTS) }
        out[JAR_AVG_CA] = average(afferent)
        out[JAR_MAX_CA] = afferent.maxOrNull() ?: 0
        out[JAR_AVG_CE] = average(efferent)
        out[JAR_MAX_CE] = efferent.maxOrNull() ?: 0
        // An average over packages that all have no coupling is NaN, as in the JAR summary of 0.7.1
        out[JAR_AVG_INSTABILITY] = if (input.packageValues.isEmpty()) 0.0 else instabilities.average()
        out[JAR_MIN_INSTABILITY] = instabilities.minOrNull() ?: 0.0
        out[JAR_MAX_INSTABILITY] = instabilities.maxOrNull() ?: 0.0
        out[JAR_AVG_CBO] = average(cbos)
        out[JAR_MAX_CBO] = cbos.maxOrNull() ?: 0
    }

    /** Class-to-class dependencies of the classes of the package on classes of the package itself. */
    fun internalDependencies(input: PackageInput): Int {
        val names = input.pkg.classes.mapTo(HashSet()) { it.name }
        return input.pkg.classes.sumOf { cls ->
            input.graph.dependenciesOf(cls.name).keys.count { it in names }
        }
    }

    /** I = Ce / (Ca + Ce), NaN without dependencies; also a method's coupling factor (fan-out over fan-in + out). */
    internal fun instability(outgoing: Int, incoming: Int): Double =
        if (incoming + outgoing == 0) Double.NaN else outgoing.toDouble() / (incoming + outgoing)

    private fun internalCoupling(cls: Class): Int = cls.methods.sumOf { method ->
        method.outgoingCalls.count { it.fromClass == cls.name && it.toClass == cls.name }
    }

    private fun responseForClass(cls: Class): Int {
        val externalCalls = cls.methods.flatMap { method ->
            method.outgoingCalls.filter { it.toClass != cls.name }.map { "${it.toDeclaringClass}#${it.toMethod}" }
        }.distinct().size
        return cls.methods.size + externalCalls
    }

    private fun owners(fields: Set<FieldRef>): Int = fields.mapTo(HashSet()) { it.owner }.size
}
