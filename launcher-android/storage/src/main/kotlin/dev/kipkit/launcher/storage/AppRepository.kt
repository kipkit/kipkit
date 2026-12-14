package dev.kipkit.launcher.storage

import dev.kipkit.launcher.runtime.InstalledApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

public enum class AppSource {
    REGISTRY,
    FILE,
}

/** A row of `apps`. */
public data class StoredApp(
    val id: String,
    val label: String,
    val name: String,
    val version: String,
    val registryBase: String?,
    val code: String?,
    val pinnedKey: String,
    val entry: String,
    val icon: String,
    val installedAt: Long,
    val updatedAt: Long,
    val source: AppSource,
    val autoUpdate: Boolean,
)

/** One `network_rules` row: [lan] marks the patterns that come from `network.lan`. */
public data class NetworkRule(
    val pattern: String,
    val lan: Boolean,
)

/** What an installed app declared: every permission with a grant row (granted or revoked) and its network patterns. */
public data class AppDeclaration(
    val permissions: Set<String>,
    val networkPatterns: Set<String>,
)

public data class RegistryRecord(
    val base: String,
    val name: String,
)

/** Everything one install writes. [permissions] are the declared ones; they start granted. */
public data class AppInstall(
    val app: StoredApp,
    val permissions: List<String>,
    val networkRules: List<NetworkRule>,
    val registry: RegistryRecord?,
)

private fun AppEntity.toStored(): StoredApp =
    StoredApp(
        id,
        label,
        name,
        version,
        registryBase,
        code,
        pinnedKey,
        entry,
        icon,
        installedAt,
        updatedAt,
        AppSource.valueOf(source),
        autoUpdate,
    )

private fun StoredApp.toEntity(): AppEntity =
    AppEntity(
        id,
        label,
        name,
        version,
        registryBase,
        code,
        pinnedKey,
        entry,
        icon,
        installedAt,
        updatedAt,
        source.name,
        autoUpdate,
    )

/** What the install and uninstall flows need from the database. */
public interface AppStore {
    public suspend fun find(appId: String): StoredApp?

    /** `null` when [appId] is not installed. */
    public suspend fun declaration(appId: String): AppDeclaration?

    /** Writes the app, its grants, network rules and registry in one transaction. */
    public suspend fun save(install: AppInstall)

    /** Removes the app rows; grants, network rules, key-value and schedules go with them (foreign keys). */
    public suspend fun remove(appId: String)

    /** Schedule rows. Secrets join them when they exist. Key-value has its own store. */
    public suspend fun clearSchedules(appId: String)
}

/** Installed apps, their permissions and network rules. [appsDirectory] is `filesDir/apps`. */
public class AppRepository internal constructor(
    private val dao: AppDao,
    public val appsDirectory: File,
) : AppStore {
    public fun observeAll(): Flow<List<StoredApp>> = dao.observeAll().map { rows -> rows.map(AppEntity::toStored) }

    public suspend fun all(): List<StoredApp> = dao.all().map(AppEntity::toStored)

    override suspend fun find(appId: String): StoredApp? = dao.find(appId)?.toStored()

    override suspend fun declaration(appId: String): AppDeclaration? {
        if (dao.find(appId) == null) return null
        return AppDeclaration(dao.grants(appId).map { it.permission }.toSet(), dao.networkPatterns(appId).toSet())
    }

    public fun directoryOf(app: StoredApp): File = File(appsDirectory, "${app.label}/${app.version}")

    override suspend fun save(install: AppInstall) {
        val id = install.app.id
        dao.save(
            app = install.app.toEntity(),
            declaredPermissions = install.permissions,
            networkRules = install.networkRules.map { NetworkRuleEntity(id, it.pattern, it.lan) },
            registry = install.registry?.let { RegistryEntity(it.base, it.name, isDefault = false, addedAt = install.app.updatedAt) },
        )
    }

    override suspend fun remove(appId: String): Unit = dao.deleteApp(appId)

    override suspend fun clearSchedules(appId: String): Unit = dao.deleteSchedules(appId)

    public suspend fun installedApp(appId: String): InstalledApp? {
        val stored = dao.find(appId) ?: return null
        return InstalledApp(
            id = stored.id,
            label = stored.label,
            name = stored.name,
            version = stored.version,
            directory = File(appsDirectory, "${stored.label}/${stored.version}"),
            entry = stored.entry,
            grantedPermissions = dao.grantedPermissions(appId).toSet(),
            networkHosts = dao.networkPatterns(appId),
        )
    }
}
