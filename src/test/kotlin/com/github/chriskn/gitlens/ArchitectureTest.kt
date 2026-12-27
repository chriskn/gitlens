package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.pipeline.Step
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import com.tngtech.archunit.library.Architectures.layeredArchitecture
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * The layers. Every package of the product is checked, so any new violation fails the test.
 */
class ArchitectureTest {

    private val classes = ClassFileImporter()
        .withImportOption(ImportOption.DoNotIncludeTests())
        .importPackages("com.github.chriskn.gitlens")

    @Test
    fun `the layers only depend on the layers the plan allows`() {
        val rule = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .layer("Root").definedBy("com.github.chriskn.gitlens")
            .layer("Cli").definedBy("..gitlens.cli..")
            .layer("Config").definedBy("..gitlens.config..")
            .layer("Pipeline").definedBy("..gitlens.pipeline..")
            .layer("Reader").definedBy("..gitlens.reader..")
            .optionalLayer("Filter").definedBy("..gitlens.filter..")
            .optionalLayer("Index").definedBy("..gitlens.index..")
            .layer("Analyzer").definedBy("..gitlens.analyzer..")
            .layer("Export").definedBy("..gitlens.export..")
            .layer("Anonymizer").definedBy("..gitlens.anonymizer..")
            .layer("Model").definedBy("..gitlens.model..")
            .whereLayer("Root").mayOnlyAccessLayers("Cli", "Config", "Model")
            .whereLayer(
                "Cli"
            ).mayOnlyAccessLayers(
                "Config",
                "Pipeline",
                "Reader",
                "Filter",
                "Index",
                "Analyzer",
                "Export",
                "Anonymizer",
                "Model"
            )
            .whereLayer("Pipeline").mayOnlyAccessLayers("Config", "Model")
            .whereLayer("Reader").mayOnlyAccessLayers("Config", "Pipeline", "Anonymizer", "Model")
            .whereLayer("Filter").mayOnlyAccessLayers("Config", "Pipeline", "Model")
            .whereLayer("Index").mayOnlyAccessLayers("Config", "Pipeline", "Reader", "Filter", "Model")
            .whereLayer("Analyzer").mayOnlyAccessLayers("Config", "Pipeline", "Index", "Model")
            .whereLayer("Export").mayOnlyAccessLayers("Model")
            .whereLayer("Anonymizer").mayOnlyAccessLayers("Config", "Model")
            .whereLayer("Config").mayNotAccessAnyLayer()
            .whereLayer("Model").mayNotAccessAnyLayer()
        rule.check(classes)
    }

    /** Only the facts code reads the touches of the file history and removes duplicate commits. */
    @Test
    fun `only the facts builder and the facts step use the file history and its touches`() {
        val owners = """.*\.(FactsBuilder|FactsStep|FileHistory|FileHistoryKt|Touch)(\$.*)?"""
        val rule = noClasses().that().haveNameNotMatching(owners)
            .should().dependOnClassesThat().haveNameMatching(""".*\.(FileHistory|Touch)(\$.*)?""")
            .because("the history of a file is turned into facts once, in the FactsBuilder")
        rule.check(classes)
    }

    /** `distinctBy` is inlined, so ArchUnit cannot see it: the sources are scanned for both forms of its lambda. */
    @Test
    fun `duplicate commits are removed only in the facts builder`() {
        val distinct = Regex("""distinctBy\s*\{""")
        val offenders = Files.walk(Path.of("src/main/kotlin")).use { paths ->
            paths.filter { it.toString().endsWith(".kt") && it.fileName.toString() != "FactsBuilder.kt" }
                .filter { distinct.containsMatchIn(Files.readString(it)) }
                .map { it.toString() }.toList()
        }
        assertThat(offenders).describedAs("files that call distinctBy outside the FactsBuilder").isEmpty()
    }

