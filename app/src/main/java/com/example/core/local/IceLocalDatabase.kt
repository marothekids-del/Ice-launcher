package com.example.core.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserPrefsEntity::class,
        OfflineAccountEntity::class,
        GameInstanceEntity::class,
        ControlLayoutEntity::class,
        SavedServerEntity::class,
        SavedSkinEntity::class,
        CrashDiagnosticEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class IceLocalDatabase : RoomDatabase() {
    abstract fun dao(): IceLocalDao

    companion object {
        @Volatile
        private var INSTANCE: IceLocalDatabase? = null

        fun getInstance(context: Context): IceLocalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    IceLocalDatabase::class.java,
                    "ice_launcher_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
