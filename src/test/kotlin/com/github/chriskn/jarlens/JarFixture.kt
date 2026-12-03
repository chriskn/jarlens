package com.github.chriskn.jarlens

import java.io.File

/**
 * The test JAR is a snapshot of an earlier build. Its classes live in `com.jarlens.*` with the package layout of that
 * build, and the tests that read it assert on those names. They do not name the packages of the current code.
 */
object JarFixture {
    val JAR_PATH: String = checkNotNull(
        JarFixture::class.java.classLoader.getResource("jarlens.jar")
    ) { "jarlens.jar not found in src/test/resources" }
        .toURI()
        .let { File(it).absolutePath }
}
