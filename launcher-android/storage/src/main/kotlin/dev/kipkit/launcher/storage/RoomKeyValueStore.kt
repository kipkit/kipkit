package dev.kipkit.launcher.storage

import dev.kipkit.launcher.runtime.AppKeyValueStore

internal class RoomKeyValueStore(
    private val dao: KvDao,
) : AppKeyValueStore {
    override suspend fun get(
        appId: String,
        key: String,
    ): String? = dao.get(appId, key)

    override suspend fun set(
        appId: String,
        key: String,
        jsonValue: String,
    ) = dao.put(appId, key, jsonValue)

    override suspend fun delete(
        appId: String,
        key: String,
    ) = dao.delete(appId, key)

    override suspend fun keys(
        appId: String,
        prefix: String,
    ): List<String> = dao.keys(appId).filter { it.startsWith(prefix) }

    override suspend fun clear(appId: String) = dao.clear(appId)
}
