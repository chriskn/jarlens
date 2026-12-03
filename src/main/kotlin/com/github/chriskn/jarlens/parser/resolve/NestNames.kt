package com.github.chriskn.jarlens.parser.resolve

/** Names of nested classes: the root of `A$B$C` is `A`; a `$` at the start of the simple name belongs to the name. */
object NestNames {
    /** The outermost class of [name]: cut at the first `$` after the first character of the simple name. */
    fun root(name: String): String {
        val simpleStart = maxOf(name.lastIndexOf('/'), name.lastIndexOf('.')) + 1
        val cut = name.indexOf('$', simpleStart + 1)
        return if (cut < 0) name else name.substring(0, cut)
    }

    /** The enclosing name of [name]: cut at the last `$` after the first character; [name] itself if none. */
    fun enclosing(name: String): String {
        val simpleStart = maxOf(name.lastIndexOf('/'), name.lastIndexOf('.')) + 1
        val cut = name.lastIndexOf('$')
        return if (cut <= simpleStart) name else name.substring(0, cut)
    }
}
