package com.github.chriskn.jarlens.export.html

import com.github.chriskn.jarlens.analysis.AnalysisResult
import com.github.chriskn.jarlens.model.code.Class
import com.github.chriskn.jarlens.model.code.DependencyType
import com.github.chriskn.jarlens.model.code.Package
import com.github.chriskn.jarlens.model.code.Visibility
import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aDependency
import com.github.chriskn.jarlens.testdata.aField
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult

// Test helper functions

internal fun createSimpleAnalysisResult(): AnalysisResult.Success {
    return anAnalysisResult(
        packages = listOf(createPackage("com.example", emptyList())),
        packageDependencies = emptyList(),
        cycles = emptyList(),
        classCycles = emptyList(),
        packageMetrics = emptyMap()
    )
}

internal fun createPackage(name: String, classes: List<Class>): Package {
    return aPackage(name = name, classes = classes)
}

internal fun createClass(name: String): Class {
    return aClass(
        name = name,
        methods = emptyList(),
        incomingDependencies = emptySet(),
        outgoingDependencies = emptySet()
    )
}

internal fun createClassWithDependencies(
    name: String,
    incoming: Int = 0,
    outgoing: Int = 0,
    methodCount: Int = 0
): Class {
    val incomingDeps = (1..incoming).map { i ->
        aDependency(
            from = "com.other.Class$i",
            to = name,
            type = DependencyType.DEPENDENCY
        )
    }.toSet()

    val outgoingDeps = (1..outgoing).map { i ->
        aDependency(
            from = name,
            to = "com.other.Dep$i",
            type = DependencyType.DEPENDENCY
        )
    }.toSet()

    val methods = (1..methodCount).map { i ->
        aMethod(
            name = "method$i",
            descriptor = "()V",
            incomingCalls = emptySet(),
            outgoingCalls = emptySet()
        )
    }

    return aClass(
        name = name,
        methods = methods,
        incomingDependencies = incomingDeps,
        outgoingDependencies = outgoingDeps
    )
}

/**
 * A class with 4 methods and instance fields arranged so that exactly [connectedPairs] of the
 * 6 possible method pairs share a field (TCC's definition), giving TCC = connectedPairs / 6.0.
 * Supports 0 (TCC 0.0, below 0.2), 2 (TCC 0.333, in [0.2, 0.5)) and 4 (TCC 0.667, at or above 0.5),
 * covering the three color bands exactly.
 */
internal fun classWithTcc(connectedPairs: Int): Class {
    val fieldAccessesByMethod: List<Set<String>> = when (connectedPairs) {
        // No two methods share a field: each of the 4 fields is read by exactly one method.
        0 -> listOf(setOf("f1"), setOf("f2"), setOf("f3"), setOf("f4"))
        // (m1,m2) share fA; (m3,m4) share fB: exactly 2 connected pairs.
        2 -> listOf(setOf("fA"), setOf("fA"), setOf("fB"), setOf("fB"))
        // m1,m2,m3 share fX (3 pairs: 1-2, 1-3, 2-3); m3,m4 also share fY (1 more pair): 4 total.
        4 -> listOf(setOf("fX"), setOf("fX"), setOf("fX", "fY"), setOf("fY"))
        else -> error("unsupported connectedPairs for this fixture: $connectedPairs")
    }
    val fieldNames = fieldAccessesByMethod.flatten().toSet()
    val fields = fieldNames.map { aField(name = it, descriptor = "I", visibility = Visibility.PRIVATE) }
    val methods = fieldAccessesByMethod.mapIndexed { i, accesses ->
        aMethod(
            name = "method${i + 1}",
            descriptor = "()V",
            incomingCalls = emptySet(),
            outgoingCalls = emptySet(),
            selfFieldAccesses = accesses
        )
    }
    return aClass(
        name = "com.example.TccFixture",
        methods = methods,
        incomingDependencies = emptySet(),
        outgoingDependencies = emptySet(),
        fields = fields
    )
}

internal fun analysisResultOf(cls: Class): AnalysisResult.Success {
    return anAnalysisResult(
        packages = listOf(createPackage("com.example", listOf(cls))),
        packageDependencies = emptyList(),
        cycles = emptyList(),
        classCycles = emptyList(),
        packageMetrics = emptyMap()
    )
}

/**
 * Extracts the CSS class of the TCC cell in the first row of the class table, locating the
 * column by its "TCC" header, so it also finds an "N/A" cell (undefined TCC).
 */
internal fun tccCssClass(html: String): String {
    val classesSection = html.substring(html.indexOf("id=\"classes-content\""))
    val cell = Regex("""<t([hd])[^>]*>(.*?)</t\1>""", RegexOption.DOT_MATCHES_ALL)
    val headers = cell.findAll(classesSection.substringAfter("<thead").substringBefore("</thead>"))
        .map { it.groupValues[2].replace(Regex("<[^>]+>"), "").trim() }
        .toList()
    val tccColumn = headers.indexOf("TCC")
    check(tccColumn >= 0) { "no TCC header in the class table, headers: $headers" }
    val firstRow = classesSection.substringAfter("<tbody").substringAfter("<tr").substringBefore("</tr>")
    val cells = cell.findAll(firstRow).map { it.groupValues[2] }.toList()
    return Regex("""class="(metric-[\w-]+)"""").find(cells[tccColumn])?.groupValues?.get(1)
        ?: error("TCC cell has no metric CSS class: ${cells[tccColumn]}")
}
