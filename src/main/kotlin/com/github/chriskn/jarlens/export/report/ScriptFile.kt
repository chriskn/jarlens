package com.github.chriskn.jarlens.export.report

import java.io.File
import java.io.IOException
import java.io.Writer

/** A data script of the report: sets `window.JARLENS["<key>"]` to a JSON text that is safe in a script. */
internal object ScriptFile {
    /** Creates [dir] with its parents if it is missing; an [IOException] names the folder that is in the way. */
    fun createDirectory(dir: File) {
        if (!dir.isDirectory && !dir.mkdirs()) {
            throw IOException("Cannot create output directory: ${dir.path}")
        }
    }

    /** Writes `<dir>/<key>.js` (the key may hold a folder, which is created) and returns the path below [dir]. */
    fun write(dir: File, key: String, content: (Writer) -> Unit): String {
        val file = File(dir, "$key.js").also { createDirectory(it.parentFile) }
        file.bufferedWriter(Charsets.UTF_8).use { out ->
            out.write("window.JARLENS = window.JARLENS || {};\nwindow.JARLENS[\"$key\"] = ")
            ScriptSafeWriter(out).let { safe ->
                content(safe)
                safe.flush()
            }
            out.write(";\n")
        }
        return "$key.js"
    }
}
