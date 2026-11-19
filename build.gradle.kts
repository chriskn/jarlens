import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.detekt)
    id("com.gradleup.shadow") version "8.3.5"
    id("info.solidsoft.pitest") version "1.19.0"
    application
    jacoco
}

version = "0.8.0"

repositories {
    mavenCentral()
}

dependencies {
    // Core bytecode analysis
    implementation(libs.asm)
    implementation(libs.asm.commons)
    implementation(libs.asm.util)

    // Code graph (packages and classes)
    implementation(libs.jgrapht.core)
    implementation(libs.kaml)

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
    testImplementation(libs.archunit)

    // Detekt formatting
    detektPlugins("io.gitlab.arturbosch.detekt:detekt-formatting:1.23.7")

    // Mutation testing: runs the Kotest specs under PIT
    pitest("io.kotest:kotest-extensions-pitest:${libs.versions.kotest.get()}")
}

/**
 * Mutation testing (PIT), a measurement and not a gate (18-REGRESSION.md section 5): `./gradlew pitest` writes
 * build/reports/pitest/. The normal build never runs it. GoldenOutputTest and ArchitectureTest are left out: they
 * read the unmutated class files (the CLI in its own JVM, ArchUnit from disk), so they cannot kill a mutant.
 */
pitest {
    targetClasses.set(listOf("com.jarlens.model.*", "com.jarlens.analyzer.*", "com.jarlens.parser.*"))
    // kotlinx.serialization generates these; JarLens never deserializes its reports
    excludedClasses.set(listOf("com.jarlens.*\$\$serializer"))
    targetTests.set(listOf("com.jarlens.*"))
    // Kotest runs a whole spec, with its setup, for each mutant; the default 4 s would count slow specs as kills
    timeoutConstInMillis.set(20_000)
    excludedTestClasses.set(listOf("com.jarlens.regression.GoldenOutputTest", "com.jarlens.architecture.ArchitectureTest"))
    avoidCallsTo.set(listOf("kotlin.jvm.internal"))
    threads.set(Runtime.getRuntime().availableProcessors())
    outputFormats.set(listOf("XML", "HTML"))
    timestampedReports.set(false)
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
    // regression/GoldenOutputTest runs the CLI in its own JVM on the main runtime classpath and compares every
    // output with src/test/resources/golden. `-PupdateGolden` writes the golden files that differ.
    systemProperty("jarlens.golden.dir", layout.projectDirectory.dir("src/test/resources/golden").asFile.path)
    systemProperty("jarlens.golden.workDir", layout.buildDirectory.dir("golden").get().asFile.path)
    systemProperty("jarlens.golden.classpath", sourceSets.main.get().runtimeClasspath.asPath)
    systemProperty("jarlens.golden.update", project.hasProperty("updateGolden"))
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

/**
 * Prints the duration of every step of the analysis pipeline (18-02 step 6, 18-06): `-PstepTimingsJar=<jar>` (default
 * hibernate-core in the project directory) and `-PstepTimingsRuns=<n>` (default 3), with the heap of the matrix.
 */
tasks.register<JavaExec>("stepTimings") {
    group = "verification"
    description = "Prints the duration of every step of the analysis pipeline."
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.jarlens.tools.StepTimingsKt")
    maxHeapSize = "1200m"
    args(
        (project.findProperty("stepTimingsJar") as String?) ?: "hibernate-core-7.3.0.CR2.jar",
        (project.findProperty("stepTimingsRuns") as String?) ?: "3"
    )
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
