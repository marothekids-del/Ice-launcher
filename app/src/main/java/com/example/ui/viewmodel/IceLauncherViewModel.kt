package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ai.IceAiRepository
import com.example.core.local.AccountType
import com.example.core.local.ControlLayout
import com.example.core.local.CrashDiagnosticRecord
import com.example.core.local.GameInstance
import com.example.core.local.IceLocalRepository
import com.example.core.local.LauncherAccount
import com.example.core.local.SavedServer
import com.example.core.local.SavedSkin
import com.example.core.local.UserProfile
import com.example.features.accounts.MicrosoftAuthManager
import com.example.features.accounts.MinecraftAccountSession
import com.example.features.controls.ControlPreset
import com.example.features.controls.TouchControlCodec
import com.example.features.files.InstanceFileManager
import com.example.features.packs.ContentPackManager
import com.example.features.packs.LocalModFile
import com.example.features.packs.LocalPackFile
import com.example.features.packs.ShaderQualityPreset
import com.example.features.servers.ServerPinger
import com.example.features.servers.ServerStatusResult
import com.example.features.skins.LocalCapeStyle
import com.example.features.skins.SkinStorageManager
import com.example.features.worlds.LocalWorldInfo
import com.example.features.worlds.WorldBackupInfo
import com.example.features.worlds.WorldManager
import com.example.icecore.DeviceHardwareSnapshot
import com.example.icecore.DownloadProgress
import com.example.icecore.GraphicsBackend
import com.example.icecore.GraphicsProfile
import com.example.icecore.IceCoreEngine
import com.example.icecore.JavaRuntimeInfo
import com.example.icecore.LaunchPlan
import com.example.icecore.MinecraftVersionEntry
import com.example.icecore.ModLoader
import com.example.icecore.ModrinthProjectHit
import com.example.icecore.ModrinthProjectType
import com.example.icecore.ModrinthVersionInfo
import com.example.icecore.PerformanceProfile
import com.example.icecore.ProcessSessionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface DiagnosticTextState {
    data object Idle : DiagnosticTextState
    data object Loading : DiagnosticTextState
    data class Streaming(val text: String) : DiagnosticTextState
    data class Success(val text: String) : DiagnosticTextState
    data class Error(val message: String) : DiagnosticTextState
}

