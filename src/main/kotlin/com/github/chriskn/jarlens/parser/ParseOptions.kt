package com.github.chriskn.jarlens.parser

import com.github.chriskn.jarlens.filter.ExclusionFilter
import com.github.chriskn.jarlens.parser.resolve.FrameworkAnnotations
import com.github.chriskn.jarlens.parser.resolve.NestNames

/** The options of the Resolve and FilterAndMerge stages: `--merge-nested`, exclusions and framework annotations. */
data class ParseOptions(
    val mergeNested: Boolean = false,
    val exclusionFilter: ExclusionFilter = ExclusionFilter.NONE,
    val frameworkAnnotations: FrameworkAnnotations = FrameworkAnnotations.DEFAULT
) {
    /**
     * True if the user exclusion filter removes the class. With --merge-nested, nested classes of an
     * excluded class are removed too; otherwise the merge would recreate the excluded class.
     */
    fun isExcluded(className: String): Boolean {
        if (exclusionFilter.isEmpty) return false
        val excludedByParent = mergeNested && exclusionFilter.shouldExclude(NestNames.root(className))
        return exclusionFilter.shouldExclude(className) || excludedByParent
    }
}
