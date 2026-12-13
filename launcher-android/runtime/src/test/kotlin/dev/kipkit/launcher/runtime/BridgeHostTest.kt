package dev.kipkit.launcher.runtime

import dev.kipkit.launcher.runtime.auth.AuthRedirect
import dev.kipkit.launcher.runtime.auth.AuthRequest
import dev.kipkit.launcher.runtime.auth.AuthResult
import dev.kipkit.launcher.runtime.notify.DeviceTime
import dev.kipkit.launcher.runtime.notify.FakeNotifications
import dev.kipkit.launcher.runtime.notify.NotificationPort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private const val ORIGIN = "https://aabcdefghijklmnopqrstuvwxy.kipkit.invalid"

// The codes `parseReply` in packages/sdk/src/bridge.ts accepts.
private val SDK_ERROR_CODES =
    setOf("E_NOT_SUPPORTED", "E_PERMISSION_DENIED", "E_INVALID_ARGUMENT", "E_QUOTA_EXCEEDED", "E_RATE_LIMITED", "E_CANCELLED", "E_INTERNAL")

private class FakeStore : AppKeyValueStore {
    val values = mutableMapOf<Pair<String, String>, String>()
    var failure: Exception? = null

    override suspend fun get(
        appId: String,
        key: String,
    ): String? = failing { values[appId to key] }

    override suspend fun set(
        appId: String,
        key: String,
        jsonValue: String,
    ) = failing { values[appId to key] = jsonValue }

    override suspend fun delete(
        appId: String,
        key: String,
    ) = failing {
        values.remove(appId to key)
        Unit
    }

    override suspend fun keys(
        appId: String,
        prefix: String,
    ): List<String> =
        failing {
            values.keys
                .filter { it.first == appId && it.second.startsWith(prefix) }
                .map { it.second }
                .sorted()
        }

    override suspend fun clear(appId: String) =
        failing {
            values.keys.removeAll { it.first == appId }
            Unit
        }

    private fun <T> failing(block: () -> T): T {
        failure?.let { throw it }
        return block()
    }
}

private class FakeSignIn : SignInPort {
    var inForeground = true
    var failure: BridgeException? = null
    val opened = mutableListOf<AuthRequest>()

    override val isAppInForeground: Boolean get() = inForeground

    override suspend fun open(request: AuthRequest): AuthResult {
        opened += request
        failure?.let { throw it }
        return AuthResult("http://127.0.0.1:5000/?code=c", "http://127.0.0.1:5000/")
    }
}

class BridgeHostTest {
    private val store = FakeStore()
    private val signIn = FakeSignIn()
    private var granted: Set<String>? = emptySet()
    private val notifications = FakeNotifications()
    private val host = BridgeHost(ORIGIN, "app.one", store, signIn, NotificationPort(notifications, DeviceTime()) {}) { granted }

    private fun call(
        method: String,
        params: String? = null,
        id: String = "c1",
        origin: String = ORIGIN,
    ): String? {
        val parameters = if (params == null) "" else ""","p":$params"""
        return runBlocking { host.handle(origin, """{"v":1,"id":"$id","m":"$method"$parameters}""") }
    }

    private fun parse(reply: String?): JsonObject = Json.parseToJsonElement(requireNotNull(reply)).jsonObject

    private fun errorCode(reply: String?): String =
        parse(reply)
            .getValue("e")
            .jsonObject
            .getValue("code")
            .jsonPrimitive.content

    private fun assertSdkAcceptsEnvelope(reply: String?) {
        val message = parse(reply)
        assertEquals(1, message.getValue("v").jsonPrimitive.int)
        assertTrue(message.getValue("id").jsonPrimitive.isString)
        if (message.getValue("ok").jsonPrimitive.boolean) return
        val error = message.getValue("e").jsonObject
        assertTrue(error.getValue("code").jsonPrimitive.content in SDK_ERROR_CODES)
        assertTrue(error.getValue("message").jsonPrimitive.isString)
    }

    @Test
    fun `replies use the envelope the SDK accepts`() {
        val success = call("storage.set", """{"key":"a","value":1}""")
        val failure = call("storage.get", """{"key":""}""")

        assertSdkAcceptsEnvelope(success)
        assertSdkAcceptsEnvelope(failure)
        assertEquals("""{"v":1,"id":"c1","ok":true}""", success)
    }

    @Test
    fun `storage round trips any JSON value and echoes the request id`() {
        call("storage.set", """{"key":"cfg","value":{"n":[1,2.5,"x",null,true]}}""", id = "set-1")

        val reply = parse(call("storage.get", """{"key":"cfg"}""", id = "get-1"))

        assertEquals("get-1", reply.getValue("id").jsonPrimitive.content)
        assertEquals("""{"n":[1,2.5,"x",null,true]}""", reply.getValue("r").toString())
    }

