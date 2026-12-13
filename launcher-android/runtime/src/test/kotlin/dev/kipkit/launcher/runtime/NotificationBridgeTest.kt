package dev.kipkit.launcher.runtime

import dev.kipkit.launcher.runtime.auth.AuthRequest
import dev.kipkit.launcher.runtime.auth.AuthResult
import dev.kipkit.launcher.runtime.notify.DeviceTime
import dev.kipkit.launcher.runtime.notify.FakeNotifications
import dev.kipkit.launcher.runtime.notify.MAX_NOTIFICATIONS_PER_HOUR
import dev.kipkit.launcher.runtime.notify.MAX_SCHEDULES_PER_APP
import dev.kipkit.launcher.runtime.notify.NOW_MILLIS
import dev.kipkit.launcher.runtime.notify.NotificationPort
import dev.kipkit.launcher.runtime.notify.Repeat
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.ZoneId

private const val ORIGIN = "https://aabcdefghijklmnopqrstuvwxy.kipkit.invalid"
private const val HOUR = 60L * 60 * 1000

private class NoKeyValue : AppKeyValueStore {
    override suspend fun get(
        appId: String,
        key: String,
    ): String? = null

    override suspend fun set(
        appId: String,
        key: String,
        jsonValue: String,
    ) = Unit

    override suspend fun delete(
        appId: String,
        key: String,
    ) = Unit

    override suspend fun keys(
        appId: String,
        prefix: String,
    ): List<String> = emptyList()

    override suspend fun clear(appId: String) = Unit
}

private object NoSignIn : SignInPort {
    override val isAppInForeground: Boolean = true

    override suspend fun open(request: AuthRequest): AuthResult = error("not used")
}

class NotificationBridgeTest {
    private val backend = FakeNotifications()
    private var granted: Set<String>? = setOf("notifications")
    private var prompts = 0
    private val time = DeviceTime({ NOW_MILLIS }, { ZoneId.of("Europe/Madrid") })
    private val host =
        BridgeHost(ORIGIN, "app.one", NoKeyValue(), NoSignIn, NotificationPort(backend, time) { prompts++ }) { granted }

    private fun call(
        method: String,
        params: String? = null,
    ): JsonObject {
        val parameters = if (params == null) "" else ""","p":$params"""
        val reply = runBlocking { host.handle(ORIGIN, """{"v":1,"id":"c1","m":"$method"$parameters}""") }
        return Json.parseToJsonElement(requireNotNull(reply)).jsonObject
    }

    private fun errorCode(reply: JsonObject): String =
        reply
            .getValue("e")
            .jsonObject
            .getValue("code")
            .jsonPrimitive.content

    private fun isOk(reply: JsonObject): Boolean = reply.getValue("ok").jsonPrimitive.boolean

    @Test
    fun `notify shows the notification and answers without a result`() {
        val reply = call("notify", """{"title":"Hi","body":"There","tag":"greeting"}""")

        assertTrue(isOk(reply))
        assertFalse(reply.containsKey("r"))
        val shown = backend.shown.single()
        assertEquals(listOf("app.one", "Hi", "There", "greeting"), listOf(shown.appId, shown.title, shown.body, shown.tag))
    }

    @Test
    fun `SEC-RT-14 notify, schedule, cancel and scheduled need the notifications permission`() {
        granted = setOf("storage")

        listOf(
            "notify" to """{"title":"hi"}""",
            "schedule" to """{"id":"a","at":$NOW_MILLIS,"title":"t"}""",
            "cancel" to """{"id":"a"}""",
            "scheduled" to null,
        ).forEach { (method, params) -> assertEquals("E_PERMISSION_DENIED", errorCode(call(method, params)), method) }
        assertTrue(backend.shown.isEmpty())
        assertTrue(backend.stored.isEmpty())
    }

    @Test
    fun `SEC-RT-13 revoking notifications stops notify at once`() {
        assertTrue(isOk(call("notify", """{"title":"hi"}""")))

        granted = emptySet()
        assertEquals("E_PERMISSION_DENIED", errorCode(call("notify", """{"title":"hi"}""")))
        assertEquals(1, backend.shown.size)
    }

    @Test
    fun `SEC-RT-16 invalid parameters never reach the launcher`() {
        assertEquals("E_INVALID_ARGUMENT", errorCode(call("notify", """{"body":"no title"}""")))
        assertEquals("E_INVALID_ARGUMENT", errorCode(call("schedule", """{"id":"BAD","at":$NOW_MILLIS,"title":"t"}""")))
        assertEquals("E_INVALID_ARGUMENT", errorCode(call("schedule", """{"id":"a","at":${NOW_MILLIS - 3_600_000},"title":"t"}""")))
        assertEquals("E_INVALID_ARGUMENT", errorCode(call("cancel", """{"id":""}""")))
        assertTrue(backend.shown.isEmpty())
        assertTrue(backend.stored.isEmpty())
    }

