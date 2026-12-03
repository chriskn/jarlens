package com.github.chriskn.jarlens.model.jar

/**
 * What the analysis reads from a JAR: its class files ([classes]: entry name to bytes, in JAR entry order) and the
 * classes its `META-INF/services` files list ([serviceEntries], internal names).
 */
class JarContents(val classes: Map<String, ByteArray>, val serviceEntries: Set<String>)
