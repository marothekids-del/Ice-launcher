package com.example.core.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface IceLocalDao {
    @Query("SELECT * FROM user_prefs WHERE id = 1")
    fun observeUserPrefs(): Flow<UserPrefsEntity?>

    @Query("SELECT * FROM user_prefs WHERE id = 1")
    suspend fun getUserPrefsOnce(): UserPrefsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUserPrefs(prefs: UserPrefsEntity)

    @Query("SELECT * FROM offline_accounts ORDER BY lastUsedAt DESC")
    fun observeOfflineAccounts(): Flow<List<OfflineAccountEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOfflineAccount(account: OfflineAccountEntity)

    @Query("DELETE FROM offline_accounts WHERE id = :id")
    suspend fun deleteOfflineAccount(id: String)

    @Query("SELECT * FROM game_instances ORDER BY lastPlayedAt DESC, updatedAt DESC")
    fun observeInstances(): Flow<List<GameInstanceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInstance(entity: GameInstanceEntity)

    @Query("DELETE FROM game_instances WHERE id = :id")
    suspend fun deleteInstance(id: String)

    @Query("SELECT * FROM control_layouts ORDER BY updatedAt DESC")
    fun observeControlLayouts(): Flow<List<ControlLayoutEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertControlLayout(entity: ControlLayoutEntity)

    @Query("DELETE FROM control_layouts WHERE id = :id")
    suspend fun deleteControlLayout(id: String)

    @Query("SELECT * FROM saved_servers ORDER BY favorite DESC, lastJoinedAt DESC")
    fun observeServers(): Flow<List<SavedServerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertServer(entity: SavedServerEntity)

    @Query("DELETE FROM saved_servers WHERE id = :id")
    suspend fun deleteServer(id: String)

    @Query("SELECT * FROM saved_skins ORDER BY updatedAt DESC")
    fun observeSkins(): Flow<List<SavedSkinEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkin(entity: SavedSkinEntity)

    @Query("DELETE FROM saved_skins WHERE id = :id")
    suspend fun deleteSkin(id: String)

    @Query("SELECT * FROM crash_diagnostics ORDER BY createdAtMs DESC")
    fun observeDiagnostics(): Flow<List<CrashDiagnosticEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDiagnostic(entity: CrashDiagnosticEntity)
}