    @Test
    fun `with the system permission off notify and schedule are denied and the prompt is shown once`() {
        backend.isEnabled = false
        backend.isPromptDue = true

        val first = call("notify", """{"title":"hi"}""")
        val second = call("schedule", """{"id":"a","at":$NOW_MILLIS,"title":"t"}""")

        assertEquals("E_PERMISSION_DENIED", errorCode(first))
        assertEquals("E_PERMISSION_DENIED", errorCode(second))
        assertEquals(1, prompts)
        assertTrue(backend.shown.isEmpty())
        assertTrue(backend.stored.isEmpty())
    }

    @Test
    fun `SEC-BG-04 the 21st notify in an hour answers E_RATE_LIMITED and shows nothing`() {
        repeat(MAX_NOTIFICATIONS_PER_HOUR) { assertTrue(isOk(call("notify", """{"title":"n$it"}"""))) }

        assertEquals("E_RATE_LIMITED", errorCode(call("notify", """{"title":"one too many"}""")))
        assertEquals(MAX_NOTIFICATIONS_PER_HOUR, backend.shown.size)

        backend.now += HOUR
        assertTrue(isOk(call("notify", """{"title":"later"}""")))
    }

    @Test
    fun `schedule stores the request and reports whether it is exact`() {
        val reply = call("schedule", """{"id":"workout","at":${NOW_MILLIS + HOUR},"title":"Workout","repeat":"daily"}""")

        assertFalse(
            reply
                .getValue("r")
                .jsonObject
                .getValue("exact")
                .jsonPrimitive.boolean,
        )
        val stored = backend.stored.getValue("app.one" to "workout")
        assertEquals(NOW_MILLIS + HOUR, stored.atMillis)
        assertEquals(Repeat.Daily, stored.repeat)
    }

    @Test
    fun `scheduled reports id, next time, repeat, title and body`() {
        call("schedule", """{"id":"a","at":${NOW_MILLIS + HOUR},"title":"Tryout","body":"vs Team X","repeat":"weekly"}""")
        call("schedule", """{"id":"b","at":${NOW_MILLIS + HOUR},"title":"Solo"}""")

        val items = call("scheduled", null).getValue("r").jsonArray.map { it.jsonObject }

        assertEquals("""{"id":"a","at":${NOW_MILLIS + HOUR},"repeat":"weekly","title":"Tryout","body":"vs Team X"}""", items[0].toString())
        assertEquals("""{"id":"b","at":${NOW_MILLIS + HOUR},"title":"Solo"}""", items[1].toString())
    }

    @Test
    fun `exact is allowed only with notifications exact granted and the system allowing it`() {
        backend.canExact = true
        val inexact = call("schedule", """{"id":"a","at":${NOW_MILLIS + HOUR},"title":"t"}""")
        granted = setOf("notifications", "notifications.exact")
        val exact = call("schedule", """{"id":"b","at":${NOW_MILLIS + HOUR},"title":"t"}""")

        assertFalse(
            inexact
                .getValue("r")
                .jsonObject
                .getValue("exact")
                .jsonPrimitive.boolean,
        )
        assertTrue(
            exact
                .getValue("r")
                .jsonObject
                .getValue("exact")
                .jsonPrimitive.boolean,
        )
        assertEquals(listOf(false, true), backend.exactAllowed)
    }

    @Test
    fun `SEC-STO-02 the 65th schedule answers E_QUOTA_EXCEEDED but replacing an id still works`() {
        repeat(MAX_SCHEDULES_PER_APP) { assertTrue(isOk(call("schedule", """{"id":"s$it","at":${NOW_MILLIS + HOUR},"title":"t"}"""))) }

        assertEquals("E_QUOTA_EXCEEDED", errorCode(call("schedule", """{"id":"extra","at":${NOW_MILLIS + HOUR},"title":"t"}""")))
        assertTrue(isOk(call("schedule", """{"id":"s0","at":${NOW_MILLIS + 2 * HOUR},"title":"changed"}""")))
        assertEquals(MAX_SCHEDULES_PER_APP, backend.stored.size)
        assertEquals(NOW_MILLIS + 2 * HOUR, backend.stored.getValue("app.one" to "s0").atMillis)
    }

    @Test
    fun `cancel removes the schedule and scheduled lists what is left`() {
        call("schedule", """{"id":"a","at":${NOW_MILLIS + HOUR},"title":"t"}""")
        call("schedule", """{"id":"b","at":${NOW_MILLIS + 2 * HOUR},"title":"t","repeat":"weekly"}""")
        call("cancel", """{"id":"a"}""")

        val items = call("scheduled").getValue("r").jsonArray

        assertEquals(1, items.size)
        val item = items.single().jsonObject
        assertEquals("b", item.getValue("id").jsonPrimitive.content)
        assertEquals((NOW_MILLIS + 2 * HOUR).toString(), item.getValue("at").jsonPrimitive.content)
        assertEquals("weekly", item.getValue("repeat").jsonPrimitive.content)
    }

    @Test
    fun `a one-off schedule is listed without a repeat`() {
        call("schedule", """{"id":"a","at":${NOW_MILLIS + HOUR},"title":"t"}""")

        assertFalse(
            call("scheduled")
                .getValue("r")
                .jsonArray
                .single()
                .jsonObject
                .containsKey("repeat"),
        )
    }
}
