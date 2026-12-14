package dev.kipkit.launcher.scheduler

/** docs/specs/sdk-api.md#background-tasks: what one run of a task may use. Tests shrink the time. */
public data class TaskLimits(
    val wallTimeMillis: Long = 30_000,
    val memoryBytes: Long = 32L * 1024 * 1024,
    val maxResponseBytes: Long = 5L * 1024 * 1024,
    val fetchTimeoutMillis: Long = 15_000,
    val maxFetchesPerRun: Int = 20,
    val maxRedirects: Int = 3,
    val maxRequestBodyBytes: Int = 256 * 1024,
)
