import com.adarshr.gradle.testlogger.theme.ThemeType
import com.github.gradle.node.npm.task.NpmTask
import io.gitlab.arturbosch.detekt.Detekt

// The plugins {} block cannot read variables of this script, so the plugin versions are literals here.
plugins {
    kotlin("jvm") version "2.5.0"
    kotlin("plugin.serialization") version "2.5.0"
    id("com.gradleup.shadow") version "9.6.1"
    id("com.adarshr.test-logger") version "4.0.0"
    id("io.gitlab.arturbosch.detekt") version "1.23.7" // must equal detektVersion below
    id("com.github.node-gradle.node") version "7.1.0" // builds report-ui/
    application
    jacoco
}

// Versions of the dependencies: the only place where they are written down.
val jgitVersion = "8.0.0.202612020050-r"
val cliktVersion = "5.2.1"
val kotlinxSerializationVersion = "1.13.0"
val kamlVersion = "0.104.0"
val poiVersion = "6.0.1"
val slf4jVersion = "2.0.20"
val junitVersion = "6.1.3"
val archunitVersion = "1.5.1"
val assertjVersion = "3.27.7"
val detektVersion = "1.23.7" // detekt-formatting; must equal the version of the detekt plugin above
val nodeVersion = "22.24.0" // downloaded by the node plugin; the build of report-ui/ needs no local Node

group = "com.github.chriskn"
version = "0.5.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // Git access
    implementation("org.eclipse.jgit:org.eclipse.jgit:$jgitVersion")

    // CLI
    implementation("com.github.ajalt.clikt:clikt:$cliktVersion")

    // JSON
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:$kotlinxSerializationVersion")

    // YAML config
    implementation("com.charleskorn.kaml:kaml:$kamlVersion")

    // Excel export
    implementation("org.apache.poi:poi-ooxml:$poiVersion")

    // Logging
    implementation("org.slf4j:slf4j-api:$slf4jVersion")
    implementation("org.slf4j:slf4j-simple:$slf4jVersion")

    // Code style
    detektPlugins("io.gitlab.arturbosch.detekt:detekt-formatting:$detektVersion")

    // Test
    testImplementation("org.junit.jupiter:junit-jupiter:$junitVersion")
    testImplementation("com.tngtech.archunit:archunit:$archunitVersion")
    testImplementation("org.assertj:assertj-core:$assertjVersion")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass.set("com.github.chriskn.gitlens.MainKt")
}

tasks.named("shadowJar") {
    val jar = this as com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
    jar.archiveBaseName.set("gitlens")
    jar.archiveClassifier.set("")
    jar.archiveVersion.set(version.toString())
    jar.manifest {
        attributes["Main-Class"] = "com.github.chriskn.gitlens.MainKt"
        attributes["Implementation-Version"] = version
        // JNA, loaded by the terminal library of Clikt, calls a restricted method; without this entry every run prints four warning lines to stderr
        attributes["Enable-Native-Access"] = "ALL-UNNAMED"
    }
}

tasks.named<Jar>("jar") {
    archiveClassifier.set("plain")
}

tasks.named<Test>("test") {
    useJUnitPlatform()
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
    dependsOn(tasks.shadowJar)
    shouldRunAfter(tasks.test)
    useJUnitPlatform()
    // Tests must never touch the real ~/.gitlens (salt and cache).
    systemProperty("gitlens.home", layout.buildDirectory.dir("smoke-home").get().asFile.absolutePath)
    doFirst {
        systemProperty("gitlens.fatJar", fatJar.get().asFile.absolutePath)
        systemProperty("gitlens.version", project.version.toString())
    }
}

tasks.check {
    dependsOn(smokeTest)
}

testlogger {
    theme = if (System.getenv("CI") != null) ThemeType.PLAIN else ThemeType.STANDARD
    showSummary = true
    slowThreshold = 5000
    showFullStackTraces = false
}

// The pages of the HTML report: report-ui/ is built with Vite into report-ui/dist/report and packed into the jar below
// report-ui/. Node comes from the plugin (download), npm ci installs from the lockfile.
node {
    download.set(true)
    version.set(nodeVersion)
    nodeProjectDir.set(layout.projectDirectory.dir("report-ui"))
}

val reportUiInstall = tasks.register<NpmTask>("reportUiInstall") {
    description = "Installs the packages of report-ui from its lockfile"
    args.set(listOf("ci", "--no-audit", "--no-fund"))
    inputs.files("report-ui/package.json", "report-ui/package-lock.json")
    outputs.file("report-ui/node_modules/.package-lock.json")
}

val reportUiBuild = tasks.register<NpmTask>("reportUiBuild") {
    description = "Builds the pages of the HTML report"
    dependsOn(reportUiInstall)
    args.set(listOf("run", "build"))
    inputs.files("report-ui/package.json", "report-ui/package-lock.json", "report-ui/tsconfig.json")
    inputs.dir("report-ui/src")
    inputs.dir("report-ui/scripts")
    inputs.file("docs/assets/favicon.svg")
    outputs.dir("report-ui/dist/report")
}

