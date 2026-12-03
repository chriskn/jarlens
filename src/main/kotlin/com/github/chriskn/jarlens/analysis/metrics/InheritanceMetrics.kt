package com.github.chriskn.jarlens.analysis.metrics

import com.github.chriskn.jarlens.model.metrics.MetricMetadata.DEPTH_OF_INHERITANCE
import com.github.chriskn.jarlens.model.metrics.MetricMetadata.NUMBER_OF_CHILDREN
import com.github.chriskn.jarlens.model.metrics.MetricValues

/** INHERITANCE: depth of the inheritance tree and number of children, as the Model stage computed them. */
internal object InheritanceMetrics {
    fun cls(input: ClassInput, out: MetricValues.Builder) {
        out[DEPTH_OF_INHERITANCE] = input.cls.depthOfInheritance
        out[NUMBER_OF_CHILDREN] = input.cls.numberOfChildren
    }
}
