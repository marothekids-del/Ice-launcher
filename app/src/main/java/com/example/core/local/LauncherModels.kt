package com.example.core.local

import com.example.features.accounts.OfficialCapeInfo

enum class AccountType(val label: String) {
    MICROSOFT("Microsoft Official"),
    OFFLINE("Offline Username")
}

data class LauncherAccount(
    val id: String,
    val username: String,
    val uuid: String,
    val type: AccountType,
    val mcAccessToken: String = "",
    val msRefreshToken: String = "",
    val expiresAtMs: Long = 0L,
    val activeSkinUrl: String = "",
    val capes: List<OfficialCapeInfo> = emptyList(),
    val lastUsedAt: Long = System.currentTimeMillis()
)

data class UserProfile(
    val activeAccountId: String? = null,
    val displayName: String = "Player",
    val activeInstanceId: String? = null,
    val activePerformanceProfile: String = "BALANCED",
    val preferredGraphicsBackend: String = "AUTO"
)

data class GameInstance(
    val id: String = "",
    val name: String = "",
    val minecraftVersion: String = "1.21.4",
    val modLoader: String = "VANILLA",
    val loaderVersion: String = "",
    val javaVersion: Long = 21L,
    val graphicsBackend: String = "AUTO",
    val graphicsProfile: String = "BALANCED",
    val allocatedRamMb: Long = 2048L,
    val resolutionScalePercent: Long = 85L,
    val jvmArgs: String = "-XX:+UseG1GC -XX:MaxGCPauseMillis=30",
    val controlLayoutId: String = "preset_default",
    val installed: Boolean = false,
    val lastPlayedAt: Long = 0L
)

data class ControlLayout(
    val id: String = "",
    val name: String = "",
    val presetType: String = "DEFAULT",
    val leftHanded: Boolean = false,
    val joystickMode: String = "FIXED",
    val cameraSensitivity: Double = 1.0,
    val mouseSensitivity: Double = 1.0,
    val touchAcceleration: Boolean = true,
    val globalOpacity: Double = 0.78,
    val buttonsJson: String = "[]"
)

data class SavedServer(
    val id: String = "",
    val name: String = "",
    val address: String = "",
    val port: Long = 25565L,
    val groupName: String = "Survival",
    val favorite: Boolean = false,
    val lastJoinedAt: Long = 0L
)

data class SavedSkin(
    val id: String = "",
    val name: String = "",
    val modelType: String = "CLASSIC",
    val localFileName: String = "",
    val activeOnProfile: Boolean = false
)

data class CrashDiagnosticRecord(
    val id: String = "",
    val instanceName: String = "",
    val minecraftVersion: String = "",
    val javaVersion: Long = 21L,
    val graphicsBackend: String = "MOBILEGLUES",
    val category: String = "UNKNOWN",
    val summary: String = "",
    val recommendation: String = "",
    val aiModelUsed: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)
