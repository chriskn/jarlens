import com.adarshr.gradle.testlogger.theme.ThemeType
import io.gitlab.arturbosch.detekt.Detekt

// The plugins {} block cannot read variables of this script, so the plugin versions are literals here.
plugins {
    id("org.jetbrains.kotlin.jvm") version "2.5.0"
    id("org.jetbrains.kotlin.plugin.serialization") version "2.5.0"
    id("io.gitlab.arturbosch.detekt") version "1.23.8" // must equal detektVersion below
    id("com.gradleup.shadow") version "9.6.1"
    id("com.github.node-gradle.node") version "7.1.0" // builds report-ui/
    id("com.adarshr.test-logger") version "4.0.0"
    application
    jacoco
}

// Versions of the dependencies: the only place where they are written down.
val asmVersion = "9.11.1"
val cliktVersion = "5.2.1"
val kotlinxSerializationVersion = "1.13.0"
val kotlinCsvVersion = "1.10.0"
val kotestVersion = "6.3.0"
val mockkVersion = "1.14.13"
val archunitVersion = "1.5.1"
val poiVersion = "6.0.1"
val jgraphtVersion = "1.5.3"
val kamlVersion = "0.104.0"
val detektVersion = "1.23.8" // detekt-formatting; must equal the version of the detekt plugin above
val slf4jVersion = "2.0.20"
val log4jVersion = "2.26.1"
val nodeVersion = "22.24.0" // downloaded by the node plugin; the build of report-ui/ needs no local Node

group = "com.github.chriskn"
version = "0.19.0"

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

val smokeTest = tasks.register<Test>("smokeTest") {
    description = "Runs the built fat JAR as a process"
    group = "verification"
    testClassesDirs = sourceSets["smokeTest"].output.classesDirs
    classpath = sourceSets["smokeTest"].runtimeClasspath
    val fatJar = tasks.shadowJar.flatMap { it.archiveFile }
    val projectVersion = version.toString()
    dependsOn(tasks.shadowJar)
    shouldRunAfter(tasks.test)
    useJUnitPlatform()
    doFirst {
        systemProperty("jarlens.fatJar", fatJar.get().asFile.absolutePath)
        systemProperty("jarlens.version", projectVersion)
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
    val projectVersion = version.toString()
    inputs.property("version", projectVersion)
    outputs.file(versionFile)
    doLast {
        versionFile.get().asFile.apply {
            parentFile.mkdirs()
            writeText("version=$projectVersion\n")
        }
    }
}

tasks.named("processResources") {
    dependsOn("generateVersionFile")
}

// The frontend of the folder report: report-ui/ is built with Vite into report-ui/dist/report and packed into the jar
// under report-ui/. Node comes from the plugin (download), npm ci installs from the lockfile.
node {
    download.set(true)
    version.set(nodeVersion)
    nodeProjectDir.set(layout.projectDirectory.dir("report-ui"))
}

val reportUiInstall = tasks.register<com.github.gradle.node.npm.task.NpmTask>("reportUiInstall") {
    description = "Installs the packages of report-ui from its lockfile"
    args.set(listOf("ci"))
    inputs.files("report-ui/package.json", "report-ui/package-lock.json")
    outputs.dir("report-ui/node_modules")
}

val reportUiBuild = tasks.register<com.github.gradle.node.npm.task.NpmTask>("reportUiBuild") {
    description = "Builds the pages of the folder report"
    dependsOn(reportUiInstall)
    args.set(listOf("run", "build"))
    inputs.files("report-ui/package.json", "report-ui/package-lock.json", "report-ui/tsconfig.json")
    inputs.dir("report-ui/src")
    inputs.dir("report-ui/scripts")
    inputs.file("docs/assets/favicon.svg")
    outputs.dir("report-ui/dist/report")
}

// The report of JarLens on its own classes: the data the frontend is developed and tested against (report-ui/sample/,
// not committed). Open report-ui/sample/html/index.html, or run the Vitest tests of report-ui on it.
tasks.register<JavaExec>("reportUiSample") {
    description = "Writes the folder report of the own classes to report-ui/sample"
    dependsOn(tasks.jar, tasks.named("processResources"))
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("com.github.chriskn.jarlens.MainKt")
    val input = tasks.jar.flatMap { it.archiveFile }
    val output = layout.projectDirectory.dir("report-ui/sample")
    argumentProviders.add(
        CommandLineArgumentProvider {
            listOf("--input", input.get().asFile.path, "--output-dir", output.asFile.path, "--format", "html")
        }
    )
    // the files, not the folder: an editor or a browser that holds the folder open would fail the delete
    doFirst { delete(fileTree(output)) }
    outputs.dir(output)
}

// Type check and Vitest tests of the frontend, on the sample report of the task above.
val reportUiTest = tasks.register<com.github.gradle.node.npm.task.NpmTask>("reportUiTest") {
    description = "Type checks report-ui and runs its Vitest tests on the sample report"
    dependsOn(reportUiInstall, "reportUiSample")
    args.set(listOf("run", "check"))
    inputs.files("report-ui/package.json", "report-ui/tsconfig.json")
    inputs.dir("report-ui/src")
    inputs.dir("report-ui/test")
    inputs.dir("report-ui/sample")
    outputs.upToDateWhen { true }
}

// Smoke test of the pages in a real browser on file://: every page draws, no console error or warning, no request outside
// the folder. It needs Chromium (npx playwright-core install chromium) or Chrome, so it is not part of check; CI runs it.
tasks.register<com.github.gradle.node.npm.task.NpmTask>("reportUiCheck") {
    description = "Opens every page of the sample report in a browser and fails on a console error, warning or outside request"
    group = "verification"
    dependsOn(reportUiInstall, "reportUiSample")
    args.set(listOf("run", "smoke"))
    inputs.dir("report-ui/sample")
    inputs.dir("report-ui/scripts")
    outputs.upToDateWhen { false }
}

tasks.named("check") {
    dependsOn(reportUiTest)
}

tasks.named<ProcessResources>("processResources") {
    from(reportUiBuild) {
        into("report-ui")
    }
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
    // Merge service files to avoid conflicts. The merge only sees every copy of a file when duplicates are included for
    // the files that are merged. All others stay excluded, so the jar holds each entry once.
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    filesNotMatching(listOf("META-INF/services/**", "META-INF/*.kotlin_module")) {
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    }
    mergeServiceFiles()
}

// detekt-formatting must match the detekt plugin; the plugins {} block cannot read detektVersion, so this checks it.
check(detekt.toolVersion == detektVersion) {
    "detektVersion ($detektVersion) differs from the detekt plugin version (${detekt.toolVersion}): change both"
}