class IceLauncherViewModel(
    private val repository: IceLocalRepository,
    private val aiRepository: IceAiRepository,
    val iceCore: IceCoreEngine,
    private val msAuth: MicrosoftAuthManager,
    private val serverPinger: ServerPinger,
    val worldManager: WorldManager,
    val fileManager: InstanceFileManager,
    val packManager: ContentPackManager,
    val skinStorage: SkinStorageManager
) : ViewModel() {

    private companion object {
        const val TAG = "IceLauncherVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    private fun <T> Flow<T>.toUiStateFlow(initial: UiState<T> = UiState.Loading): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Local database stream error", error)
                emit(UiState.Error(error.message ?: "Failed to load launcher data"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initial)

    val userProfile: StateFlow<UiState<UserProfile>> =
        repository.observeUserProfile().toUiStateFlow()

    val instances: StateFlow<UiState<List<GameInstance>>> =
        repository.observeInstances().toUiStateFlow()

    val controlLayouts: StateFlow<UiState<List<ControlLayout>>> =
        repository.observeControlLayouts().toUiStateFlow()

    val servers: StateFlow<UiState<List<SavedServer>>> =
        repository.observeServers().toUiStateFlow()

    val skins: StateFlow<UiState<List<SavedSkin>>> =
        repository.observeSkins().toUiStateFlow()

    val diagnostics: StateFlow<UiState<List<CrashDiagnosticRecord>>> =
        repository.observeDiagnostics().toUiStateFlow()

    val offlineAccounts: StateFlow<List<LauncherAccount>> =
        repository.observeOfflineAccounts()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _msAccounts = MutableStateFlow<List<MinecraftAccountSession>>(emptyList())
    val msAccounts: StateFlow<List<MinecraftAccountSession>> = _msAccounts.asStateFlow()

    val allAccounts: StateFlow<List<LauncherAccount>> =
        combine(_msAccounts, offlineAccounts) { msList, offList ->
            val official = msList.map { acc ->
                LauncherAccount(
                    id = "ms_${acc.uuid}",
                    username = acc.username,
                    uuid = acc.uuid,
                    type = AccountType.MICROSOFT,
                    mcAccessToken = acc.mcAccessToken,
                    msRefreshToken = acc.msRefreshToken,
                    expiresAtMs = acc.expiresAtMs,
                    activeSkinUrl = acc.activeSkinUrl,
                    capes = acc.capes
                )
            }
            official + offList
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val activeAccount: StateFlow<LauncherAccount?> =
        combine(userProfile, allAccounts) { profState, accounts ->
            val activeId = (profState as? UiState.Success)?.data?.activeAccountId ?: return@combine null
            accounts.firstOrNull { it.id == activeId }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val sessionState: StateFlow<ProcessSessionState> = iceCore.sessionState

    private val _hardwareSnapshot = MutableStateFlow(iceCore.hardwareDetector.captureSnapshot())
    val hardwareSnapshot: StateFlow<DeviceHardwareSnapshot> = _hardwareSnapshot.asStateFlow()

    private val _javaRuntimes = MutableStateFlow(iceCore.javaRuntimeManager.inspectRuntimes())
    val javaRuntimes: StateFlow<List<JavaRuntimeInfo>> = _javaRuntimes.asStateFlow()

    private val _mojangVersions = MutableStateFlow<UiState<List<MinecraftVersionEntry>>>(UiState.Loading)
    val mojangVersions: StateFlow<UiState<List<MinecraftVersionEntry>>> = _mojangVersions.asStateFlow()

    private val _downloadProgress = MutableStateFlow<DownloadProgress?>(null)
    val downloadProgress: StateFlow<DownloadProgress?> = _downloadProgress.asStateFlow()

    private val _modrinthResults = MutableStateFlow<UiState<List<ModrinthProjectHit>>>(UiState.Success(emptyList()))
    val modrinthResults: StateFlow<UiState<List<ModrinthProjectHit>>> = _modrinthResults.asStateFlow()

    private val _selectedProjectVersions = MutableStateFlow<UiState<List<ModrinthVersionInfo>>>(UiState.Success(emptyList()))
    val selectedProjectVersions: StateFlow<UiState<List<ModrinthVersionInfo>>> = _selectedProjectVersions.asStateFlow()

    private val _installedMods = MutableStateFlow<List<LocalModFile>>(emptyList())
    val installedMods: StateFlow<List<LocalModFile>> = _installedMods.asStateFlow()

    private val _installedResourcePacks = MutableStateFlow<List<LocalPackFile>>(emptyList())
    val installedResourcePacks: StateFlow<List<LocalPackFile>> = _installedResourcePacks.asStateFlow()

    private val _installedShaderPacks = MutableStateFlow<List<LocalPackFile>>(emptyList())
    val installedShaderPacks: StateFlow<List<LocalPackFile>> = _installedShaderPacks.asStateFlow()

    private val _localWorlds = MutableStateFlow<List<LocalWorldInfo>>(emptyList())
    val localWorlds: StateFlow<List<LocalWorldInfo>> = _localWorlds.asStateFlow()

    private val _worldBackups = MutableStateFlow<List<WorldBackupInfo>>(emptyList())
    val worldBackups: StateFlow<List<WorldBackupInfo>> = _worldBackups.asStateFlow()

    private val _serverStatuses = MutableStateFlow<Map<String, ServerStatusResult>>(emptyMap())
    val serverStatuses: StateFlow<Map<String, ServerStatusResult>> = _serverStatuses.asStateFlow()

    private val _showMsWebLogin = MutableStateFlow(false)
    val showMsWebLogin: StateFlow<Boolean> = _showMsWebLogin.asStateFlow()

    private val _isMsAuthBusy = MutableStateFlow(false)
    val isMsAuthBusy: StateFlow<Boolean> = _isMsAuthBusy.asStateFlow()

    private val _activeLocalCapeStyle = MutableStateFlow(LocalCapeStyle.ICE_FROST_WING)
    val activeLocalCapeStyle: StateFlow<LocalCapeStyle> = _activeLocalCapeStyle.asStateFlow()

    private val _customLocalCapeBitmap = MutableStateFlow<Bitmap?>(skinStorage.loadActiveLocalCapeBitmap())
    val customLocalCapeBitmap: StateFlow<Bitmap?> = _customLocalCapeBitmap.asStateFlow()

    private val _diagDeepState = MutableStateFlow<DiagnosticTextState>(DiagnosticTextState.Idle)
    val diagDeepState: StateFlow<DiagnosticTextState> = _diagDeepState.asStateFlow()

    private val _diagImageState = MutableStateFlow<DiagnosticTextState>(DiagnosticTextState.Idle)
    val diagImageState: StateFlow<DiagnosticTextState> = _diagImageState.asStateFlow()

    private val _diagQuickState = MutableStateFlow<DiagnosticTextState>(DiagnosticTextState.Idle)
    val diagQuickState: StateFlow<DiagnosticTextState> = _diagQuickState.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    init {
        loadMojangVersions(includeSnapshots = true, includeHistorical = true)
        viewModelScope.launch {
            val hw = _hardwareSnapshot.value
            val rec = iceCore.graphicsEngine.evaluate(
                hardware = hw,
                requestedBackend = GraphicsBackend.AUTO,
                requestedProfile = GraphicsProfile.BALANCED,
                minecraftVersion = "1.21.4",
                hasSodiumOrIris = false
            )
            repository.ensureDefaults(rec.recommendedBackend.name, PerformanceProfile.BALANCED.name)
            _msAccounts.value = msAuth.loadSavedAccounts()
        }
    }

    // --- Account Authentication (Offline Username + Official Microsoft Account) ---

    fun signInWithOfflineUsername(username: String) {
        viewModelScope.launch {
            repository.saveOfflineAccount(username)
                .onSuccess { acc ->
                    _bannerMessage.value = "Signed in as ${acc.username} (Offline)"
                }
                .onFailure {
                    _bannerMessage.value = it.localizedMessage ?: "Invalid username"
                }
        }
    }

    fun startMicrosoftLogin() {
        _showMsWebLogin.value = true
    }

    fun dismissMicrosoftLogin() {
        _showMsWebLogin.value = false
    }

    fun submitMicrosoftAuthCode(authCode: String) {
        _showMsWebLogin.value = false
        viewModelScope.launch {
            _isMsAuthBusy.value = true
            msAuth.completeLoginWithAuthCode(authCode)
                .onSuccess { session ->
                    val updated = (_msAccounts.value.filterNot { it.uuid == session.uuid } + session)
                    _msAccounts.value = updated
                    msAuth.saveAccounts(updated)
                    repository.setActiveAccount("ms_${session.uuid}", session.username)
                    _bannerMessage.value = "Signed in: ${session.username}"
                }
                .onFailure {
                    _bannerMessage.value = it.localizedMessage ?: "Microsoft authentication failed"
                }
            _isMsAuthBusy.value = false
        }
    }

    fun refreshActiveMicrosoftProfile() {
        val acc = activeAccount.value ?: return
        if (acc.type != AccountType.MICROSOFT) return
        viewModelScope.launch {
            _isMsAuthBusy.value = true
            val res = if (System.currentTimeMillis() > acc.expiresAtMs - 60_000L && acc.msRefreshToken.isNotBlank()) {
                msAuth.refreshSession(acc.msRefreshToken)
            } else {
                msAuth.fetchProfile(acc.mcAccessToken, acc.msRefreshToken, acc.expiresAtMs)
            }
            res.onSuccess { updatedSession ->
                val updated = _msAccounts.value.filterNot { it.uuid == updatedSession.uuid } + updatedSession
                _msAccounts.value = updated
                msAuth.saveAccounts(updated)
                _bannerMessage.value = "Synced skins & capes for ${updatedSession.username}"
            }.onFailure {
                if (acc.msRefreshToken.isNotBlank()) {
                    msAuth.refreshSession(acc.msRefreshToken).onSuccess { refreshed ->
                        val updated = _msAccounts.value.filterNot { it.uuid == refreshed.uuid } + refreshed
                        _msAccounts.value = updated
                        msAuth.saveAccounts(updated)
                        _bannerMessage.value = "Refreshed Microsoft session for ${refreshed.username}"
                    }.onFailure { err ->
                        _bannerMessage.value = err.localizedMessage ?: "Profile refresh failed"
                    }
                } else {
                    _bannerMessage.value = it.localizedMessage ?: "Profile refresh failed"
                }
            }
            _isMsAuthBusy.value = false
        }
    }

    fun equipOfficialCape(capeId: String) {
        val acc = activeAccount.value ?: return
        if (acc.type != AccountType.MICROSOFT) return
        viewModelScope.launch {
            _isMsAuthBusy.value = true
            msAuth.equipOfficialCape(acc.mcAccessToken, capeId)
                .onSuccess {
                    refreshActiveMicrosoftProfile()
                }
                .onFailure {
                    _bannerMessage.value = it.localizedMessage ?: "Failed to equip cape"
                    _isMsAuthBusy.value = false
                }
        }
    }

    fun hideOfficialCape() {
        val acc = activeAccount.value ?: return
        if (acc.type != AccountType.MICROSOFT) return
        viewModelScope.launch {
            _isMsAuthBusy.value = true
            msAuth.hideOfficialCape(acc.mcAccessToken)
                .onSuccess { refreshActiveMicrosoftProfile() }
                .onFailure {
                    _bannerMessage.value = it.localizedMessage ?: "Failed to hide cape"
                    _isMsAuthBusy.value = false
                }
        }
    }

    suspend fun downloadAccountSkinBitmap(url: String): Result<Bitmap> {
        return msAuth.downloadTextureBytes(url).mapCatching { bytes ->
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("Invalid skin PNG")
        }
    }

    fun selectLocalCapeStyle(style: LocalCapeStyle) {
        viewModelScope.launch(Dispatchers.IO) {
            _activeLocalCapeStyle.value = style
            val bmp = skinStorage.generateLocalCapeBitmap(style)
            val bytes = ByteArrayOutputStream().use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            }
            skinStorage.saveActiveLocalCapePng(bytes)
            _customLocalCapeBitmap.value = bmp
            _bannerMessage.value = "Equipped local cape: ${style.displayName}"
        }
    }

    fun importCustomLocalCape(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            skinStorage.importPngFromUri(uri)
                .onSuccess { bmp ->
                    val bytes = ByteArrayOutputStream().use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                        out.toByteArray()
                    }
                    skinStorage.saveActiveLocalCapePng(bytes)
                    _customLocalCapeBitmap.value = bmp
                    _bannerMessage.value = "Equipped custom local cape"
                }
                .onFailure {
                    _bannerMessage.value = "Cape import failed: ${it.localizedMessage}"
                }
        }
    }

    fun switchActiveAccount(account: LauncherAccount) {
        viewModelScope.launch {
            repository.setActiveAccount(account.id, account.username)
            _bannerMessage.value = "Active account: ${account.username}"
        }
    }

    fun removeAccount(account: LauncherAccount) {
        viewModelScope.launch {
            when (account.type) {
                AccountType.MICROSOFT -> {
                    val updated = _msAccounts.value.filterNot { it.uuid == account.uuid }
                    _msAccounts.value = updated
                    msAuth.saveAccounts(updated)
                    val curActive = activeAccount.value
                    if (curActive?.id == account.id) {
                        repository.setActiveAccount(null, "Player")
                    }
                }
                AccountType.OFFLINE -> {
                    repository.deleteOfflineAccount(account.id)
                }
            }
        }
    }

    fun signOutToAccountGate() {
        viewModelScope.launch {
            repository.setActiveAccount(null, "Player")
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun showBanner(msg: String) {
        _bannerMessage.value = msg
    }

    fun refreshHardware() {
        viewModelScope.launch(Dispatchers.Default) {
            _hardwareSnapshot.value = iceCore.hardwareDetector.captureSnapshot()
            _javaRuntimes.value = iceCore.javaRuntimeManager.inspectRuntimes()
        }
    }

    fun loadMojangVersions(includeSnapshots: Boolean = true, includeHistorical: Boolean = true) {
        viewModelScope.launch {
            _mojangVersions.value = UiState.Loading
            iceCore.versionClient.fetchVersionManifest(includeSnapshots, includeHistorical)
                .onSuccess { _mojangVersions.value = UiState.Success(it) }
                .onFailure { _mojangVersions.value = UiState.Error(it.localizedMessage ?: "Failed to load Mojang versions") }
        }
    }

    fun selectActiveInstance(instance: GameInstance) {
        viewModelScope.launch {
            repository.updatePreferences(activeInstanceId = instance.id)
            refreshInstanceContents(instance)
        }
    }

    fun refreshInstanceContents(instance: GameInstance) {
        viewModelScope.launch(Dispatchers.IO) {
            val dir = iceCore.versionClient.getInstanceDir(instance.id)
            val backend = GraphicsBackend.fromString(instance.graphicsBackend)
            val running = sessionState.value is ProcessSessionState.Running
            _installedMods.value = packManager.listInstalledMods(dir)
            _installedResourcePacks.value = packManager.listResourcePacks(dir)
            _installedShaderPacks.value = packManager.listShaderPacks(dir, backend)
            _localWorlds.value = worldManager.listWorlds(dir, running)
            _worldBackups.value = worldManager.listBackups()
        }
    }

    fun createOrUpdateInstance(instance: GameInstance, autoDownloadIfMissing: Boolean = false) {
        viewModelScope.launch {
            repository.saveGameInstance(instance)
                .onSuccess { newId ->
                    repository.updatePreferences(activeInstanceId = newId)
                    val savedInstance = instance.copy(id = newId)
                    _bannerMessage.value = "Saved instance '${instance.name}'"
                    if (autoDownloadIfMissing && !iceCore.versionClient.isVersionInstalledLocally(newId, instance.minecraftVersion)) {
                        installOrRepairInstance(savedInstance)
                    }
                }
                .onFailure {
                    _bannerMessage.value = it.localizedMessage ?: "Failed to save instance"
                }
        }
    }

    fun installOrRepairInstance(instance: GameInstance, knownEntry: MinecraftVersionEntry? = null) {
        viewModelScope.launch {
            _downloadProgress.value = DownloadProgress("Preparing", 0, 1, instance.minecraftVersion)
            val entry = knownEntry ?: run {
                val cached = (_mojangVersions.value as? UiState.Success)?.data
                    ?.firstOrNull { it.id == instance.minecraftVersion }
                cached ?: iceCore.versionClient.findVersionEntry(instance.minecraftVersion).getOrElse { err ->
                    _downloadProgress.value = null
                    _bannerMessage.value = "Version lookup failed: ${err.localizedMessage}"
                    return@launch
                }
            }
            val result = iceCore.versionClient.installOrRepairVersion(instance.id, entry) { progress ->
                _downloadProgress.value = progress
            }
            _downloadProgress.value = null
            result.onSuccess {
                repository.saveGameInstance(instance.copy(installed = true))
                _bannerMessage.value = "Minecraft ${entry.id} downloaded and verified."
            }.onFailure {
                _bannerMessage.value = "Download failed: ${it.localizedMessage}"
            }
        }
    }

    fun duplicateInstance(instance: GameInstance) {
        viewModelScope.launch {
            val copy = instance.copy(id = "", name = "${instance.name} Copy".take(64), lastPlayedAt = 0L)
            repository.saveGameInstance(copy).onSuccess { newId ->
                iceCore.versionClient.duplicateInstanceFiles(instance.id, newId)
                _bannerMessage.value = "Duplicated '${instance.name}'"
            }.onFailure {
                _bannerMessage.value = it.localizedMessage ?: "Duplicate failed"
            }
        }
    }

    fun deleteInstance(instance: GameInstance) {
        viewModelScope.launch {
            repository.deleteInstance(instance.id).onSuccess {
                iceCore.versionClient.deleteInstanceFiles(instance.id)
                _bannerMessage.value = "Deleted '${instance.name}'"
            }.onFailure {
                _bannerMessage.value = it.localizedMessage ?: "Delete failed"
            }
        }
    }

    fun buildPlanFor(instance: GameInstance, profile: PerformanceProfile): LaunchPlan {
        val acc = activeAccount.value
        val hasSodium = _installedMods.value.any {
            it.enabled && ("sodium" in it.modId.lowercase() || "iris" in it.modId.lowercase())
        }
        return iceCore.buildLaunchPlan(
            instanceId = instance.id,
            instanceName = instance.name,
            minecraftVersion = instance.minecraftVersion,
            modLoader = ModLoader.fromString(instance.modLoader),
            requestedJavaVersion = instance.javaVersion.toInt(),
            requestedBackend = GraphicsBackend.fromString(instance.graphicsBackend),
            requestedGraphicsProfile = GraphicsProfile.fromString(instance.graphicsProfile),
            performanceProfile = profile,
            allocatedRamMb = instance.allocatedRamMb.toInt(),
            customJvmArgs = instance.jvmArgs,
            playerUsername = acc?.username ?: "Player",
            playerUuid = acc?.uuid ?: "00000000-0000-0000-0000-000000000000",
            hasSodiumOrIris = hasSodium,
            resolutionScalePercent = instance.resolutionScalePercent.toInt()
        )
    }

    fun launchInstance(instance: GameInstance, profile: PerformanceProfile) {
        val plan = buildPlanFor(instance, profile)
        viewModelScope.launch {
            repository.saveGameInstance(instance.copy(lastPlayedAt = System.currentTimeMillis()))
        }
        iceCore.launchInstance(plan, viewModelScope)
    }

    fun launchOrInstallAndLaunch(
        instance: GameInstance,
        profile: PerformanceProfile,
        knownEntry: MinecraftVersionEntry? = null,
        autoDownloadIfMissing: Boolean = true
    ) {
        val locallyInstalled = iceCore.versionClient.isVersionInstalledLocally(
            instance.id,
            instance.minecraftVersion
        )
        if (locallyInstalled || !autoDownloadIfMissing) {
            launchInstance(instance, profile)
            return
        }
        viewModelScope.launch {
            _downloadProgress.value = DownloadProgress("Preparing ${instance.minecraftVersion}", 0, 1, instance.minecraftVersion)
            val entry = knownEntry ?: run {
                val cached = (_mojangVersions.value as? UiState.Success)?.data
                    ?.firstOrNull { it.id == instance.minecraftVersion }
                cached ?: iceCore.versionClient.findVersionEntry(instance.minecraftVersion).getOrElse { err ->
                    _downloadProgress.value = null
                    _bannerMessage.value = "Download failed: ${err.localizedMessage}"
                    return@launch
                }
            }
            val result = iceCore.versionClient.installOrRepairVersion(instance.id, entry) { progress ->
                _downloadProgress.value = progress
            }
            _downloadProgress.value = null
            result.onSuccess {
                val readyInstance = instance.copy(installed = true)
                repository.saveGameInstance(readyInstance)
                launchInstance(readyInstance, profile)
            }.onFailure {
                _bannerMessage.value = "Client download failed: ${it.localizedMessage}"
            }
        }
    }

    fun updateInstanceSettings(updated: GameInstance, bannerMessage: String? = null) {
        viewModelScope.launch {
            repository.saveGameInstance(updated)
                .onSuccess {
                    if (!bannerMessage.isNullOrBlank()) {
                        _bannerMessage.value = bannerMessage
                    }
                }
                .onFailure {
                    _bannerMessage.value = it.localizedMessage ?: "Failed to update instance settings"
                }
        }
    }

    fun importJavaRuntime(majorVersion: Int, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            iceCore.javaRuntimeManager.importRuntimeZip(majorVersion, uri)
                .onSuccess {
                    _javaRuntimes.value = iceCore.javaRuntimeManager.inspectRuntimes()
                    _bannerMessage.value = "OpenJDK $majorVersion imported (${if (it.integrityVerified) "Verified" else "Check contents"})"
                }
                .onFailure {
                    _bannerMessage.value = "Runtime import failed: ${it.localizedMessage}"
                }
        }
    }

    fun removeJavaRuntime(majorVersion: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            iceCore.javaRuntimeManager.removeRuntime(majorVersion)
            _javaRuntimes.value = iceCore.javaRuntimeManager.inspectRuntimes()
            _bannerMessage.value = "Removed OpenJDK $majorVersion"
        }
    }

    // --- Modrinth & Content Packs ---

    fun searchModrinth(
        query: String,
        type: ModrinthProjectType,
        mcVersion: String?,
        loader: ModLoader?
    ) {
        viewModelScope.launch {
            _modrinthResults.value = UiState.Loading
            iceCore.modrinthClient.searchProjects(query, type, mcVersion, loader)
                .onSuccess { _modrinthResults.value = UiState.Success(it) }
                .onFailure { _modrinthResults.value = UiState.Error(it.localizedMessage ?: "Modrinth search failed") }
        }
    }

    fun loadProjectVersions(projectId: String, mcVersion: String?, loader: ModLoader?) {
        viewModelScope.launch {
            _selectedProjectVersions.value = UiState.Loading
            iceCore.modrinthClient.getProjectVersions(projectId, mcVersion, loader)
                .onSuccess { _selectedProjectVersions.value = UiState.Success(it) }
                .onFailure { _selectedProjectVersions.value = UiState.Error(it.localizedMessage ?: "Failed to load versions") }
        }
    }

    fun installModrinthVersion(
        instance: GameInstance,
        projectType: ModrinthProjectType,
        version: ModrinthVersionInfo
    ) {
        viewModelScope.launch {
            val dir = iceCore.versionClient.getInstanceDir(instance.id)
            val subFolder = when (projectType) {
                ModrinthProjectType.MOD -> "mods"
                ModrinthProjectType.RESOURCE_PACK -> "resourcepacks"
                ModrinthProjectType.SHADER -> "shaderpacks"
                ModrinthProjectType.MODPACK -> "downloads"
            }
            val dest = File(dir, "$subFolder/${version.primaryFileName}")
            iceCore.modrinthClient.downloadFile(version.primaryDownloadUrl, dest)
                .onSuccess {
                    refreshInstanceContents(instance)
                    _bannerMessage.value = "Installed ${version.primaryFileName}"
                }
                .onFailure {
                    _bannerMessage.value = "Download failed: ${it.localizedMessage}"
                }
        }
    }

    fun importMrpackUri(uri: Uri) {
        viewModelScope.launch {
            val tempDir = File(iceCore.versionClient.getInstanceDir("mrpack_staging").absolutePath)
            packManager.inspectAndExtractMrpack(uri, tempDir)
                .onSuccess { summary ->
                    val loader = ModLoader.fromString(summary.modLoader)
                    val newInst = GameInstance(
                        name = summary.name.take(64),
                        minecraftVersion = summary.minecraftVersion,
                        modLoader = loader.name,
                        loaderVersion = summary.loaderVersion,
                        javaVersion = iceCore.javaRuntimeManager.requiredJavaMajorForMinecraft(summary.minecraftVersion).toLong(),
                        graphicsBackend = GraphicsBackend.AUTO.name,
                        graphicsProfile = GraphicsProfile.BALANCED.name,
                        allocatedRamMb = 2560L,
                        resolutionScalePercent = 80L
                    )
                    repository.saveGameInstance(newInst).onSuccess { newId ->
                        tempDir.copyRecursively(iceCore.versionClient.getInstanceDir(newId), overwrite = true)
                        tempDir.deleteRecursively()
                        repository.updatePreferences(activeInstanceId = newId)
                        _bannerMessage.value = "Imported modpack '${summary.name}'"
                    }
                }
                .onFailure {
                    _bannerMessage.value = "MRPACK import failed: ${it.localizedMessage}"
                }
        }
    }

    fun applyShaderPreset(instance: GameInstance, preset: ShaderQualityPreset) {
        val dir = iceCore.versionClient.getInstanceDir(instance.id)
        packManager.applyShaderQualityPreset(dir, preset)
            .onSuccess { _bannerMessage.value = "Applied ${preset.displayName} shader config" }
            .onFailure { _bannerMessage.value = it.localizedMessage ?: "Failed to write shader config" }
    }

    // --- Touch Controls & Servers ---

    fun saveControlLayout(layout: ControlLayout) {
        viewModelScope.launch {
            repository.saveControlLayout(layout)
                .onSuccess { _bannerMessage.value = "Saved control layout '${layout.name}'" }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Failed to save layout" }
        }
    }

    fun createPresetLayout(preset: ControlPreset, leftHanded: Boolean) {
        val buttons = TouchControlCodec.presetButtons(preset, leftHanded)
        val layout = ControlLayout(
            name = "${preset.label}${if (leftHanded) " (LH)" else ""}",
            presetType = preset.name,
            leftHanded = leftHanded,
            buttonsJson = TouchControlCodec.encodeButtons(buttons)
        )
        saveControlLayout(layout)
    }

    fun deleteControlLayout(id: String) {
        viewModelScope.launch { repository.deleteControlLayout(id) }
    }

    fun saveServer(server: SavedServer) {
        viewModelScope.launch {
            repository.saveServer(server)
                .onSuccess { pingServer(server.address, server.port.toInt()) }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Failed to save server" }
        }
    }

    fun deleteServer(serverId: String) {
        viewModelScope.launch { repository.deleteServer(serverId) }
    }

    fun pingServer(address: String, port: Int) {
        viewModelScope.launch {
            val key = "$address:$port"
            val result = serverPinger.ping(address, port)
            _serverStatuses.value = _serverStatuses.value + (key to result)
        }
    }

    // --- Skins ---

    fun saveSkinToLibrary(name: String, modelType: String, pngBytes: ByteArray, uploadToMc: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val fileName = "${name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}_${System.currentTimeMillis()}.png"
            skinStorage.saveSkinPng(fileName, pngBytes)
            skinStorage.saveSkinPng("active_local_skin.png", pngBytes)
            repository.saveSkin(
                SavedSkin(
                    name = name.ifBlank { "Custom Skin" },
                    modelType = modelType,
                    localFileName = fileName,
                    activeOnProfile = uploadToMc
                )
            )
            if (uploadToMc) {
                val active = activeAccount.value
                if (active != null && active.type == AccountType.MICROSOFT) {
                    msAuth.uploadSkinToProfile(active.mcAccessToken, pngBytes, modelType == "SLIM")
                        .onSuccess {
                            refreshActiveMicrosoftProfile()
                            _bannerMessage.value = "Skin uploaded to ${active.username}"
                        }
                        .onFailure { _bannerMessage.value = "Saved locally; profile upload error: ${it.localizedMessage}" }
                } else {
                    _bannerMessage.value = "Skin equipped locally. Sign in with Microsoft to sync online."
                }
            } else {
                _bannerMessage.value = "Skin '$name' saved & equipped locally."
            }
        }
    }

    fun equipSavedSkinLocally(skin: SavedSkin) {
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = skinStorage.loadSkinBitmap(skin.localFileName)
            if (bmp != null) {
                val bytes = ByteArrayOutputStream().use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    out.toByteArray()
                }
                skinStorage.saveSkinPng("active_local_skin.png", bytes)
                _bannerMessage.value = "Equipped skin '${skin.name}'"
            } else {
                _bannerMessage.value = "Skin file not found locally"
            }
        }
    }

    fun deleteSkin(skin: SavedSkin) {
        viewModelScope.launch { repository.deleteSkin(skin.id) }
    }

    // --- ICE Core Diagnostics, Visual Inspector & Compatibility Guide ---

    fun runDeepCrashDiagnosis(instance: GameInstance, logs: String) {
        viewModelScope.launch {
            _diagDeepState.value = DiagnosticTextState.Loading
            try {
                var finalText = ""
                aiRepository.streamDeepCrashDiagnosis(
                    instanceName = instance.name,
                    mcVersion = instance.minecraftVersion,
                    javaVersion = instance.javaVersion.toInt(),
                    backendName = instance.graphicsBackend,
                    gpuRenderer = _hardwareSnapshot.value.gpuRenderer,
                    logs = logs
                ).collect { (text, _) ->
                    finalText = text
                    _diagDeepState.value = DiagnosticTextState.Streaming(text)
                }
                if (finalText.isNotBlank()) {
                    _diagDeepState.value = DiagnosticTextState.Success(finalText)
                    repository.saveDiagnostic(
                        CrashDiagnosticRecord(
                            instanceName = instance.name,
                            minecraftVersion = instance.minecraftVersion,
                            javaVersion = instance.javaVersion,
                            graphicsBackend = instance.graphicsBackend,
                            category = "CRASH_DIAGNOSIS",
                            summary = logs.lines().take(3).joinToString(" | ").ifBlank { "Crash Analysis" }.take(200),
                            recommendation = finalText.take(3900),
                            aiModelUsed = ""
                        )
                    )
                } else {
                    _diagDeepState.value = DiagnosticTextState.Error("Diagnostics returned an empty report.")
                }
            } catch (e: TimeoutCancellationException) {
                _diagDeepState.value = DiagnosticTextState.Error("Crash analyzer timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deep crash diagnosis failed", e)
                _diagDeepState.value = DiagnosticTextState.Error(e.localizedMessage ?: "Crash diagnosis failed.")
            }
        }
    }

    fun analyzeCrashScreenshot(bitmap: Bitmap, note: String, instance: GameInstance) {
        viewModelScope.launch {
            _diagImageState.value = DiagnosticTextState.Loading
            try {
                val (result, _) = aiRepository.analyzeCrashScreenshot(
                    bitmap = bitmap,
                    userContext = note,
                    mcVersion = instance.minecraftVersion,
                    backendName = instance.graphicsBackend
                )
                _diagImageState.value = DiagnosticTextState.Success(result)
            } catch (e: TimeoutCancellationException) {
                _diagImageState.value = DiagnosticTextState.Error("Screenshot inspection timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Screenshot inspection failed", e)
                _diagImageState.value = DiagnosticTextState.Error(e.localizedMessage ?: "Screenshot inspection failed.")
            }
        }
    }

    fun askQuickCompatibility(question: String) {
        if (question.isBlank()) return
        viewModelScope.launch {
            _diagQuickState.value = DiagnosticTextState.Loading
            val hw = _hardwareSnapshot.value
            val hwSummary = "${hw.deviceModel}, ${hw.gpuRenderer} (${hw.glesVersion}), Vulkan=${hw.vulkanSupported}, RAM=${hw.totalRamMb}MB"
            try {
                var finalText = ""
                aiRepository.streamQuickCompatibilityAnswer(question, hwSummary).collect { text ->
                    finalText = text
                    _diagQuickState.value = DiagnosticTextState.Streaming(text)
                }
                _diagQuickState.value = if (finalText.isNotBlank()) {
                    DiagnosticTextState.Success(finalText)
                } else {
                    DiagnosticTextState.Error("Compatibility guide returned an empty answer.")
                }
            } catch (e: TimeoutCancellationException) {
                _diagQuickState.value = DiagnosticTextState.Error("Compatibility lookup timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Quick compatibility lookup failed", e)
                _diagQuickState.value = DiagnosticTextState.Error(e.localizedMessage ?: "Compatibility lookup failed.")
            }
        }
    }

    fun updateGlobalPerformanceProfile(profile: PerformanceProfile) {
        viewModelScope.launch { repository.updatePreferences(performanceProfile = profile.name) }
    }

    fun updateGlobalGraphicsBackend(backend: GraphicsBackend) {
        viewModelScope.launch { repository.updatePreferences(graphicsBackend = backend.name) }
    }
}