    @Test
    fun `a missing key answers without a result so the SDK resolves undefined`() {
        assertEquals("""{"v":1,"id":"c1","ok":true}""", call("storage.get", """{"key":"nope"}"""))
    }

    @Test
    fun `a stored null is returned as null`() {
        call("storage.set", """{"key":"k","value":null}""")

        assertEquals("""{"v":1,"id":"c1","ok":true,"r":null}""", call("storage.get", """{"key":"k"}"""))
    }

    @Test
    fun `keys filters by prefix and delete removes`() {
        call("storage.set", """{"key":"todo:1","value":1}""")
        call("storage.set", """{"key":"todo:2","value":2}""")
        call("storage.set", """{"key":"note","value":3}""")
        call("storage.delete", """{"key":"todo:1"}""")

        assertEquals("""["todo:2"]""", parse(call("storage.keys", """{"prefix":"todo:"}""")).getValue("r").toString())
        assertEquals("""["note","todo:2"]""", parse(call("storage.keys", "{}")).getValue("r").toString())
        assertEquals("""["note","todo:2"]""", parse(call("storage.keys")).getValue("r").toString())
    }

    @Test
    fun `storage is scoped to the app id`() {
        store.values["other.app" to "k"] = "1"

        assertEquals("""{"v":1,"id":"c1","ok":true}""", call("storage.get", """{"key":"k"}"""))
        assertEquals("[]", parse(call("storage.keys", "{}")).getValue("r").toString())
    }

    @Test
    fun `SEC-RT-02 a message from another origin is ignored`() {
        assertNull(call("storage.set", """{"key":"a","value":1}""", origin = "https://other.kipkit.invalid"))
        assertNull(call("storage.set", """{"key":"a","value":1}""", origin = "https://evil.com"))
        assertNull(call("storage.set", """{"key":"a","value":1}""", origin = "null"))
        assertNull(call("storage.set", """{"key":"a","value":1}""", origin = "$ORIGIN.evil.com"))
        assertTrue(store.values.isEmpty())
    }

    @Test
    fun `the app origin is accepted with or without a trailing slash`() {
        assertFalse(host.isTrustedOrigin("http://aabcdefghijklmnopqrstuvwxy.kipkit.invalid"))
        assertTrue(host.isTrustedOrigin("$ORIGIN/"))
        assertTrue(host.isTrustedOrigin(ORIGIN))
    }

    @Test
    fun `SEC-RT-14 a method whose permission is not granted is denied`() {
        assertEquals("E_PERMISSION_DENIED", errorCode(call("notify", """{"title":"hi"}""")))
        assertEquals("E_PERMISSION_DENIED", errorCode(call("schedule", """{"id":"a"}""")))
        assertEquals("E_PERMISSION_DENIED", errorCode(call("cancel", """{"id":"a"}""")))
        assertEquals("E_PERMISSION_DENIED", errorCode(call("scheduled")))
    }

    @Test
    fun `SEC-RT-19 auth open without the auth permission is denied and opens nothing`() {
        assertEquals("E_PERMISSION_DENIED", errorCode(call("auth.open", """{"url":"https://accounts.example.com/authorize"}""")))

        granted = setOf("notifications", "secrets")
        assertEquals("E_PERMISSION_DENIED", errorCode(call("auth.open", """{"url":"https://accounts.example.com/authorize"}""")))
        assertTrue(signIn.opened.isEmpty())
    }

    @Test
    fun `auth open from an app that is not in the foreground is denied`() {
        granted = setOf("auth")
        signIn.inForeground = false

        assertEquals("E_PERMISSION_DENIED", errorCode(call("auth.open", """{"url":"https://accounts.example.com/authorize"}""")))
        assertTrue(signIn.opened.isEmpty())
    }

    @Test
    fun `auth open answers callbackUrl and redirectUri with the defaults filled in`() {
        granted = setOf("auth")

        val reply = call("auth.open", """{"url":"https://accounts.example.com/authorize?redirect_uri={redirect_uri}"}""")

        assertSdkAcceptsEnvelope(reply)
        val result = parse(reply).getValue("r").jsonObject
        assertEquals("http://127.0.0.1:5000/?code=c", result.getValue("callbackUrl").jsonPrimitive.content)
        assertEquals("http://127.0.0.1:5000/", result.getValue("redirectUri").jsonPrimitive.content)
        assertEquals(AuthRedirect.Loopback, signIn.opened.single().redirect)
        assertEquals(300, signIn.opened.single().timeoutSeconds)
    }

