package com.github.chriskn.jarlens.reader

import com.github.chriskn.jarlens.model.jar.JarContents
import com.github.chriskn.jarlens.pipeline.ResultKey
import com.github.chriskn.jarlens.pipeline.Results
import com.github.chriskn.jarlens.pipeline.Step
import com.github.chriskn.jarlens.pipeline.StepFailure

/**
 * Read stage: the class bytes and service entries of the JAR at [JAR_PATH]. A JAR that cannot be read stops the run
 * with the reader's message.
 */
class ReadJarStep(private val jarReader: JarReader = JarReader()) : Step<JarContents> {
    override val name = "ReadJar"
    override val produces = JAR_CONTENTS
    override val needs: Set<ResultKey<*>> = setOf(JAR_PATH)

    override fun run(results: Results): JarContents = when (val read = jarReader.readClasses(results[JAR_PATH])) {
        is JarReadResult.Failure -> throw StepFailure(read.error)
        is JarReadResult.Success -> JarContents(read.classes, read.serviceEntries)
    }

    companion object {
        /** Input: the path of the JAR to analyse. */
        val JAR_PATH = ResultKey<String>("jarPath")
        val JAR_CONTENTS = ResultKey<JarContents>("jarContents")
    }
}
