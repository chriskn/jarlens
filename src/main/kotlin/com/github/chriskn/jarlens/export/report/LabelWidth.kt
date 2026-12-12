package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.ClassKind
import kotlin.math.ceil

/**
 * The width a class node needs to show its whole name: the width of its characters (measured at 13 px,
 * drawn at 14.3 px) plus the room at both ends. It is an estimate from measured character widths (the browser
 * draws the name with whatever system font it has), with a small allowance so the name never reaches the border.
 */
internal object LabelWidth {
    const val PADDING = 20.0
    private const val ALLOWANCE = 1.05
    private const val OTHER = 7.0
    private const val CLASS_FONT = 14.3 / 13.0
    private const val PACKAGE_FONT = 16.5 / 13.0
    private const val PACKAGE_PADDING = 26.0 // 16 px and the room of the plus at the top right corner
    const val MIN_PACKAGE = 160.0

    /** Character and its width in pixels, measured in Chrome at 13 px. */
    private const val MEASURED =
        "07,17,27,37,47,57,67,77,87,97,a6.6,b7.6,c6,d7.7,e6.8,f4.1,g7.7,h7.4,i3.1,j3.1,k6.5,l3.1,m11.2,n7.4,o7.6," +
            "p7.6,q7.7,r4.5,s5.5,t4.4,u7.4,v6.2,w9.4,x6,y6.3,z5.9,A8.4,B7.5,C8,D9.1,E6.6,F6.3,G8.9,H9.2,I3.5,J4.6," +
            "K7.5,L6.1,M11.7,N9.7,O9.8,P7.3,Q9.8,R7.8,S6.9,T6.8,U8.9,V8.1,W12.1,X7.7,Y7.2,Z7.4,$7,_5.4,.3.1, 3.6"

    private val widths: Map<Char, Double> = MEASURED.split(',').associate { it[0] to it.substring(1).toDouble() }

    /**
     * The width of the node of a class: its simple name in full, or its stereotype (`<<interface>>`, the line above the
     * name, see `stereotypeOf` in `graph.ts`) when that is wider.
     */
    fun ofClass(cls: Class): Double =
        maxOf(of(cls.name.substringAfterLast('.')), of("<<${stereotype(cls.kind)}>>"))

    /** The stereotype of a kind: the word inside the `<< >>` above the name. Every kind has one. */
    fun stereotype(kind: ClassKind): String = when (kind) {
        ClassKind.INTERFACE -> "interface"
        ClassKind.ABSTRACT -> "abstract class"
        ClassKind.ENUM -> "enum"
        ClassKind.ANNOTATION -> "annotation"
        ClassKind.RECORD -> "record"
        ClassKind.OBJECT -> "object"
        ClassKind.DATA_CLASS -> "data class"
        ClassKind.COMPANION -> "companion object"
        ClassKind.CLASS -> "class"
        ClassKind.FILE_FACADE -> "file facade"
        ClassKind.SYNTHETIC -> "synthetic class"
    }

    /**
     * The width of a package box: its widest line (name, classes, sub-packages) in the 16.5 px font of the box, with
     * the room at both ends, and at least [MIN_PACKAGE].
     */
    fun ofPackage(name: String, classes: Int, children: Int): Double {
        val lines = listOf(name, "$classes classes", "$children subpackages")
        val text = lines.maxOf { line -> line.sumOf { widths[it] ?: OTHER } }
        return maxOf(MIN_PACKAGE, ceil(text * PACKAGE_FONT * ALLOWANCE) + 2 * PACKAGE_PADDING)
    }

    fun of(label: String): Double = ceil(label.sumOf { widths[it] ?: OTHER } * CLASS_FONT * ALLOWANCE) + 2 * PADDING
}
