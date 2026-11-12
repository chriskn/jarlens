plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.detekt)
    id("com.gradleup.shadow") version "8.3.5"
    application
    jacoco
}

version = "0.6.1"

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
    finalizedBy(tasks.jacocoTestCoverageVerification)
}

tasks.jacocoTestCoverageVerification {
    violationRules {
        // Golden master: overall instruction coverage must not drop below current 91 %.
        // Baseline recorded in .jacoco-baseline.properties.
        rule {
            limit {
                counter = "INSTRUCTION"
                value = "COVEREDRATIO"
                minimum = "0.91".toBigDecimal()
            }
        }
        rule {
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = "0.75".toBigDecimal()
            }
        }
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