    @Test
    fun `SEC-RT-20 auth open with an unusable url is rejected before anything is opened`() {
        granted = setOf("auth")
        val bad =
            listOf("http://a.example/x", "javascript:alert(1)", "intent://x#Intent;end", "data:text/html,hi", "https://u:p@a.example/x")

        bad.forEach { assertEquals("E_INVALID_ARGUMENT", errorCode(call("auth.open", """{"url":"$it"}""")), it) }
        assertEquals(
            "E_INVALID_ARGUMENT",
            errorCode(
                call(
                    "auth.open",
                    """{"url":"https://a.example/xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"}""",
                ),
            ),
        )
        assertEquals("E_INVALID_ARGUMENT", errorCode(call("auth.open", """{"url":5}""")))
        assertEquals("E_INVALID_ARGUMENT", errorCode(call("auth.open", """{"url":"https://a.example/","timeoutSeconds":5}""")))
        assertEquals("E_INVALID_ARGUMENT", errorCode(call("auth.open", """{"url":"https://a.example/","extra":1}""")))
        assertEquals("E_INVALID_ARGUMENT", errorCode(call("auth.open")))
        assertTrue(signIn.opened.isEmpty())
    }

    @Test
    fun `auth open with the https redirect kind is not supported yet`() {
        granted = setOf("auth")

        assertEquals("E_NOT_SUPPORTED", errorCode(call("auth.open", """{"url":"https://a.example/","redirect":"https"}""")))
        assertTrue(signIn.opened.isEmpty())
    }

    @Test
    fun `sign-in failures reach the app with their own code`() {
        granted = setOf("auth")
        val failures = listOf(HostErrorCode.E_RATE_LIMITED, HostErrorCode.E_CANCELLED, HostErrorCode.E_NOT_SUPPORTED)

        failures.forEach {
            signIn.failure = BridgeException(it, "no")
            val reply = call("auth.open", """{"url":"https://a.example/"}""")
            assertSdkAcceptsEnvelope(reply)
            assertEquals(it.name, errorCode(reply))
        }
    }

    @Test
    fun `SEC-RT-13 permissions are read from the registry on every call`() {
        granted = setOf("notifications")
        assertEquals("""{"v":1,"id":"c1","ok":true}""", call("notify", """{"title":"hi"}"""))

        granted = emptySet()
        assertEquals("E_PERMISSION_DENIED", errorCode(call("notify", """{"title":"hi"}""")))
    }

    @Test
    fun `SEC-RT-14 nothing in the request can grant a permission`() {
        val message = """{"v":1,"id":"c1","m":"notify","p":{"title":"hi"},"permissions":["notifications"],"granted":true}"""

        assertEquals("E_PERMISSION_DENIED", errorCode(runBlocking { host.handle(ORIGIN, message) }))
    }

    @Test
    fun `an app that is no longer installed gets nothing`() {
        granted = null

        assertEquals("E_PERMISSION_DENIED", errorCode(call("storage.get", """{"key":"a"}""")))
    }

    @Test
    fun `methods of later milestones and unknown ones answer not supported`() {
        granted = setOf("notifications")

        assertEquals("E_NOT_SUPPORTED", errorCode(call("files.open")))
        assertEquals("E_NOT_SUPPORTED", errorCode(call("")))
    }

    @Test
    fun `SEC-RT-15 a message over 1 MiB is rejected without being parsed`() {
        val padding = "x".repeat(MAX_MESSAGE_BYTES)
        val message = """{"v":1,"id":"big-1","m":"storage.set","p":{"key":"a","value":"$padding"}}"""

        val reply = runBlocking { host.handle(ORIGIN, message) }

        assertEquals("E_INVALID_ARGUMENT", errorCode(reply))
        assertEquals("big-1", parse(reply).getValue("id").jsonPrimitive.content)
        assertTrue(store.values.isEmpty())
    }

    @Test
    fun `SEC-RT-15 the limit counts bytes, not characters`() {
        val padding = "\u20ac".repeat(MAX_MESSAGE_BYTES / 3 + 1)

        assertTrue(isTooLarge("""{"id":"a","x":"$padding"}"""))
        assertFalse(isTooLarge("""{"id":"a"}"""))
    }

    @Test
    fun `SEC-RT-16 parameters outside the schema are invalid arguments`() {
        val invalid =
            listOf(
                "storage.get" to null,
                "storage.get" to "{}",
                "storage.get" to """{"key":1}""",
                "storage.get" to """{"key":""}""",
                "storage.get" to """{"key":"a","extra":1}""",
                "storage.get" to """["a"]""",
                "storage.get" to "\"a\"",
                "storage.set" to """{"key":"a"}""",
                "storage.set" to """{"value":1}""",
                "storage.set" to """{"key":"a","value":1,"ttl":5}""",
                "storage.delete" to """{"key":null}""",
                "storage.keys" to """{"prefix":5}""",
                "storage.keys" to """{"other":"x"}""",
            )

        invalid.forEach { (method, params) -> assertEquals("E_INVALID_ARGUMENT", errorCode(call(method, params)), "$method $params") }
        assertTrue(store.values.isEmpty())
    }

