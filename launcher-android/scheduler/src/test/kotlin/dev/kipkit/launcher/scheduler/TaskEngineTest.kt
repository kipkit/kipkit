package dev.kipkit.launcher.scheduler

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TaskEngineTest {
    private val store = MemoryStore()
    private val notifications = RecordingNotifications()

    private fun run(
        script: String,
        limits: TaskLimits = TaskLimits(),
        appId: String = "dev.acme.app",
        lastRun: Long? = null,
        permissions: Set<String>? = setOf("background", "notifications"),
    ): TaskOutcome =
        runBlocking { engine(limits).run(job(script, lastRun), callsFor(appId, store, notifications, permissions), emptyList()) }

    private fun failure(outcome: TaskOutcome): String = assertInstanceOf(TaskOutcome.Failed::class.java, outcome).reason

    @Test
    fun `a task reads and writes storage, sees its context and shows a notification`() {
        store.values["dev.acme.app" to "count"] = "2"
        val outcome =
            run(
                """
                export default async function run(ctx) {
                  const count = (await ctx.storage.get("count")) ?? 0;
                  await ctx.storage.set("count", count + 1);
                  await ctx.storage.set("seen", { task: ctx.taskId, now: ctx.now, last: ctx.lastRun ?? null });
                  await ctx.notify({ title: "News", body: "count is " + (count + 1) });
                }
                """.trimIndent(),
                lastRun = 5,
            )

        assertEquals(TaskOutcome.Success, outcome)
        assertEquals("3", store.values["dev.acme.app" to "count"])
        assertEquals("""{"task":"check","now":1700000000000,"last":5}""", store.values["dev.acme.app" to "seen"])
        assertEquals(listOf(Triple("dev.acme.app", "News", "count is 3")), notifications.shown)
    }

    @Test
    fun `an error thrown by the script is a failed run`() {
        assertTrue(failure(run("export default function run() { throw new Error('boom'); }")).contains("boom"))
    }

    @Test
    fun `a script without a default function is a failed run`() {
        failure(run("export const nothing = 1;"))
    }

    @Test
    fun `SEC-BG-02 a task with an infinite loop is stopped at the time limit`() {
        val started = System.nanoTime()

        val outcome = run("export default function run() { while (true) {} }", TaskLimits(wallTimeMillis = 500))

        assertEquals("timed out", failure(outcome))
        assertTrue((System.nanoTime() - started) / 1_000_000 < 10_000)
    }

    @Test
    fun `a task that waits forever on the host is stopped too`() {
        val outcome = run("export default async function run() { await new Promise(() => {}); }", TaskLimits(wallTimeMillis = 500))

        failure(outcome)
    }

    @Test
    fun `a task cannot use more memory than the limit`() {
        val outcome =
            run(
                "export default function run() { const a = []; while (true) a.push(new Array(100000).fill(1)); }",
                TaskLimits(memoryBytes = 8L * 1024 * 1024),
            )

        failure(outcome)
    }

    @Test
    fun `there is no DOM, window, timers or global fetch, and no other module can be imported`() {
        val outcome =
            run(
                """
                export default async function run(ctx) {
                  const names = ["window", "document", "fetch", "setTimeout", "XMLHttpRequest", "localStorage", "require", "process", "__kipkitCall", "__kipkitJob"];
                  await ctx.storage.set("present", names.filter((n) => typeof globalThis[n] !== "undefined"));
                }
                """.trimIndent(),
            )

        assertEquals(TaskOutcome.Success, outcome)
        assertEquals("[]", store.values["dev.acme.app" to "present"])
        failure(run("import other from './other.js'; export default function run() { other(); }"))
    }

    @Test
    fun `SEC-BG-05 a task only sees the storage of its own app`() {
        store.values["dev.other.app" to "secret"] = "\"theirs\""

        val outcome =
            run(
                """
                export default async function run(ctx) {
                  await ctx.storage.set("mine", { found: (await ctx.storage.get("secret")) ?? null, keys: await ctx.storage.keys() });
                }
                """.trimIndent(),
            )

        assertEquals(TaskOutcome.Success, outcome)
        assertEquals("""{"found":null,"keys":[]}""", store.values["dev.acme.app" to "mine"])
        assertEquals("\"theirs\"", store.values["dev.other.app" to "secret"])
    }

    @Test
    fun `host errors carry their code and storage limits apply`() {
        val outcome =
            run(
                """
                export default async function run(ctx) {
                  const codes = [];
                  for (const call of [() => ctx.storage.set("", 1), () => ctx.notify({}), () => ctx.storage.get(5)]) {
                    try { await call(); } catch (e) { codes.push(e.code); }
                  }
                  await ctx.storage.set("codes", codes);
                }
                """.trimIndent(),
            )

        assertEquals(TaskOutcome.Success, outcome)
        assertEquals("""["E_INVALID_ARGUMENT","E_INVALID_ARGUMENT","E_INVALID_ARGUMENT"]""", store.values["dev.acme.app" to "codes"])
    }

    @Test
    fun `SEC-BG-04 more than 20 notifications in an hour are refused`() {
        val outcome =
            run(
                """
                export default async function run(ctx) {
                  let refused = 0;
                  for (let i = 0; i < 25; i++) {
                    try { await ctx.notify({ title: "n" + i }); } catch (e) { if (e.code === "E_RATE_LIMITED") refused++; }
                  }
                  await ctx.storage.set("refused", refused);
                }
                """.trimIndent(),
            )

        assertEquals(TaskOutcome.Success, outcome)
        assertEquals(20, notifications.shown.size)
        assertEquals("5", store.values["dev.acme.app" to "refused"])
    }

    @Test
    fun `a task without the background permission, or of an uninstalled app, can do nothing`() {
        val script = "export default async function run(ctx) { await ctx.storage.set('x', 1); }"

        assertTrue(failure(run(script, permissions = setOf("notifications"))).contains("background"))
        assertTrue(failure(run(script, permissions = null)).contains("not installed"))
        assertTrue(store.values.isEmpty())
    }

    @Test
    fun `notifications need their own permission and never prompt`() {
        val outcome = run("export default async function run(ctx) { await ctx.notify({ title: 'x' }); }", permissions = setOf("background"))

        assertTrue(failure(outcome).contains("notifications"))
        assertTrue(notifications.shown.isEmpty())
    }
}
