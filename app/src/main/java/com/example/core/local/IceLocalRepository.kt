package com.example.core.local

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class IceLocalRepository(private val dao: IceLocalDao) {
    constructor(context: Context) : this(IceLocalDatabase.getInstance(context).dao())

    companion object {
        private val USERNAME_REGEX = Regex("^[a-zA-Z0-9_]{3,16}$")

        fun isValidOfflineUsername(raw: String): Boolean = USERNAME_REGEX.matches(raw.trim())

        fun offlineUuidFor(username: String): String {
            return UUID.nameUUIDFromBytes("OfflinePlayer:${username.trim()}".toByteArray(Charsets.UTF_8)).toString()
        }
    }

    fun observeUserProfile(): Flow<UserProfile> = dao.observeUserPrefs().map { prefs ->
        if (prefs == null) UserProfile()
        else UserProfile(
            activeAccountId = prefs.activeAccountId,
            displayName = prefs.displayName,
            activeInstanceId = prefs.activeInstanceId,
            activePerformanceProfile = prefs.activePerformanceProfile,
            preferredGraphicsBackend = prefs.preferredGraphicsBackend
        )
    }

    fun observeOfflineAccounts(): Flow<List<LauncherAccount>> = dao.observeOfflineAccounts().map { list ->
        list.map {
            LauncherAccount(
                id = it.id,
                username = it.username,
                uuid = it.uuid,
                type = AccountType.OFFLINE,
                lastUsedAt = it.lastUsedAt
            )
        }
    }

    fun observeInstances(): Flow<List<GameInstance>> = dao.observeInstances().map { list ->
        list.map {
            GameInstance(
                id = it.id,
                name = it.name,
                minecraftVersion = it.minecraftVersion,
                modLoader = it.modLoader,
                loaderVersion = it.loaderVersion,
                javaVersion = it.javaVersion,
                graphicsBackend = it.graphicsBackend,
                graphicsProfile = it.graphicsProfile,
                allocatedRamMb = it.allocatedRamMb,
                resolutionScalePercent = it.resolutionScalePercent,
                jvmArgs = it.jvmArgs,
                controlLayoutId = it.controlLayoutId,
                installed = it.installed,
                lastPlayedAt = it.lastPlayedAt
            )
        }
    }

    fun observeControlLayouts(): Flow<List<ControlLayout>> = dao.observeControlLayouts().map { list ->
        list.map {
            ControlLayout(
                id = it.id,
                name = it.name,
                presetType = it.presetType,
                leftHanded = it.leftHanded,
                joystickMode = it.joystickMode,
                cameraSensitivity = it.cameraSensitivity,
                mouseSensitivity = it.mouseSensitivity,
                touchAcceleration = it.touchAcceleration,
                globalOpacity = it.globalOpacity,
                buttonsJson = it.buttonsJson
            )
        }
    }

    fun observeServers(): Flow<List<SavedServer>> = dao.observeServers().map { list ->
        list.map {
            SavedServer(
                id = it.id,
                name = it.name,
                address = it.address,
                port = it.port,
                groupName = it.groupName,
                favorite = it.favorite,
                lastJoinedAt = it.lastJoinedAt
            )
        }
    }

    fun observeSkins(): Flow<List<SavedSkin>> = dao.observeSkins().map { list ->
        list.map {
            SavedSkin(
                id = it.id,
                name = it.name,
                modelType = it.modelType,
                localFileName = it.localFileName,
                activeOnProfile = it.activeOnProfile
            )
        }
    }

    fun observeDiagnostics(): Flow<List<CrashDiagnosticRecord>> = dao.observeDiagnostics().map { list ->
        list.map {
            CrashDiagnosticRecord(
                id = it.id,
                instanceName = it.instanceName,
                minecraftVersion = it.minecraftVersion,
                javaVersion = it.javaVersion,
                graphicsBackend = it.graphicsBackend,
                category = it.category,
                summary = it.summary,
                recommendation = it.recommendation,
                aiModelUsed = it.aiModelUsed,
                createdAtMs = it.createdAtMs
            )
        }
    }

    suspend fun ensureDefaults(defaultBackend: String, defaultProfile: String) {
        val current = dao.getUserPrefsOnce()
        if (current == null) {
            dao.upsertUserPrefs(
                UserPrefsEntity(
                    id = 1,
                    activePerformanceProfile = defaultProfile,
                    preferredGraphicsBackend = defaultBackend
                )
            )
        }
    }

    suspend fun setActiveAccount(accountId: String?, displayName: String) {
        val current = dao.getUserPrefsOnce() ?: UserPrefsEntity()
        dao.upsertUserPrefs(
            current.copy(
                activeAccountId = accountId,
                displayName = displayName.ifBlank { "Player" }
            )
        )
    }

    suspend fun saveOfflineAccount(rawUsername: String): Result<LauncherAccount> {
        return try {
            val clean = rawUsername.trim()
            require(isValidOfflineUsername(clean)) {
                "Username must be 3–16 characters (letters, numbers, or underscore)."
            }
            val uuid = offlineUuidFor(clean)
            val id = "offline_$uuid"
            val now = System.currentTimeMillis()
            dao.upsertOfflineAccount(
                OfflineAccountEntity(
                    id = id,
                    username = clean,
                    uuid = uuid,
                    lastUsedAt = now
                )
            )
            setActiveAccount(id, clean)
            Result.success(
                LauncherAccount(
                    id = id,
                    username = clean,
                    uuid = uuid,
                    type = AccountType.OFFLINE,
                    lastUsedAt = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteOfflineAccount(id: String) {
        dao.deleteOfflineAccount(id)
        val prefs = dao.getUserPrefsOnce()
        if (prefs?.activeAccountId == id) {
            dao.upsertUserPrefs(prefs.copy(activeAccountId = null))
        }
    }

    suspend fun updatePreferences(
        activeInstanceId: String? = null,
        performanceProfile: String? = null,
        graphicsBackend: String? = null
    ): Result<Unit> {
        return try {
            val current = dao.getUserPrefsOnce() ?: UserPrefsEntity()
            dao.upsertUserPrefs(
                current.copy(
                    activeInstanceId = activeInstanceId ?: current.activeInstanceId,
                    activePerformanceProfile = performanceProfile ?: current.activePerformanceProfile,
                    preferredGraphicsBackend = graphicsBackend ?: current.preferredGraphicsBackend
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveGameInstance(instance: GameInstance): Result<String> {
        return try {
            val id = instance.id.ifBlank { UUID.randomUUID().toString() }
            dao.upsertInstance(
                GameInstanceEntity(
                    id = id,
                    name = instance.name.trim().ifBlank { "Minecraft ${instance.minecraftVersion}" }.take(64),
                    minecraftVersion = instance.minecraftVersion.trim().ifBlank { "1.21.4" }.take(32),
                    modLoader = instance.modLoader,
                    loaderVersion = instance.loaderVersion.take(40),
                    javaVersion = instance.javaVersion,
                    graphicsBackend = instance.graphicsBackend,
                    graphicsProfile = instance.graphicsProfile,
                    allocatedRamMb = instance.allocatedRamMb.coerceIn(512L, 16384L),
                    resolutionScalePercent = instance.resolutionScalePercent.coerceIn(50L, 100L),
                    jvmArgs = instance.jvmArgs.take(512),
                    controlLayoutId = instance.controlLayoutId.take(128),
                    installed = instance.installed,
                    lastPlayedAt = instance.lastPlayedAt.coerceAtLeast(0L),
                    updatedAt = System.currentTimeMillis()
                )
            )
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteInstance(id: String): Result<Unit> = runCatchingResult { dao.deleteInstance(id) }

    suspend fun saveControlLayout(layout: ControlLayout): Result<String> {
        return try {
            val id = layout.id.ifBlank { UUID.randomUUID().toString() }
            dao.upsertControlLayout(
                ControlLayoutEntity(
                    id = id,
                    name = layout.name.trim().ifBlank { "Custom Layout" }.take(48),
                    presetType = layout.presetType,
                    leftHanded = layout.leftHanded,
                    joystickMode = layout.joystickMode,
                    cameraSensitivity = layout.cameraSensitivity.coerceIn(0.1, 5.0),
                    mouseSensitivity = layout.mouseSensitivity.coerceIn(0.1, 5.0),
                    touchAcceleration = layout.touchAcceleration,
                    globalOpacity = layout.globalOpacity.coerceIn(0.1, 1.0),
                    buttonsJson = layout.buttonsJson.take(32768),
                    updatedAt = System.currentTimeMillis()
                )
            )
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteControlLayout(id: String): Result<Unit> = runCatchingResult { dao.deleteControlLayout(id) }

    suspend fun saveServer(server: SavedServer): Result<String> {
        return try {
            val id = server.id.ifBlank { UUID.randomUUID().toString() }
            dao.upsertServer(
                SavedServerEntity(
                    id = id,
                    name = server.name.trim().ifBlank { "Minecraft Server" }.take(64),
                    address = server.address.trim().ifBlank { "localhost" }.take(128),
                    port = server.port.coerceIn(1L, 65535L),
                    groupName = server.groupName.trim().take(40),
                    favorite = server.favorite,
                    lastJoinedAt = server.lastJoinedAt.coerceAtLeast(0L)
                )
            )
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteServer(id: String): Result<Unit> = runCatchingResult { dao.deleteServer(id) }

    suspend fun saveSkin(skin: SavedSkin): Result<String> {
        return try {
            val id = skin.id.ifBlank { UUID.randomUUID().toString() }
            dao.upsertSkin(
                SavedSkinEntity(
                    id = id,
                    name = skin.name.trim().ifBlank { "Custom Skin" }.take(48),
                    modelType = if (skin.modelType == "SLIM") "SLIM" else "CLASSIC",
                    localFileName = skin.localFileName.trim().ifBlank { "skin_${System.currentTimeMillis()}.png" },
                    activeOnProfile = skin.activeOnProfile,
                    updatedAt = System.currentTimeMillis()
                )
            )
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteSkin(id: String): Result<Unit> = runCatchingResult { dao.deleteSkin(id) }

    suspend fun saveDiagnostic(record: CrashDiagnosticRecord): Result<String> {
        return try {
            val id = record.id.ifBlank { UUID.randomUUID().toString() }
            dao.upsertDiagnostic(
                CrashDiagnosticEntity(
                    id = id,
                    instanceName = record.instanceName.trim().ifBlank { "ICE Instance" }.take(64),
                    minecraftVersion = record.minecraftVersion.trim().ifBlank { "1.21.4" }.take(32),
                    javaVersion = record.javaVersion,
                    graphicsBackend = record.graphicsBackend,
                    category = record.category,
                    summary = record.summary.take(2000),
                    recommendation = record.recommendation.take(4000),
                    aiModelUsed = record.aiModelUsed.take(64),
                    createdAtMs = record.createdAtMs
                )
            )
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private inline fun runCatchingResult(block: () -> Unit): Result<Unit> {
        return try {
            block()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
