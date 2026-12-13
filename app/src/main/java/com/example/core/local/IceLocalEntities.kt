package com.example.core.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_prefs")
data class UserPrefsEntity(
    @PrimaryKey val id: Int = 1,
    val activeAccountId: String? = null,
    val displayName: String = "Player",
    val activeInstanceId: String? = null,
    val activePerformanceProfile: String = "BALANCED",
    val preferredGraphicsBackend: String = "AUTO"
)

@Entity(tableName = "offline_accounts")
data class OfflineAccountEntity(
    @PrimaryKey val id: String,
    val username: String,
    val uuid: String,
    val lastUsedAt: Long
)

@Entity(tableName = "game_instances")
data class GameInstanceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val minecraftVersion: String,
    val modLoader: String,
    val loaderVersion: String,
    val javaVersion: Long,
    val graphicsBackend: String,
    val graphicsProfile: String,
    val allocatedRamMb: Long,
    val resolutionScalePercent: Long,
    val jvmArgs: String,
    val controlLayoutId: String,
    val installed: Boolean,
    val lastPlayedAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "control_layouts")
data class ControlLayoutEntity(
    @PrimaryKey val id: String,
    val name: String,
    val presetType: String,
    val leftHanded: Boolean,
    val joystickMode: String,
    val cameraSensitivity: Double,
    val mouseSensitivity: Double,
    val touchAcceleration: Boolean,
    val globalOpacity: Double,
    val buttonsJson: String,
    val updatedAt: Long
)

@Entity(tableName = "saved_servers")
data class SavedServerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val address: String,
    val port: Long,
    val groupName: String,
    val favorite: Boolean,
    val lastJoinedAt: Long
)

@Entity(tableName = "saved_skins")
data class SavedSkinEntity(
    @PrimaryKey val id: String,
    val name: String,
    val modelType: String,
    val localFileName: String,
    val activeOnProfile: Boolean,
    val updatedAt: Long
)

@Entity(tableName = "crash_diagnostics")
data class CrashDiagnosticEntity(
    @PrimaryKey val id: String,
    val instanceName: String,
    val minecraftVersion: String,
    val javaVersion: Long,
    val graphicsBackend: String,
    val category: String,
    val summary: String,
    val recommendation: String,
    val aiModelUsed: String,
    val createdAtMs: Long
)
