package com.github.chriskn.gitlens

import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.library.Architectures.layeredArchitecture
import org.junit.jupiter.api.Test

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
}
