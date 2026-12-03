import io.gitlab.arturbosch.detekt.Detekt
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

// The plugins {} block cannot read variables of this script, so the plugin versions are literals here.
plugins {
    id("org.jetbrains.kotlin.jvm") version "2.3.0"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.3.0"
    id("io.gitlab.arturbosch.detekt") version "1.23.7" // must equal detektVersion below
    id("com.gradleup.shadow") version "8.3.5"
    id("info.solidsoft.pitest") version "1.19.0"
    application
    jacoco
}

// Versions of the dependencies: the only place where they are written down.
val asmVersion = "9.11.1"
val cliktVersion = "5.1.0"
val kotlinxHtmlVersion = "0.12.0"
val kotlinxSerializationVersion = "1.8.1"
val kotlinCsvVersion = "1.10.0"
val kotestVersion = "6.1.0"
val mockkVersion = "1.13.13"
val archunitVersion = "1.5.1"
val poiVersion = "5.2.5"
val jgraphtVersion = "1.5.3"
val kamlVersion = "0.83.0"
val detektVersion = "1.23.7" // detekt-formatting; must equal the version of the detekt plugin above
val slf4jVersion = "2.0.9"
val log4jVersion = "2.20.0"

version = "0.16.2"

repositories {
    mavenCentral()
}

dependencies {
    // Core bytecode analysis
    implementation("org.ow2.asm:asm:$asmVersion")
    implementation("org.ow2.asm:asm-commons:$asmVersion")
    implementation("org.ow2.asm:asm-util:$asmVersion")

    // Code graph (packages and classes)
    implementation("org.jgrapht:jgrapht-core:$jgraphtVersion")
    implementation("com.charleskorn.kaml:kaml:$kamlVersion")

    // CLI framework
    implementation("com.github.ajalt.clikt:clikt:$cliktVersion")

    // Export formats
    implementation("org.jetbrains.kotlinx:kotlinx-html-jvm:$kotlinxHtmlVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:$kotlinxSerializationVersion")
    implementation("com.github.doyaaaaaken:kotlin-csv-jvm:$kotlinCsvVersion")
    implementation("org.apache.poi:poi:$poiVersion")
    implementation("org.apache.poi:poi-ooxml:$poiVersion")

    // Logging - Use SLF4J Simple Logger for minimal overhead
    // POI uses Log4j2 internally, so we need to bridge it to SLF4J
    runtimeOnly("org.slf4j:slf4j-simple:$slf4jVersion")
    runtimeOnly("org.apache.logging.log4j:log4j-to-slf4j:$log4jVersion")
    runtimeOnly("org.apache.logging.log4j:log4j-api:$log4jVersion")

    // Testing
    // TODO Refactor: migrate to junit5 with assertj
    testImplementation("io.kotest:kotest-runner-junit5:$kotestVersion")
    testImplementation("io.kotest:kotest-assertions-core:$kotestVersion")
    testImplementation("io.mockk:mockk:$mockkVersion")
    testImplementation("com.tngtech.archunit:archunit:$archunitVersion")

    // Detekt formatting
    detektPlugins("io.gitlab.arturbosch.detekt:detekt-formatting:$detektVersion")

    // TODO Refactor: Remove mutation testing
    // Mutation testing: runs the Kotest specs under PIT
    pitest("io.kotest:kotest-extensions-pitest:$kotestVersion")
}

/**
 * Mutation testing (PIT), a measurement and not a gate: `./gradlew pitest` writes build/reports/pitest/. The normal
 * build never runs it. ArchitectureTest is left out: it reads the unmutated class files (ArchUnit from disk), so it
 * cannot kill a mutant.
 */

// TODO Refactor: remove
pitest {
    targetClasses.set(listOf("com.jarlens.model.*", "com.jarlens.analysis.*", "com.jarlens.parser.*"))
    // kotlinx.serialization generates these; JarLens never deserializes its reports
    excludedClasses.set(listOf("com.jarlens.*\$\$serializer"))
    targetTests.set(listOf("com.jarlens.*"))
    // Kotest runs a whole spec, with its setup, for each mutant; the default 4 s would count slow specs as kills
    timeoutConstInMillis.set(20_000)
    excludedTestClasses.set(listOf("com.jarlens.architecture.ArchitectureTest"))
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



// TODO Refactor: Remove this and .jacoco-baseline.properties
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
    description = "Generates version file"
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
    // TODO Refactor: move detekt.yml to config folder.
    config.setFrom(files("$projectDir/detekt.yml"))
}

tasks.withType<Detekt>().configureEach {
    reports {
        html.required.set(true)
        xml.required.set(true)
        txt.required.set(true)
    }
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

// detekt-formatting must match the detekt plugin; the plugins {} block cannot read detektVersion, so this checks it.
check(detekt.toolVersion == detektVersion) {
    "detektVersion ($detektVersion) differs from the detekt plugin version (${detekt.toolVersion}): change both"
}
