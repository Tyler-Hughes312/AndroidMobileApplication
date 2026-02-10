package com.yourapp.database

import android.content.Context
import androidx.room.Room

/**
 * Provides the Room database on first use. Use this instead of a custom Application
 * so the app can start without loading the database (avoids startup crashes).
 */
object DatabaseProvider {
    @Volatile
    private var instance: AppDatabase? = null

    fun get(context: Context): AppDatabase {
        return instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "nightlife_db"
            ).fallbackToDestructiveMigration()
                .build()
                .also { instance = it }
        }
    }
}