    @Test
    fun `SEC-RT-16 key and value limits are enforced in bytes`() {
        val maxKey = "k".repeat(MAX_KEY_BYTES)
        val tooLongKey = "k".repeat(MAX_KEY_BYTES + 1)
        val multibyteKey = "\u00e9".repeat(MAX_KEY_BYTES / 2 + 1)
        val maxValue = "v".repeat(MAX_VALUE_BYTES - 2)
        val tooLongValue = "v".repeat(MAX_VALUE_BYTES - 1)

        assertNotNull(parse(call("storage.set", """{"key":"$maxKey","value":1}""")).getValue("ok"))
        assertEquals("E_INVALID_ARGUMENT", errorCode(call("storage.set", """{"key":"$tooLongKey","value":1}""")))
        assertEquals("E_INVALID_ARGUMENT", errorCode(call("storage.get", """{"key":"$multibyteKey"}""")))
        assertEquals("E_INVALID_ARGUMENT", errorCode(call("storage.keys", """{"prefix":"$tooLongKey"}""")))
        assertTrue(parse(call("storage.set", """{"key":"a","value":"$maxValue"}""")).getValue("ok").jsonPrimitive.boolean)
        assertEquals("E_INVALID_ARGUMENT", errorCode(call("storage.set", """{"key":"b","value":"$tooLongValue"}""")))
    }

    @Test
    fun `SEC-STO-02 the store quota maps to E_QUOTA_EXCEEDED`() {
        store.failure = QuotaExceededException()

        assertEquals("E_QUOTA_EXCEEDED", errorCode(call("storage.set", """{"key":"a","value":1}""")))
    }

    @Test
    fun `E_INTERNAL never leaks the failure`() {
        store.failure = IllegalStateException("SQLITE_CORRUPT at /data/user/0/dev.kipkit/secret.db")

        val reply = call("storage.get", """{"key":"a"}""")

        assertEquals("E_INTERNAL", errorCode(reply))
        assertFalse(requireNotNull(reply).contains("SQLITE"))
        assertFalse(reply.contains("/data"))
    }

    @Test
    fun `cancellation is not swallowed into an error reply`() {
        store.failure = CancellationException("scope closed")

        assertThrows(CancellationException::class.java) { call("storage.get", """{"key":"a"}""") }
    }

    @Test
    fun `malformed messages are dropped or answered with an error, never executed`() {
        val dropped =
            listOf(
                "",
                "not json",
                "[]",
                "\"x\"",
                "{}",
                """{"v":1}""",
                """{"v":1,"id":7,"m":"storage.get"}""",
                """{"v":1,"id":"","m":"x"}""",
            )
        dropped.forEach { assertNull(runBlocking { host.handle(ORIGIN, it) }, it) }

        assertEquals("E_INVALID_ARGUMENT", errorCode(runBlocking { host.handle(ORIGIN, """{"v":2,"id":"a","m":"storage.keys"}""") }))
        assertEquals("E_INVALID_ARGUMENT", errorCode(runBlocking { host.handle(ORIGIN, """{"v":"1","id":"a","m":"storage.keys"}""") }))
        assertEquals("E_INVALID_ARGUMENT", errorCode(runBlocking { host.handle(ORIGIN, """{"v":1,"id":"a"}""") }))
        assertEquals("E_INVALID_ARGUMENT", errorCode(runBlocking { host.handle(ORIGIN, """{"v":1,"id":"a","m":5}""") }))
    }

    @Test
    fun `an overloaded bridge answers E_RATE_LIMITED to the right request`() {
        val reply = host.overloadedReply("""{"v":1,"id":"busy-1","m":"storage.get","p":{"key":"a"}}""")

        assertEquals("E_RATE_LIMITED", errorCode(reply))
        assertEquals("busy-1", parse(reply).getValue("id").jsonPrimitive.content)
        assertNull(host.overloadedReply("garbage"))
    }

    @Test
    fun `error replies only ever carry the id as a string`() {
        val reply = host.rejectedReply("""{"v":1,"id":"a\"b","m":"x"}""", "too large")

        assertNull(reply)
        assertEquals(JsonPrimitive("ok-1"), parse(host.rejectedReply("""{"id": "ok-1"}""", "too large")).getValue("id"))
    }
}
