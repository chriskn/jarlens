import com.adarshr.gradle.testlogger.theme.ThemeType
import io.gitlab.arturbosch.detekt.Detekt

// The plugins {} block cannot read variables of this script, so the plugin versions are literals here.
plugins {
    id("org.jetbrains.kotlin.jvm") version "2.3.0"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.3.0"
    id("io.gitlab.arturbosch.detekt") version "1.23.7" // must equal detektVersion below
    id("com.gradleup.shadow") version "8.3.11"
    id("com.adarshr.test-logger") version "4.0.0"
    application
    jacoco
}

// Versions of the dependencies: the only place where they are written down.
val asmVersion = "9.11.1"
val cliktVersion = "5.2.1"
val kotlinxHtmlVersion = "0.12.0"
val kotlinxSerializationVersion = "1.8.1"
val kotlinCsvVersion = "1.10.0"
val kotestVersion = "6.1.0"
val mockkVersion = "1.13.13"
val archunitVersion = "1.5.1"
val poiVersion = "6.0.0"
val jgraphtVersion = "1.5.3"
val kamlVersion = "0.104.0"
val detektVersion = "1.23.7" // detekt-formatting; must equal the version of the detekt plugin above
val slf4jVersion = "2.0.20"
val log4jVersion = "2.20.0"

group = "com.github.chriskn"
version = "0.16.4"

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
    testImplementation("io.kotest:kotest-runner-junit5:$kotestVersion")
    testImplementation("io.kotest:kotest-assertions-core:$kotestVersion")
    testImplementation("io.mockk:mockk:$mockkVersion")
    testImplementation("com.tngtech.archunit:archunit:$archunitVersion")

    // Detekt formatting
    detektPlugins("io.gitlab.arturbosch.detekt:detekt-formatting:$detektVersion")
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
    mainClass.set("com.github.chriskn.jarlens.MainKt")
}

tasks.test {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
}

// The smoke test starts the built fat JAR as a process. It is a source set of its own because it needs the packaged
// JAR and does not count for coverage; it reuses the helpers of the test source set.
sourceSets {
    create("smokeTest") {
        compileClasspath += sourceSets.main.get().output + sourceSets.test.get().output
        runtimeClasspath += output + compileClasspath
    }
}

configurations["smokeTestImplementation"].extendsFrom(configurations.testImplementation.get())
configurations["smokeTestRuntimeOnly"].extendsFrom(configurations.testRuntimeOnly.get())

kotlin.target.compilations.getByName("smokeTest").associateWith(kotlin.target.compilations.getByName("test"))

val smokeTest by tasks.registering(Test::class) {
    description = "Runs the built fat JAR as a process"
    group = "verification"
    testClassesDirs = sourceSets["smokeTest"].output.classesDirs
    classpath = sourceSets["smokeTest"].runtimeClasspath
    val fatJar = tasks.shadowJar.flatMap { it.archiveFile }
    dependsOn(tasks.shadowJar)
    shouldRunAfter(tasks.test)
    useJUnitPlatform()
    doFirst {
        systemProperty("jarlens.fatJar", fatJar.get().asFile.absolutePath)
        systemProperty("jarlens.version", project.version.toString())
    }
}

tasks.check {
    dependsOn(smokeTest)
}

// Every test with its result, a summary at the end and the slow tests. CI logs have no colors: plain theme.
testlogger {
    theme = if (System.getenv("CI") != null) ThemeType.PLAIN else ThemeType.STANDARD
    showSummary = true
    slowThreshold = 5000
    showFullStackTraces = false
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(false)
    }
}

// The gates belong to check, so a single spec (test --tests <fully qualified name>) passes without them
tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    violationRules {
        // Coverage must not drop below these values, the measured percentages floored to one decimal.
        // Raise them only when coverage improves.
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

        // Every package has at least this share of its instructions covered, so a new or renamed package is checked
        // too; the root package (Main.kt) is left out
        rule {
            element = "PACKAGE"
            excludes = listOf("com.github.chriskn.jarlens")
            limit {
                counter = "INSTRUCTION"
                value = "COVEREDRATIO"
                minimum = "0.80".toBigDecimal()
            }
        }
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
    // Locally detekt fixes formatting; on CI (the CI variable is set) it only reports, so the build fails instead of fixing silently
    autoCorrect = System.getenv("CI") == null
    config.setFrom(files("$projectDir/config/detekt.yml"))
    source.setFrom("src/main/kotlin", "src/test/kotlin", "src/smokeTest/kotlin")
}

tasks.withType<Detekt>().configureEach {
    reports {
        html.required.set(true)
        xml.required.set(true)
        txt.required.set(true)
    }
}

// The plain jar keeps a classifier so that the fat jar is the one called jarlens-<version>.jar
tasks.jar {
    archiveClassifier.set("plain")
}

tasks.shadowJar {
    archiveBaseName.set("jarlens")
    archiveClassifier.set("")
    archiveVersion.set(project.version.toString())
    manifest {
        attributes["Main-Class"] = "com.github.chriskn.jarlens.MainKt"
        // The terminal library behind Clikt loads JNA; this keeps newer JDKs from warning about native access on every run
        attributes["Enable-Native-Access"] = "ALL-UNNAMED"
    }
    // Merge service files to avoid conflicts
    mergeServiceFiles()
}

// detekt-formatting must match the detekt plugin; the plugins {} block cannot read detektVersion, so this checks it.
check(detekt.toolVersion == detektVersion) {
    "detektVersion ($detektVersion) differs from the detekt plugin version (${detekt.toolVersion}): change both"
}
