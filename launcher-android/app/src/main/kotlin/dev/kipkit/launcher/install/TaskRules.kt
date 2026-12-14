package dev.kipkit.launcher.install

import dev.kipkit.launcher.corepackage.Manifest
import dev.kipkit.launcher.storage.TaskRule

/** `tasks` rows of a manifest. Only apps that hold `background` run them, which the worker re-checks on every run. */
fun tasksOf(manifest: Manifest): List<TaskRule> = manifest.tasks.map { TaskRule(it.id, it.script, it.every, it.at, it.requiresNetwork) }
