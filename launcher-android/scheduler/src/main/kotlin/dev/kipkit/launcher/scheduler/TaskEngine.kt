package dev.kipkit.launcher.scheduler

import com.dokar.quickjs.ModuleContent
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.QuickJsException
import com.dokar.quickjs.QuickJsInterruptedException
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.moduleLoader
import dev.kipkit.launcher.runtime.HostAllowList
import dev.kipkit.launcher.runtime.TaskHostCalls
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient

/** What one run of a task needs: its source and the facts `ctx` carries. */
public class TaskJob(
    public val taskId: String,
    public val script: String,
    public val nowMillis: Long,
    public val lastRunMillis: Long?,
)

public sealed interface TaskOutcome {
    public data object Success : TaskOutcome

    /** The run counts as a failure (docs/specs/sdk-api.md#background-tasks: 5 in a row disable the task). */
    public data class Failed(
        val reason: String,
    ) : TaskOutcome
}

private const val SCRIPT_MODULE = "task.js"
private const val MAX_REASON_CHARS = 200

// Everything a task can reach is `ctx`; there is no DOM, no `window`, no timers and no import of other files.
private val ENTRY =
    """
    import run from "$SCRIPT_MODULE";
    const call = globalThis.__kipkitCall;
    delete globalThis.__kipkitCall;
    class HostError extends Error {
      constructor(code, message) { super(message); this.name = "HostError"; this.code = code; }
    }
    async function invoke(method, params) {
      const reply = JSON.parse(await call(method, JSON.stringify(params ?? {})));
      if (!reply.ok) throw new HostError(reply.code, reply.message);
      return reply.value;
    }
    const job = JSON.parse(globalThis.__kipkitJob);
    delete globalThis.__kipkitJob;
    const ctx = Object.freeze({
      taskId: job.taskId,
      now: job.now,
      lastRun: job.lastRun ?? undefined,
      storage: Object.freeze({
        get: async (key) => (await invoke("storage.get", { key })) ?? undefined,
        set: (key, value) => invoke("storage.set", { key, value }),
        delete: (key) => invoke("storage.delete", { key }),
        keys: (prefix) => invoke("storage.keys", prefix === undefined ? {} : { prefix }),
      }),
      notify: (notification) => invoke("notify", notification),
      fetch: async (url, init) => {
        const r = await invoke("fetch", { url: String(url), ...(init ?? {}) });
        return Object.freeze({
          ok: r.status >= 200 && r.status < 300,
          status: r.status,
          headers: Object.freeze(r.headers),
          text: async () => r.body,
          json: async () => JSON.parse(r.body),
        });
      },
    });
    await run(ctx);
    """.trimIndent()

/**
 * Runs a task script in a fresh QuickJS context with a time limit (SEC-BG-02) and a memory limit, and the `ctx` of
 * docs/specs/sdk-api.md#background-tasks. The only way out of the sandbox is [TaskHostCalls] and [TaskFetch].
 */
public class TaskEngine(
    private val client: OkHttpClient,
    private val limits: TaskLimits = TaskLimits(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    /** [networkPatterns] are the app's stored `network_rules` patterns: `ctx.fetch` reaches nothing else. */
    public suspend fun run(
        job: TaskJob,
        calls: TaskHostCalls,
        networkPatterns: List<String>,
    ): TaskOutcome {
        val fetch = TaskFetch(client, HostAllowList(networkPatterns), limits)
        val loader =
            moduleLoader {
                normalize { _, requested -> requested }
                load { name -> if (name == SCRIPT_MODULE) ModuleContent.Source(job.script) else null }
            }
        val quickJs = QuickJs.create(dispatcher, loader)
        return try {
            quickJs.memoryLimit = limits.memoryBytes
            quickJs.evaluationTimeoutMillis = limits.wallTimeMillis
            quickJs.asyncFunction("__kipkitCall") { args -> dispatch(args[0] as String, args[1] as String, calls, fetch) }
            quickJs.evaluate<Any?>("globalThis.__kipkitJob = ${JsonPrimitive(jobJson(job))}", "job", false)
            withTimeout(limits.wallTimeMillis + BACKSTOP_MILLIS) { quickJs.evaluate<Any?>(ENTRY, "kipkit-task", true) }
            TaskOutcome.Success
        } catch (_: TimeoutCancellationException) {
            TaskOutcome.Failed("timed out")
        } catch (_: QuickJsInterruptedException) {
            TaskOutcome.Failed("timed out")
        } catch (error: QuickJsException) {
            TaskOutcome.Failed(
                error.message
                    .orEmpty()
                    .take(MAX_REASON_CHARS)
                    .ifEmpty { "script error" },
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } finally {
            quickJs.close()
        }
    }

    private fun jobJson(job: TaskJob): String =
        buildJsonObject {
            put("taskId", job.taskId)
            put("now", job.nowMillis)
            job.lastRunMillis?.let { put("lastRun", it) }
        }.toString()

    private suspend fun dispatch(
        method: String,
        paramsJson: String,
        calls: TaskHostCalls,
        fetch: TaskFetch,
    ): String =
        if (method == "fetch") {
            fetch.fetch(Json.parseToJsonElement(paramsJson))
        } else {
            envelopeOf(calls.call(method, paramsJson))
        }

    private companion object {
        /** The engine's own timeout interrupts a busy script; this one also covers a script waiting on the host. */
        const val BACKSTOP_MILLIS = 2_000L
    }
}
