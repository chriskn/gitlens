package com.github.chriskn.gitlens.index

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class SourceIndexTest {

    private fun java(text: String) = HeaderScanner.packageOf(text, kotlin = false)
    private fun kotlin(text: String) = HeaderScanner.packageOf(text, kotlin = true)

    // ------------------------------------------------------------------ the package

    @Test
    fun `a java package declaration is found`() {
        assertThat(java("package de.firma.billing;\n\npublic class A {}\n")).isEqualTo("de.firma.billing")
    }

    @Test
    fun `a kotlin package declaration without semicolon is found`() {
        assertThat(kotlin("package de.firma.billing\n\nclass A\n")).isEqualTo("de.firma.billing")
    }

    @Test
    fun `no package declaration means the default package`() {
        assertThat(java("public class A {}\n")).isNull()
        assertThat(kotlin("class A\n")).isNull()
        assertThat(java("")).isNull()
        assertThat(java("import java.util.List;\nclass A {}\n")).isNull()
    }

    @Test
    fun `license comments and blank lines before the package are skipped`() {
        val text = "/*\n * Copyright 2020 Someone\n * package fake.one;\n */\n\n// package fake.two;\npackage " +
            "real.one;\n"
        assertThat(java(text)).isEqualTo("real.one")
    }

    @Test
    fun `a package inside a comment is not a package`() {
        assertThat(java("// package fake.one;\nclass A {}\n")).isNull()
        assertThat(java("/* package fake.one; */\nclass A {}\n")).isNull()
    }

    @Test
    fun `kotlin comments nest and java comments do not`() {
        assertThat(kotlin("/* outer /* inner */ still outer */\npackage a.b\n")).isEqualTo("a.b")
        // In Java the first closing marker ends the comment; the rest is code, so there is no package here.
        assertThat(java("/* outer /* inner */ still outer */\npackage a.b;\n")).isNull()
    }

    @Test
    fun `file annotations before a kotlin package are skipped`() {
        assertThat(kotlin("@file:JvmName(\"Util\")\n@file:Suppress(\"unused\", \"x\")\npackage a.b\n")).isEqualTo("a.b")
    }

    @Test
    fun `annotations before a java package as in package-info are skipped`() {
        assertThat(java("@Deprecated\n@SomeAnnotation(value = \"x)y\")\npackage a.b;\n")).isEqualTo("a.b")
    }

    @Test
    fun `a byte order mark and windows line endings do not matter`() {
        assertThat(java("﻿package a.b;\r\nclass A {}\r\n")).isEqualTo("a.b")
    }

    @Test
    fun `backticks in a kotlin package are dropped`() {
        assertThat(kotlin("package a.`in`.b\n")).isEqualTo("a.in.b")
    }

    @Test
    fun `spaces and a trailing semicolon after the name are tolerated`() {
        assertThat(java("package   a.b ;\n")).isEqualTo("a.b")
    }

    @Test
    fun `a class that mentions the word package later is not misread`() {
        assertThat(java("class A { String s = \"package x.y;\"; }\n")).isNull()
    }

    // ------------------------------------------------------------------ the entry

    @Test
    fun `the class fqn is the package and the file name`() {
        val e = SourceIndex.entry("src/main/java/de/firma/Invoice.java", "package de.firma;\nclass Invoice {}\n")
        assertThat(e.packageName).isEqualTo("de.firma")
        assertThat(e.classFqn).isEqualTo("de.firma.Invoice")
        assertThat(e.path).isEqualTo("src/main/java/de/firma/Invoice.java")
    }

    @Test
    fun `the package comes from the declaration, not from the directory`() {
        val e = SourceIndex.entry("src/main/java/wrong/dir/A.java", "package right.pkg;\nclass A {}\n")
        assertThat(e.classFqn).isEqualTo("right.pkg.A")
    }

    @Test
    fun `a file in the default package is shown as default`() {
        val e = SourceIndex.entry("A.java", "class A {}\n")
        assertThat(e.packageName).isEqualTo("(default)")
        assertThat(e.classFqn).isEqualTo("A")
    }

    @Test
    fun `a kotlin file is named after the file`() {
        val e = SourceIndex.entry("src/main/kotlin/Utils.kt", "package a.b\nfun f() {}\n")
        assertThat(e.classFqn).isEqualTo("a.b.Utils")
    }

    @Test
    fun `only java and kotlin files are sources`() {
        assertThat(SourceIndex.isSource("a/B.java")).isTrue()
        assertThat(SourceIndex.isSource("a/B.kt")).isTrue()
        assertThat(SourceIndex.isSource("a/B.kts")).isFalse()
        assertThat(SourceIndex.isSource("a/B.xml")).isFalse()
        assertThat(SourceIndex.isSource("a/B.javascript")).isFalse()
    }

    @Test
    fun `lines are counted like an editor does`() {
        assertThat(SourceIndex.lines("")).isEqualTo(0)
        assertThat(SourceIndex.lines("a")).isEqualTo(1)
        assertThat(SourceIndex.lines("a\n")).isEqualTo(1)
        assertThat(SourceIndex.lines("a\nb")).isEqualTo(2)
        assertThat(SourceIndex.lines("a\nb\n")).isEqualTo(2)
        assertThat(SourceIndex.lines("a\n\nb\n")).isEqualTo(3)
    }

    @Test
    fun `the package after a bracketed list of file annotations is found`() {
        val text = "@file:[JvmName(\"X]\") JvmMultifileClass]\n\npackage a.b\n\nfun f() = 1\n"

        assertThat(HeaderScanner.packageOf(text, true)).isEqualTo("a.b")
    }

    @Test
    fun `brackets and quotes in comments, texts and characters of an annotation do not hide the package`() {
        val texts = listOf(
            "@file:Suppress(\n  \"A\", // the \" of the parser\n  \"B\"\n)\npackage a.b\n",
            "@file:Suppress(\n  \"A\", // a) long lines\n)\npackage a.b\n",
            "@file:Suppress(\"A\" /* \" ( */)\npackage a.b\n",
            "@file:Suppress(\n  \"A\", // don't\n)\npackage a.b\n",
            "@file:Doc(\"https://x/(\")\npackage a.b\n",
            "@file:Doc(\"\"\"a \" ) b\"\"\"\")\npackage a.b\n",
            "@file:Doc('\"', '\\'', ')')\npackage a.b\n",
        )
        assertThat(texts.filter { HeaderScanner.packageOf(it, true) != "a.b" }).isEmpty()
    }

    @Test
    fun `an annotation that does not end hides the package`() {
        for (text in listOf(
            "@file:Doc(\"a\npackage a.b\n",
            "@file:Doc(\"\"\"a\npackage a.b\n",
            "@file:Doc((1)\npackage a"
        )) {
            assertThat(HeaderScanner.packageOf(text, true)).describedAs(text).isNull()
        }
    }
}
