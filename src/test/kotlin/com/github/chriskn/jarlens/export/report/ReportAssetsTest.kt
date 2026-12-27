package com.github.chriskn.jarlens.export.report

import com.github.chriskn.jarlens.testdata.aClass
import com.github.chriskn.jarlens.testdata.aMethod
import com.github.chriskn.jarlens.testdata.aPackage
import com.github.chriskn.jarlens.testdata.anAnalysisResult
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.io.File
import java.nio.file.Files

/** The pages and assets of the frontend, copied out of the jar next to the data. */
class ReportAssetsTest : FunSpec({

    val pages = listOf("index", "scoring", "violations", "hotspots", "metrics", "tangles", "graph", "legend")
    val result = anAnalysisResult(
        packages = listOf(aPackage("a", listOf(aClass("a.One", listOf(aMethod("m"))))))
    )
    val dir = Files.createTempDirectory("report-assets").toFile().apply { deleteOnExit() }
    val written = ReportDataWriter().write(result, dir)
    val report = dir

    test("every page and its script and style are in the report folder") {
        pages.forEach { page ->
            File(report, "$page.html").isFile shouldBe true
            File(report, "assets/$page.js").isFile shouldBe true
            File(report, "assets/$page.css").isFile shouldBe true
        }
        File(report, "assets/NOTICE").isFile shouldBe true
        File(report, "assets/favicon.svg").isFile shouldBe true
    }

    test("a page loads its scripts from the folder, so it needs no server") {
        val index = File(report, "index.html").readText()

        index shouldContain "assets/index.js"
        index shouldContain "assets/favicon.svg"
        index shouldContain "data/summary.js"
    }

    test("the data of the run is next to the pages, and the dummy data of the skeleton is not copied") {
        File(report, "data/scoring.js").isFile shouldBe true
        File(report, "data/summary.js").readText() shouldContain "window.JARLENS"
        File(report, "data/summary.js").readText().contains("shop-dummy") shouldBe false
    }

    test("the list of files of the build is not copied and the result names the assets") {
        File(report, "files.txt").exists() shouldBe false
        written.last() shouldContain "pages and assets"
        written.filter { it.endsWith(".js") } shouldContainAll listOf("data/summary.js")
    }
})
