plugins {
    kotlin("jvm") version "2.0.21"
    kotlin("plugin.serialization") version "2.0.21"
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
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // YAML config
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml:2.18.2")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.18.2")

    // HTML report
    implementation("org.jetbrains.kotlinx:kotlinx-html-jvm:0.11.0")

    // Logging
    implementation("org.slf4j:slf4j-api:2.0.16")
    implementation("org.slf4j:slf4j-simple:2.0.16")

    // Test
    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.3")
    testImplementation("io.kotest:kotest-assertions-core:5.9.1")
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