    /**
     * What a fix is, is decided in the model and by the file of issue types; how many days a date is old and which
     * hour is late, in the facts builders. An insight reads the value; the other files define the function, or read,
     * check and explain the setting.
     */
    @Test
    fun `values of the facts are not derived again`() {
        val owners = mapOf(
            Regex("""features\.bugfix""") to setOf("History.kt"),
            // with a date and an end; the function of the same name of a duration has one argument
            Regex("""daysBefore\([^,)]*,""") to setOf("FactsBuilder.kt", "FileHistory.kt"),
            Regex("""lateNightHours""") to setOf(
                "CommitFactsBuilder.kt",
                "Settings.kt",
                "SettingsValidator.kt",
                "TypedSettings.kt",
                "RunLimits.kt"
            ),
        )
        for ((derived, allowed) in owners) {
            val users = Files.walk(Path.of("src/main/kotlin")).use { paths ->
                paths.filter { it.toString().endsWith(".kt") && codeOf(it).any(derived::containsMatchIn) }
                    .map { it.fileName.toString() }.toList()
            }
            assertThat(users).describedAs("files that match $derived").isNotEmpty().isSubsetOf(allowed)
        }
    }

    private fun codeOf(file: Path): List<String> =
        Files.readAllLines(file).filterNot { it.trim().startsWith("*") || it.trim().startsWith("/") }

    /** Every UTC date and every start of a UTC day comes from the time file of the model, never inline. */
    @Test
    fun `the UTC zone is named only in the time file of the model`() {
        val utc = Regex("""ZoneOffset\.UTC|ZoneId\.of|ZoneOffset\.of""")
        val offenders = Files.walk(Path.of("src/main/kotlin")).use { paths ->
            paths.filter { it.toString().endsWith(".kt") && it.fileName.toString() != "GitTime.kt" }
                .filter { utc.containsMatchIn(Files.readString(it)) }
                .map { it.toString() }.toList()
        }
        assertThat(offenders).describedAs("files that name a time zone outside GitTime.kt").isEmpty()
    }

