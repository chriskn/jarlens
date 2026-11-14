import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.detekt)
    id("com.gradleup.shadow") version "8.3.5"
    application
    jacoco
}

version = "0.7.1"

repositories {
    mavenCentral()
}

dependencies {
    // Core bytecode analysis
    implementation(libs.asm)
    implementation(libs.asm.commons)
    implementation(libs.asm.util)

    // CLI framework
    implementation(libs.clikt)

    // Export formats
    implementation(libs.kotlinx.html)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlin.csv)
    implementation(libs.poi)
    implementation(libs.poi.ooxml)

    // Logging - Use SLF4J Simple Logger for minimal overhead
    // POI uses Log4j2 internally, so we need to bridge it to SLF4J
    runtimeOnly("org.slf4j:slf4j-simple:2.0.9")
    runtimeOnly("org.apache.logging.log4j:log4j-to-slf4j:2.20.0")
    runtimeOnly("org.apache.logging.log4j:log4j-api:2.20.0")

    // Testing
    testImplementation(libs.kotest.runner)
    testImplementation(libs.kotest.assertions)
    testImplementation(libs.mockk)

    // Detekt formatting
    detektPlugins("io.gitlab.arturbosch.detekt:detekt-formatting:1.23.7")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass.set("com.jarlens.MainKt")
}

tasks.test {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(false)
    }
    finalizedBy(tasks.jacocoTestCoverageVerification, "verifyPackageCoverage")
}

tasks.jacocoTestCoverageVerification {
    violationRules {
        // Golden master: coverage must not drop below the 0.7.1 baseline (phase 18 plan 18-01, raised from
        // the 0.7.0 values on 2026-11-14 by PO decision). Values are the measured percentages floored to one decimal.
        // Baseline recorded in .jacoco-baseline.properties. Raise these only when coverage improves.
        rule {
            limit {
                counter = "INSTRUCTION"
                value = "COVEREDRATIO"
                minimum = "0.952".toBigDecimal()
            }
        }
        rule {
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = "0.868".toBigDecimal()
            }
        }
        rule {
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.976".toBigDecimal()
            }
        }
    }
}

/**
 * Per-package instruction coverage gate (18-REGRESSION.md section 5: "no package may drop below its
 * value in .jacoco-baseline.properties"). jacocoTestCoverageVerification only checks the overall project;
 * this task reads the same XML report and compares each package's instruction coverage, floored to a
 * whole percent, against the committed baseline. It fails loudly instead of silently passing when a
 * package has no coverage data (e.g. a renamed or newly introduced package).
 */
tasks.register("verifyPackageCoverage") {
    group = "verification"
    description = "Fails if any package's instruction coverage drops below its .jacoco-baseline.properties value."
    dependsOn(tasks.jacocoTestReport)
    val reportFile = layout.buildDirectory.file("reports/jacoco/test/jacocoTestReport.xml")
    val baselineFile = layout.projectDirectory.file(".jacoco-baseline.properties")
    inputs.file(reportFile)
    inputs.file(baselineFile)
    doLast {
        val baseline = Properties()
        baselineFile.asFile.inputStream().use { stream -> baseline.load(stream) }

        val baselinePackages = LinkedHashMap<String, Int>()
        val propertyNames: java.util.Enumeration<*> = baseline.propertyNames()
        while (propertyNames.hasMoreElements()) {
            val key = propertyNames.nextElement().toString()
            if (key.startsWith("pkg.")) {
                baselinePackages[key.substring("pkg.".length)] = baseline.getProperty(key).toInt()
            }
        }

        // Parse without an external XML library: the report has no DTD resolution needed for our purpose,
        // but JaCoCo's XML declares one, so disable external entity/DTD loading explicitly.
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        factory.isValidating = false
        val doc = factory.newDocumentBuilder().parse(reportFile.get().asFile)
        val current = LinkedHashMap<String, Int>()
        val packageNodes = doc.getElementsByTagName("package")
        for (i in 0 until packageNodes.length) {
            val pkgElement = packageNodes.item(i) as Element
            val name = pkgElement.getAttribute("name").replace('/', '.')
            var covered = 0
            var missed = 0
            val counters = pkgElement.getElementsByTagName("counter")
            for (j in 0 until counters.length) {
                val counter = counters.item(j) as Element
                if (counter.getAttribute("type") == "INSTRUCTION") {
                    covered = counter.getAttribute("covered").toInt()
                    missed = counter.getAttribute("missed").toInt()
                }
            }
            val total = covered + missed
            current[name] = if (total == 0) 100 else (100 * covered) / total
        }

        val failures = mutableListOf<String>()
        for (pkg in baselinePackages.keys) {
            val baselinePct: Int = baselinePackages.getValue(pkg)
            val currentPct: Int? = current[pkg]
            if (currentPct == null) {
                failures += "$pkg: no coverage data in this run (baseline $baselinePct%)"
            } else if (currentPct < baselinePct) {
                failures += "$pkg: $currentPct% < baseline $baselinePct%"
            }
        }
        if (failures.isNotEmpty()) {
            throw GradleException(
                "Per-package coverage dropped below baseline (.jacoco-baseline.properties):\n" +
                    failures.joinToString("\n") { line -> "  $line" }
            )
        }
        println("verifyPackageCoverage: all ${baselinePackages.size} packages at or above baseline.")
    }
}

tasks.register("generateVersionFile") {
    val versionFile = layout.buildDirectory.file("resources/main/version.properties")
    outputs.file(versionFile)
    doLast {
        versionFile.get().asFile.apply {
            parentFile.mkdirs()
            writeText("version=${project.version}\n")
        }
    }
}

tasks.named("processResources") {
    dependsOn("generateVersionFile")
}

detekt {
    buildUponDefaultConfig = true
    allRules = false
    autoCorrect = true
    config.setFrom(files("$projectDir/detekt.yml"))
}

tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
    reports {
        html.required.set(true)
        xml.required.set(true)
        txt.required.set(true)
    }
}

/**
 * Builds the frozen fixture JARs used by the phase 18 regression comparison matrix
 * (`tools/compare_reports.py`, `18-REGRESSION.md` section 2). Output defaults to `build/fixtures/`;
 * pass `-PfixtureJarsOut=<dir>` to write elsewhere.
 */
tasks.register<JavaExec>("fixtureJars") {
    group = "verification"
    description = "Builds the frozen fixture JARs for the phase 18 regression matrix."
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.jarlens.tools.FixtureJarExporterKt")
    val out = (project.findProperty("fixtureJarsOut") as String?) ?: "build/fixtures"
    args(out)
}

tasks.shadowJar {
    archiveBaseName.set("jarlens")
    archiveClassifier.set("all")
    archiveVersion.set(project.version.toString())
    manifest {
        attributes["Main-Class"] = "com.jarlens.MainKt"
    }
    // Merge service files to avoid conflicts
    mergeServiceFiles()
}
