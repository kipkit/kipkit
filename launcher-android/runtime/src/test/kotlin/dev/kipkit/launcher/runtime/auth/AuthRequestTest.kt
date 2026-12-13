package dev.kipkit.launcher.runtime.auth

import dev.kipkit.launcher.runtime.BridgeException
import dev.kipkit.launcher.runtime.HostErrorCode
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private fun parse(json: String) = parseAuthParams(Json.parseToJsonElement(json))

private fun codeOf(json: String): HostErrorCode = assertThrows(BridgeException::class.java) { parse(json) }.code

class AuthRequestTest {
    @Test
    fun `defaults are loopback and 300 seconds`() {
        val request = parse("""{"url":"https://accounts.example.com/authorize"}""")

        assertEquals(AuthRedirect.Loopback, request.redirect)
        assertEquals(DEFAULT_TIMEOUT_SECONDS, request.timeoutSeconds)
        assertEquals("https://accounts.example.com/authorize", request.url)
    }

    @Test
    fun `explicit redirect and timeout are kept`() {
        val request = parse("""{"url":"https://a.example/","redirect":"scheme","timeoutSeconds":30}""")

        assertEquals(AuthRedirect.Scheme, request.redirect)
        assertEquals(30, request.timeoutSeconds)
        assertEquals(600, parse("""{"url":"https://a.example/","timeoutSeconds":600}""").timeoutSeconds)
    }

    @Test
    fun `SEC-RT-20 only absolute https urls are accepted`() {
        listOf(
            "http://a.example/",
            "javascript:alert(1)",
            "intent://x#Intent;end",
            "data:text/html,x",
            "file:///etc/passwd",
            "//a.example/",
            "a.example",
        ).forEach { assertEquals(HostErrorCode.E_INVALID_ARGUMENT, codeOf("""{"url":"$it"}"""), it) }
        assertEquals("HTTPS://A.example/", parse("""{"url":"HTTPS://A.example/"}""").url)
    }

    @Test
    fun `SEC-RT-20 user info is rejected wherever the at sign sits in the authority`() {
        listOf("https://user@a.example/", "https://user:pw@a.example/", "https://@a.example/", "https://a.example@evil.example/")
            .forEach { assertEquals(HostErrorCode.E_INVALID_ARGUMENT, codeOf("""{"url":"$it"}"""), it) }
        parse("""{"url":"https://a.example/path?email=me@x.com#a@b"}""")
    }

    @Test
    fun `SEC-RT-20 spaces, control characters, backslashes and an empty host are rejected`() {
        listOf(
            "https://a.example/ x",
            "https://a.example/\\u0000",
            "https://a.example/\\n",
            "https://a.example\\\\@evil.example/",
            "https:///x",
            "https://",
        ).forEach { assertEquals(HostErrorCode.E_INVALID_ARGUMENT, codeOf("""{"url":"$it"}"""), it) }
    }

    @Test
    fun `SEC-RT-20 the url limit is 8 KiB of bytes`() {
        val prefix = "https://a.example/"
        parse("""{"url":"$prefix${"x".repeat(MAX_AUTH_URL_BYTES - prefix.length)}"}""")

        assertEquals(HostErrorCode.E_INVALID_ARGUMENT, codeOf("""{"url":"$prefix${"x".repeat(MAX_AUTH_URL_BYTES - prefix.length + 1)}"}"""))
        assertEquals(
            HostErrorCode.E_INVALID_ARGUMENT,
            codeOf("""{"url":"$prefix${"\u20ac".repeat(MAX_AUTH_URL_BYTES / 3)}"}"""),
        )
    }

    @Test
    fun `the timeout must be an integer from 30 to 600`() {
        listOf("29", "601", "0", "-30", "300.5", "\"300\"", "null", "true").forEach {
            assertEquals(HostErrorCode.E_INVALID_ARGUMENT, codeOf("""{"url":"https://a.example/","timeoutSeconds":$it}"""), it)
        }
    }

    @Test
    fun `the https redirect kind is not supported yet and anything else is invalid`() {
        assertEquals(HostErrorCode.E_NOT_SUPPORTED, codeOf("""{"url":"https://a.example/","redirect":"https"}"""))
        assertEquals(HostErrorCode.E_INVALID_ARGUMENT, codeOf("""{"url":"https://a.example/","redirect":"custom"}"""))
        assertEquals(HostErrorCode.E_INVALID_ARGUMENT, codeOf("""{"url":"https://a.example/","redirect":1}"""))
    }

    @Test
    fun `params must be an object with a url and no unknown fields`() {
        listOf("null", "[]", "{}", """{"url":"https://a.example/","state":"x"}""", """{"url":null}""").forEach {
            assertEquals(HostErrorCode.E_INVALID_ARGUMENT, codeOf(it), it)
        }
        assertThrows(BridgeException::class.java) { parseAuthParams(null) }
    }

    @Test
    fun `every redirect placeholder is replaced with the percent-encoded redirect uri`() {
        val url = "https://a.example/auth?redirect_uri={redirect_uri}&again=%7Bredirect_uri%7D&lower=%7bredirect_uri%7d&keep={other}"

        val result = substituteRedirectUri(url, "http://127.0.0.1:5000/")

        val encoded = "http%3A%2F%2F127.0.0.1%3A5000%2F"
        assertEquals("https://a.example/auth?redirect_uri=$encoded&again=$encoded&lower=$encoded&keep={other}", result)
    }

    @Test
    fun `the scheme redirect uri is encoded and a dollar sign in the uri is harmless`() {
        assertEquals(
            "https://a.example/?r=dev.kipkit.launcher%3A%2Fauth%2Fcallback",
            substituteRedirectUri("https://a.example/?r={redirect_uri}", SCHEME_REDIRECT_URI),
        )
        assertEquals("https://a.example/?r=%24%261", substituteRedirectUri("https://a.example/?r={redirect_uri}", "$&1"))
    }

    @Test
    fun `scheme links are recognised exactly`() {
        assertTrue(isSchemeCallback("dev.kipkit.launcher:/auth/callback"))
        assertTrue(isSchemeCallback("dev.kipkit.launcher:/auth/callback?code=a&state=b"))
        assertTrue(isSchemeCallback("dev.kipkit.launcher:/auth/callback#code=a"))
        assertTrue(isSchemeReturn("dev.kipkit.launcher:/auth/return"))
        assertFalse(isSchemeCallback("dev.kipkit.launcher:/auth/callbackx"))
        assertFalse(isSchemeCallback("dev.kipkit.launcher:/auth/callback/more"))
        assertFalse(isSchemeCallback("dev.kipkit.launcher://auth/callback"))
        assertFalse(isSchemeCallback("dev.kipkit.launcher:/auth/return"))
        assertFalse(isSchemeReturn("https://dev.kipkit.launcher:/auth/return"))
        assertFalse(isSchemeReturn("dev.kipkit.launcher:/auth/return/x"))
    }
}
