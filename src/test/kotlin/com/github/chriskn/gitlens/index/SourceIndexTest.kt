package com.github.chriskn.gitlens.index

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SourceIndexTest {

    private fun java(text: String) = HeaderScanner.packageOf(text, kotlin = false)
    private fun kotlin(text: String) = HeaderScanner.packageOf(text, kotlin = true)

    // ------------------------------------------------------------------ the package

    @Test
    fun `a java package declaration is found`() {
        assertEquals("de.firma.billing", java("package de.firma.billing;\n\npublic class A {}\n"))
    }

    @Test
    fun `a kotlin package declaration without semicolon is found`() {
        assertEquals("de.firma.billing", kotlin("package de.firma.billing\n\nclass A\n"))
    }

    @Test
    fun `no package declaration means the default package`() {
        assertNull(java("public class A {}\n"))
        assertNull(kotlin("class A\n"))
        assertNull(java(""))
        assertNull(java("import java.util.List;\nclass A {}\n"))
    }

    @Test
    fun `license comments and blank lines before the package are skipped`() {
        val text = "/*\n * Copyright 2020 Someone\n * package fake.one;\n */\n\n// package fake.two;\npackage real.one;\n"
        assertEquals("real.one", java(text))
    }

    @Test
    fun `a package inside a comment is not a package`() {
        assertNull(java("// package fake.one;\nclass A {}\n"))
        assertNull(java("/* package fake.one; */\nclass A {}\n"))
    }

    @Test
    fun `kotlin comments nest and java comments do not`() {
        assertEquals("a.b", kotlin("/* outer /* inner */ still outer */\npackage a.b\n"))
        // In Java the first closing marker ends the comment; the rest is code, so there is no package here.
        assertNull(java("/* outer /* inner */ still outer */\npackage a.b;\n"))
    }

    @Test
    fun `file annotations before a kotlin package are skipped`() {
        assertEquals("a.b", kotlin("@file:JvmName(\"Util\")\n@file:Suppress(\"unused\", \"x\")\npackage a.b\n"))
    }

    @Test
    fun `annotations before a java package as in package-info are skipped`() {
        assertEquals("a.b", java("@Deprecated\n@SomeAnnotation(value = \"x)y\")\npackage a.b;\n"))
    }

    @Test
    fun `a byte order mark and windows line endings do not matter`() {
        assertEquals("a.b", java("﻿package a.b;\r\nclass A {}\r\n"))
    }

    @Test
    fun `backticks in a kotlin package are dropped`() {
        assertEquals("a.in.b", kotlin("package a.`in`.b\n"))
    }

    @Test
    fun `spaces and a trailing semicolon after the name are tolerated`() {
        assertEquals("a.b", java("package   a.b ;\n"))
    }

    @Test
    fun `a class that mentions the word package later is not misread`() {
        assertNull(java("class A { String s = \"package x.y;\"; }\n"))
    }

    // ------------------------------------------------------------------ the entry

    @Test
    fun `the class fqn is the package and the file name`() {
        val e = SourceIndex.entry("src/main/java/de/firma/Invoice.java", "package de.firma;\nclass Invoice {}\n")
        assertEquals("de.firma", e.packageName)
        assertEquals("de.firma.Invoice", e.classFqn)
        assertEquals("src/main/java/de/firma/Invoice.java", e.path)
    }

    @Test
    fun `the package comes from the declaration, not from the directory`() {
        val e = SourceIndex.entry("src/main/java/wrong/dir/A.java", "package right.pkg;\nclass A {}\n")
        assertEquals("right.pkg.A", e.classFqn)
    }

    @Test
    fun `a file in the default package is shown as default`() {
        val e = SourceIndex.entry("A.java", "class A {}\n")
        assertEquals("(default)", e.packageName)
        assertEquals("A", e.classFqn)
    }

    @Test
    fun `a kotlin file is named after the file`() {
        val e = SourceIndex.entry("src/main/kotlin/Utils.kt", "package a.b\nfun f() {}\n")
        assertEquals("a.b.Utils", e.classFqn)
    }

    @Test
    fun `only java and kotlin files are sources`() {
        assertTrue(SourceIndex.isSource("a/B.java"))
        assertTrue(SourceIndex.isSource("a/B.kt"))
        assertFalse(SourceIndex.isSource("a/B.kts"))
        assertFalse(SourceIndex.isSource("a/B.xml"))
        assertFalse(SourceIndex.isSource("a/B.javascript"))
    }

    @Test
    fun `lines are counted like an editor does`() {
        assertEquals(0, SourceIndex.lines(""))
        assertEquals(1, SourceIndex.lines("a"))
        assertEquals(1, SourceIndex.lines("a\n"))
        assertEquals(2, SourceIndex.lines("a\nb"))
        assertEquals(2, SourceIndex.lines("a\nb\n"))
        assertEquals(3, SourceIndex.lines("a\n\nb\n"))
    }
}
