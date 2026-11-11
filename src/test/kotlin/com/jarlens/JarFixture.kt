package com.jarlens

import java.io.File

object JarFixture {
    val JAR_PATH: String = checkNotNull(
        JarFixture::class.java.classLoader.getResource("jarlens.jar")
    ) { "jarlens.jar not found in src/test/resources" }
        .toURI()
        .let { File(it).absolutePath }
}
