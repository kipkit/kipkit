package dev.kipkit.launcher.runtime

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SystemBarColorTest {
    @Test
    fun `parses hex colours in short and long form`() {
        assertEquals(0xFF121212.toInt(), parseCssColor("#121212"))
        assertEquals(0xFFAABBCC.toInt(), parseCssColor(" #abc "))
    }

    @Test
    fun `parses rgb and rgba in comma and space syntax`() {
        assertEquals(0xFF121212.toInt(), parseCssColor("rgb(18, 18, 18)"))
        assertEquals(0xFF121212.toInt(), parseCssColor("rgba(18,18,18,1)"))
        assertEquals(0xFF0A141E.toInt(), parseCssColor("RGB(10 20 30 / 50%)"))
        assertEquals(0xFFFF0000.toInt(), parseCssColor("rgb(300, 0, 0)"))
    }

    @Test
    fun `a transparent colour is no colour`() {
        assertNull(parseCssColor("rgba(0, 0, 0, 0)"))
        assertNull(parseCssColor("rgb(0 0 0 / 0%)"))
    }

    @Test
    fun `anything else is ignored`() {
        listOf("red", "hsl(0, 0%, 7%)", "#12", "#12345", "#gggggg", "rgb(1,2)", "url(x)", "rgb(1,2,3); background: x", "", "x".repeat(100))
            .forEach { assertNull(parseCssColor(it), it) }
    }

    @Test
    fun `the theme-color wins over the backgrounds`() {
        assertEquals(0xFF112233.toInt(), pageColorFrom("\"#112233|rgb(18, 18, 18)|rgb(0, 0, 0)\""))
    }

    @Test
    fun `without a usable theme-color the body background wins over the html one`() {
        assertEquals(0xFF121212.toInt(), pageColorFrom("\"|rgb(18, 18, 18)|rgb(255, 255, 255)\""))
        assertEquals(0xFFFFFFFF.toInt(), pageColorFrom("\"|rgba(0, 0, 0, 0)|rgb(255, 255, 255)\""))
        assertEquals(0xFF121212.toInt(), pageColorFrom("\"expression(x)|rgb(18, 18, 18)|\""))
    }

    @Test
    fun `no candidate means no colour`() {
        assertNull(pageColorFrom("\"||rgba(0, 0, 0, 0)\""))
        assertNull(pageColorFrom("null"))
        assertNull(pageColorFrom(null))
        assertNull(pageColorFrom("\"" + "#fff|".repeat(200) + "\""))
    }

    @Test
    fun `light backgrounds get dark bar icons and dark ones light icons`() {
        assertTrue(isLightColor(0xFFFFFFFF.toInt()))
        assertTrue(isLightColor(0xFFFFEB3B.toInt()))
        assertFalse(isLightColor(0xFF121212.toInt()))
        assertFalse(isLightColor(0xFF1E3A8A.toInt()))
    }

    @Test
    fun `the system theme colour follows night mode`() {
        assertEquals(0xFF121212.toInt(), systemThemeColor(isNight = true))
        assertEquals(0xFFFFFFFF.toInt(), systemThemeColor(isNight = false))
    }
}
