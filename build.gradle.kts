plugins {
    kotlin("jvm") version "2.3.0"
    kotlin("plugin.serialization") version "2.3.0"
    id("com.gradleup.shadow") version "8.3.6"
    application
}

group = "com.github.chriskn"
version = "0.1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // Git access
    implementation("org.eclipse.jgit:org.eclipse.jgit:7.1.0.202411261347-r")

    // CLI
    implementation("com.github.ajalt.clikt:clikt:4.4.0")

    // JSON
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")

    // YAML config (same library and version as jarlens)
    implementation("com.charleskorn.kaml:kaml:0.83.0")

    // YAML config
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml:2.18.2")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.18.2")

    // Excel export (same version as jarlens)
    implementation("org.apache.poi:poi-ooxml:5.2.5")

    // HTML report
    implementation("org.jetbrains.kotlinx:kotlinx-html-jvm:0.11.0")

    // Logging
    implementation("org.slf4j:slf4j-api:2.0.16")
    implementation("org.slf4j:slf4j-simple:2.0.16")

    // Test
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.3")
    testImplementation("com.tngtech.archunit:archunit:1.5.1")
    testImplementation("org.assertj:assertj-core:3.27.6")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass.set("com.github.chriskn.gitlens.MainKt")
}

tasks.named("shadowJar") {
    val jar = this as com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
    jar.archiveBaseName.set("gitlens")
    jar.archiveClassifier.set("all")
    jar.archiveVersion.set(version.toString())
    jar.manifest {
        attributes["Main-Class"] = "com.github.chriskn.gitlens.MainKt"
        attributes["Implementation-Version"] = version
    }
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}

// Make 'run' task also build the fat jar
tasks.named("assemble") {
    dependsOn(tasks.named("shadowJar"))
}

tasks.test {
    // Opt-in acceptance tests on real repositories: gradlew test -Dgitlens.equivalence=true
    systemProperty("gitlens.equivalence", System.getProperty("gitlens.equivalence") ?: "false")
    // Opt-in blame measurement on a real repository: gradlew test -Dgitlens.blame.bench=<repo path> --tests "*BlameBenchTest*"
    systemProperty("gitlens.blame.bench", System.getProperty("gitlens.blame.bench") ?: "")
    systemProperty("gitlens.blame.scope", System.getProperty("gitlens.blame.scope") ?: "all")
    testLogging { showStandardStreams = System.getProperty("gitlens.blame.bench") != null }
    // Tests must never touch the real ~/.gitlens (salt and cache).
    systemProperty("gitlens.home", layout.buildDirectory.dir("test-home").get().asFile.absolutePath)
}
