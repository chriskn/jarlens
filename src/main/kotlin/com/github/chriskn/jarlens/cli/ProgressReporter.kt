package com.github.chriskn.jarlens.cli

/**
 * Interface for reporting analysis progress to users.
 * Abstracts console output to enable different implementations
 * (simple console, Mordant, testing mocks).
 */
interface ProgressReporter {
    /**
     * Report that analysis is starting.
     * @param jarName Name of JAR file being analyzed
     */
    fun reportStart(jarName: String)

    /**
     * Report progress during bytecode parsing.
     * @param classesProcessed Number of classes processed so far
     * @param currentClass Name of class currently being processed
     */
    fun reportParsingProgress(classesProcessed: Int, currentClass: String)

    /**
     * Report that analysis phase is starting.
     * @param packageCount Total number of packages to analyze
     */
    fun reportAnalysisStart(packageCount: Int)

    /**
     * Report progress during package analysis.
     * @param current Current package number (1-based)
     * @param packageName Name of package being analyzed
     */
    fun reportPackageProgress(current: Int, packageName: String)

    /**
     * Report that export phase is starting.
     * @param format Export format being used
     */
    fun reportExportStart(format: String)

    /**
     * Report analysis completion with summary statistics.
     * @param packageCount Total packages analyzed
     * @param classCount Total classes found
     * @param packageCycleCount Number of package-level cycles detected
     * @param classCycleCount Number of class-level cycles detected
     * @param outputPath Path where report was saved
     */
    fun reportComplete(
        packageCount: Int,
        classCount: Int,
        packageCycleCount: Int,
        classCycleCount: Int,
        outputPath: String
    )
}