    /**
     * One formatting rule per type and unit. No other file formats a number; hex of a hash (`%02x`) is no number.
     */
    @Test
    fun `numbers are formatted only in MetricText`() {
        val formatting = Regex("""String\.format|DecimalFormat|setScale|"%[-0-9.]*[fdeEgG]"""")
        val offenders = Files.walk(Path.of("src/main/kotlin")).use { paths ->
            paths.filter { it.toString().endsWith(".kt") && it.fileName.toString() != "MetricText.kt" }
                .filter { formatting.containsMatchIn(Files.readString(it)) }
                .map { it.toString() }.toList()
        }
        assertThat(offenders).describedAs("files that format a number outside MetricText").isEmpty()
    }

    // ---------------------------------------------------------------- steps (no step knows another one)

    @Test
    fun `steps live in reader, filter, index and analyzer`() {
        classes().that().implement(Step::class.java)
            .should().resideInAnyPackage(
                "..gitlens.reader..",
                "..gitlens.filter..",
                "..gitlens.index..",
                "..gitlens.analyzer.."
            )
            .check(classes)
    }

    @Test
    fun `a step does not use another step`() {
        noClasses().that().implement(Step::class.java)
            .should().dependOnClassesThat().implement(Step::class.java)
            .because("results flow through the keys of the pipeline; a step must not know the class of another step")
            .check(classes)
    }

    // ---------------------------------------------------------------- cycles (rule 3)

    @Test
    fun `no cycles between the packages of the layers`() {
        slices().matching("com.github.chriskn.gitlens.(*)..").should().beFreeOfCycles().check(classes)
    }

    @Test
    fun `no cycles between any two packages, whatever their depth`() {
        slices().matching("com.github.chriskn.gitlens.(**)").should().beFreeOfCycles().check(classes)
    }

    // ---------------------------------------------------------------- library borders (rule 4)

    @Test
    fun `JGit is used only in the reader`() {
        noClasses().that().resideOutsideOfPackage("..gitlens.reader..")
            .should().dependOnClassesThat().resideInAPackage("org.eclipse.jgit..").check(classes)
    }

    @Test
    fun `kaml is used only in the config`() {
        noClasses().that().resideOutsideOfPackage("..gitlens.config..")
            .should().dependOnClassesThat().resideInAPackage("com.charleskorn.kaml..").check(classes)
    }

    @Test
    fun `POI is used only in the Excel writer`() {
        noClasses().that().haveNameNotMatching(""".*\.ExcelWriter(\$.*)?""")
            .should().dependOnClassesThat().resideInAPackage("org.apache.poi..").check(classes)
    }

    @Test
    fun `kotlinx html is used only in the HTML report writer`() {
        noClasses().that().haveNameNotMatching(""".*\.HtmlReportWriter(\$.*)?""")
            .should().dependOnClassesThat().resideInAPackage("kotlinx.html..").check(classes)
    }

    @Test
    fun `Clikt is used only in cli and the root`() {
        noClasses().that().resideOutsideOfPackages("..gitlens.cli..", "com.github.chriskn.gitlens")
            .should().dependOnClassesThat().resideInAPackage("com.github.ajalt.clikt..").check(classes)
    }

    /**
     * Writers only write (rule 8): no sum, mean, maximum or grouping of values in the export. The two `maxOf` of the
     * Excel layout (column width, filter range) are the only released statements; they size cells, they compute no
     * metric. A statement is the lines from its first line to the line that closes its last open parenthesis.
     */
    @Test
    fun `the export computes no metric`() {
        val calculating =
            Regex(
                """\b(average|averageOf|sumOf|sumBy|groupBy|maxOf|minOf)\b|\.count\s*\{|\.sum\(\)|\.max\(\)|\.min\(\)"""
            )
        val released = listOf("setColumnWidth(", "setAutoFilter(")
        val offenders = Files.walk(Path.of("src/main/kotlin/com/github/chriskn/gitlens/export")).use { paths ->
            paths.filter { it.toString().endsWith(".kt") }.flatMap { file ->
                statements(Files.readAllLines(file)).filter { calculating.containsMatchIn(it.text) }
                    .filter { st -> released.none { it in st.text } }
                    .map { "${file.fileName}:${it.firstLine}: ${it.text.trim()}" }.stream()
            }.toList()
        }
        assertThat(offenders).describedAs("statements in the export that compute a value").isEmpty()
    }

    private class Statement(val firstLine: Int, val text: String)

    /** Code lines without comments, joined while a parenthesis is open; a string is not read for parentheses. */
    private fun statements(lines: List<String>): List<Statement> {
        val string = Regex(""""[^"]*"""")
        val result = ArrayList<Statement>()
        var open = 0
        var first = 0
        val text = StringBuilder()
        lines.forEachIndexed { n, line ->
            val code = line.trim()
            val comment = code.startsWith("//") || code.startsWith("*") || code.startsWith("/*")
            if (open > 0 || !comment) {
                if (open == 0) {
                    first = n + 1
                    text.setLength(0)
                }
                text.append(line).append('\n')
                val bare = line.replace(string, "")
                open = maxOf(0, open + bare.count { it == '(' } - bare.count { it == ')' })
                if (open == 0) result.add(Statement(first, text.toString()))
            }
        }
        return result
    }

    /** A comment gives the reason, not the number of a decision, a phase or a planning file that readers cannot see. */
    @Test
    fun `no source names a decision, a phase or a planning file`() {
        val internal = Regex(
            """PLAN-PRD|PLAN\.md|\.planning|research/|Anforderungs|\bPRD\b|\bD[0-9]{1,2}\b|""" +
                """[Pp]hase [0-9]|\([0-9]{2}-0[0-9]"""
        )
        val own = setOf("ArchitectureTest.kt", "DocsColumnsTest.kt")
        val offenders = listOf("src/main", "src/test").flatMap { root ->
            Files.walk(Path.of(root)).use { paths ->
                paths.filter { it.toString().endsWith(".kt") && it.fileName.toString() !in own }
                    .flatMap { file ->
                        Files.readAllLines(file).withIndex()
                            .filter { internal.containsMatchIn(it.value) }
                            .map { "$file:${it.index + 1}" }.stream()
                    }.toList()
            }
        }
        assertThat(offenders).describedAs("lines that name an internal reference").isEmpty()
    }
}
