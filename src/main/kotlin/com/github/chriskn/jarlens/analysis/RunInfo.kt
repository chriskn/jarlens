package com.github.chriskn.jarlens.analysis

/** What the analysis does not know by itself but the summary reports: the tool version and the option files. */
data class RunInfo(
    val jarlensVersion: String = "unknown",
    val frameworkAnnotationsFile: String? = null,
    val thresholdsFile: String? = null,
    val top: Int = DEFAULT_TOP
) {
    companion object {
        const val DEFAULT_TOP = 10
        const val MIN_TOP = 1
        const val MAX_TOP = 100
    }
}
