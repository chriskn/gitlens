package com.github.chriskn.gitlens

import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import com.tngtech.archunit.library.Architectures.layeredArchitecture
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * The layers of PLAN-PRD §3. Every package of the product is checked, so any new violation fails the test.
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
            .whereLayer("Cli").mayOnlyAccessLayers("Config", "Pipeline", "Reader", "Filter", "Index", "Analyzer", "Export", "Anonymizer", "Model")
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

    /** R1: only the facts code reads the touches of the file history and removes duplicate commits (16-02). */
    @Test
    fun `only the facts builder and the facts step use the file history and its touches`() {
        val owners = """.*\.(FactsBuilder|FactsStep|FileHistory|FileHistoryKt|Touch)(\$.*)?"""
        val rule = noClasses().that().haveNameNotMatching(owners)
            .should().dependOnClassesThat().haveNameMatching(""".*\.(FileHistory|Touch)(\$.*)?""")
            .because("R1: the history of a file is turned into facts once, in the FactsBuilder")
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

    /** R2: one formatting rule per type and unit. No other file formats a number; hex of a hash (`%02x`) is no number. */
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
}
