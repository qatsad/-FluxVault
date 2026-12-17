package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DownloadedMediaEntity::class],
    version = 1,
    exportSchema = false
)
abstract class FluxVaultDatabase : RoomDatabase() {
    abstract fun downloadedMediaDao(): DownloadedMediaDao

    companion object {
        @Volatile
        private var INSTANCE: FluxVaultDatabase? = null

        fun getInstance(context: Context): FluxVaultDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FluxVaultDatabase::class.java,
                    "fluxvault_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
