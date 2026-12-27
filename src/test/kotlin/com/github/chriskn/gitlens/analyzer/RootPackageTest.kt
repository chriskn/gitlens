package com.github.chriskn.gitlens.analyzer

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** The part of the names that the report leaves out. */
class RootPackageTest {

    @Test
    fun `the longest package with four fifths of the classes is the root package`() {
        assertThat(RootPackage.of(List(4) { "org.shop.pay" } + "org.shop.order")).isEqualTo("org.shop.pay")
        assertThat(RootPackage.of(listOf("org.shop.pay", "org.shop.order", "org.shop"))).isEqualTo("org.shop")
        assertThat(RootPackage.of(List(3) { "org.shop" } + "com.acme")).isEmpty()
    }

    @Test
    fun `the default package is no root package`() {
        assertThat(RootPackage.of(listOf("(default)"))).isEmpty()
        assertThat(RootPackage.of(emptyList())).isEmpty()
    }
}
