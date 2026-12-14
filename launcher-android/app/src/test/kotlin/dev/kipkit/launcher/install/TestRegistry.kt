package dev.kipkit.launcher.install

import dev.kipkit.launcher.runtime.AppKeyValueStore
import dev.kipkit.launcher.storage.AppDeclaration
import dev.kipkit.launcher.storage.AppInstall
import dev.kipkit.launcher.storage.AppStore
import dev.kipkit.launcher.storage.StoredApp
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okio.Buffer
import java.io.File
import java.net.InetAddress
import java.util.concurrent.TimeUnit

const val APP_CODE = "K7Q2XM"
private const val SLOW_BYTES_PER_PERIOD = 128L
private const val SLOW_PERIOD_MILLIS = 100L

/** Serves registry files from memory on 127.0.0.1, as `kipkit serve` would. */
class TestRegistry : AutoCloseable {
    private val files = mutableMapOf<String, ByteArray>()
    private val slowPaths = mutableSetOf<String>()
    private val server = MockWebServer()

    // Built from the port, not url("/"): on Linux MockWebServer names 127.0.0.1 "localhost", which the client refuses.
    val base: String get() = "http://127.0.0.1:${server.port}"

    init {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val body = files[request.url.encodedPath.removePrefix("/")]
                    return if (body == null) {
                        MockResponse.Builder().code(404).build()
                    } else {
                        val response = MockResponse.Builder().code(200).body(Buffer().write(body))
                        if (request.url.encodedPath.removePrefix("/") in slowPaths) {
                            response.throttleBody(SLOW_BYTES_PER_PERIOD, SLOW_PERIOD_MILLIS, TimeUnit.MILLISECONDS)
                        }
                        response.build()
                    }
                }
            }
        server.start(InetAddress.getByName("127.0.0.1"), 0)
        files["kipkit-registry.json"] = """{"protocol":1,"name":"Test registry","mode":"static"}""".toByteArray()
    }

    fun publish(
        app: TestApp,
        announcedKey: String = app.key.publicKey,
        packageBytes: ByteArray = app.packageBytes,
        metadata: String = app.metadataJson(APP_CODE, announcedKey),
        isPackageSlow: Boolean = false,
    ) {
        if (isPackageSlow) slowPaths += app.packagePath
        files["apps/$APP_CODE.json"] = metadata.toByteArray()
        files["apps/$APP_CODE/icon.png"] = fixtureIcon()
        files[app.packagePath] = packageBytes
    }

    /** Serves every file under [root] at its relative path (the shared registry fixtures). */
    fun publishDirectory(root: File) {
        root.walkTopDown().filter { it.isFile }.forEach { files[it.relativeTo(root).invariantSeparatorsPath] = it.readBytes() }
    }

    override fun close() = server.close()
}

class FakeSettings(
    var defaultRegistry: String? = null,
    var developerMode: Boolean = true,
) : InstallSettings {
    override suspend fun defaultRegistry(): String? = defaultRegistry

    override fun isDeveloperMode(): Boolean = developerMode
}

class FakeAppStore : AppStore {
    val rows = mutableMapOf<String, AppInstall>()
    var failOnSave = false
    var schedulesCleared = mutableListOf<String>()

    override suspend fun find(appId: String): StoredApp? = rows[appId]?.app

    override suspend fun declaration(appId: String): AppDeclaration? =
        rows[appId]?.let { row -> AppDeclaration(row.permissions.toSet(), row.networkRules.map { it.pattern }.toSet()) }

    override suspend fun save(install: AppInstall) {
        check(!failOnSave) { "database is full" }
        rows[install.app.id] = install
    }

    override suspend fun remove(appId: String) {
        rows.remove(appId)
    }

    /** App id to the icon file it pointed at, read while the app directory still existed. */
    val library = mutableMapOf<String, String?>()

    override suspend fun keepInLibrary(
        app: StoredApp,
        icon: File,
    ) {
        library[app.id] = icon.takeIf { it.isFile }?.readText()
    }

    override suspend fun clearSchedules(appId: String) {
        schedulesCleared += appId
    }
}

class FakeKeyValueStore : AppKeyValueStore {
    val cleared = mutableListOf<String>()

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

    override suspend fun clear(appId: String) {
        cleared += appId
    }
}