tasks.named<ProcessResources>("processResources") {
    from(reportUiBuild) {
        into("report-ui")
    }
}

// Two reports of a small repository that a test fixture builds: the pages are developed and tested against them
// (report-ui/sample/, not committed). Open report-ui/sample/full/html/index.html.
val reportUiSample = tasks.register<JavaExec>("reportUiSample") {
    description = "Writes the reports of the sample repository to report-ui/sample"
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.github.chriskn.gitlens.fixtures.ReportSampleKt")
    javaLauncher.set(javaToolchains.launcherFor(java.toolchain))
    val work = layout.buildDirectory.dir("report-sample")
    val output = layout.projectDirectory.dir("report-ui/sample")
    args(work.get().asFile.path, output.asFile.path)
    systemProperty("gitlens.home", layout.buildDirectory.dir("report-sample-home").get().asFile.absolutePath)
    // the files, not the folder: an editor or a browser that holds the folder open would fail the delete
    doFirst { delete(work, fileTree(output)) }
    outputs.dir(output)
}

val reportUiTest = tasks.register<NpmTask>("reportUiTest") {
    description = "Type checks report-ui and runs its Vitest tests on the sample reports"
    dependsOn(reportUiInstall, reportUiSample)
    args.set(listOf("run", "check"))
    inputs.files("report-ui/package.json", "report-ui/tsconfig.json")
    inputs.dir("report-ui/src")
    inputs.dir("report-ui/scripts")
    inputs.dir("report-ui/test")
    inputs.dir("report-ui/sample")
    inputs.dir("src/test/resources/offboard")
    outputs.upToDateWhen { true }
}

// Every page and the ways of a reader in a real browser on file://. It needs Chromium (npx playwright-core install
// chromium) or Chrome, so it is not part of check; CI runs it.
tasks.register<NpmTask>("reportUiCheck") {
    description = "Opens every page of the sample reports in a browser and fails on an error, a warning or a request outside"
    group = "verification"
    dependsOn(reportUiInstall, reportUiSample)
    args.set(listOf("run", "browser"))
    inputs.dir("report-ui/sample")
    inputs.dir("report-ui/scripts")
    outputs.upToDateWhen { false }
}

tasks.check {
    dependsOn(reportUiTest)
}

tasks.named("assemble") {
    dependsOn(tasks.named("shadowJar"))
}

tasks.test {
    finalizedBy(tasks.jacocoTestReport)
    // Opt-in acceptance tests on real repositories: gradlew test -Dgitlens.equivalence=true -Dgitlens.equivalence.checkstyle=<path> -Dgitlens.equivalence.beam=<path>
    systemProperty("gitlens.equivalence", System.getProperty("gitlens.equivalence") ?: "false")
    systemProperty("gitlens.equivalence.checkstyle", System.getProperty("gitlens.equivalence.checkstyle") ?: "")
    systemProperty("gitlens.equivalence.beam", System.getProperty("gitlens.equivalence.beam") ?: "")
    // Opt-in blame measurement on a real repository: gradlew test -Dgitlens.blame.bench=<repo path> --tests "*BlameBenchTest*"
    systemProperty("gitlens.blame.bench", System.getProperty("gitlens.blame.bench") ?: "")
    systemProperty("gitlens.blame.scope", System.getProperty("gitlens.blame.scope") ?: "all")
    testLogging { showStandardStreams = System.getProperty("gitlens.blame.bench") != null }
    // Tests must never touch the real ~/.gitlens (salt and cache).
    systemProperty("gitlens.home", layout.buildDirectory.dir("test-home").get().asFile.absolutePath)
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
    // detekt 1.23 knows no JVM target above 22; it only parses the sources, so the target of the build does not matter
    jvmTarget = "21"
    reports {
        html.required.set(true)
        xml.required.set(true)
        txt.required.set(true)
    }
}

// detekt-formatting must match the detekt plugin; the plugins {} block cannot read detektVersion, so this checks it.
check(detekt.toolVersion == detektVersion) {
    "detektVersion ($detektVersion) differs from the detekt plugin version (${detekt.toolVersion}): change both"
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
                minimum = "0.956".toBigDecimal()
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
                minimum = "0.983".toBigDecimal()
            }
        }

        // Every package has at least this share of its instructions covered, so a new or renamed package is checked
        // too; the root package (Main.kt) is left out
        rule {
            element = "PACKAGE"
            excludes = listOf("com.github.chriskn.gitlens")
            limit {
                counter = "INSTRUCTION"
                value = "COVEREDRATIO"
                minimum = "0.80".toBigDecimal()
            }
        }
    }
}
