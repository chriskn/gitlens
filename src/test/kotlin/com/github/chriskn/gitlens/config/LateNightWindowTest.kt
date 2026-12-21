package com.github.chriskn.gitlens.config

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class LateNightWindowTest {

    @Test
    fun `a window within the day and one across midnight contain their hours`() {
        assertThat((0..23).filter { LateNightWindow.parse("0-4").contains(it) }).containsExactly(0, 1, 2, 3)
        assertThat((0..23).filter { LateNightWindow.parse("22-6").contains(it) })
            .containsExactly(0, 1, 2, 3, 4, 5, 22, 23)
    }

    @Test
    fun `a window may end at 24 and start at 0`() {
        assertThat((0..23).filter { LateNightWindow.parse("20-24").contains(it) }).containsExactly(20, 21, 22, 23)
        assertThat((0..23).filter { LateNightWindow.parse("0-1").contains(it) }).containsExactly(0)
    }

    @Test
    fun `the whole day is no window`() {
        assertThatThrownBy { LateNightWindow.parse("0-24") }.isInstanceOf(InvalidValueException::class.java)
    }

    @Test
    fun `an empty window is no window`() {
        for (text in listOf("4-4", "0-0", "24-24", "24-0")) {
            assertThatThrownBy { LateNightWindow.parse(text) }
                .describedAs(text)
                .isInstanceOf(InvalidValueException::class.java)
        }
    }

    @Test
    fun `a start of 24 and an end beyond 24 are no hours`() {
        for (text in listOf("24-6", "25-3", "3-25")) {
            assertThatThrownBy { LateNightWindow.parse(text) }
                .describedAs(text)
                .isInstanceOf(InvalidValueException::class.java)
        }
    }
}
