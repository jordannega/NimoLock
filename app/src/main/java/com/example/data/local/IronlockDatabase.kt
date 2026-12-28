package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LockedAppRuleEntity::class,
        LockSessionEntity::class,
        BlockEventEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class IronlockDatabase : RoomDatabase() {
    abstract fun ironlockDao(): IronlockDao

    companion object {
        @Volatile
        private var instance: IronlockDatabase? = null

        fun getInstance(context: Context): IronlockDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    IronlockDatabase::class.java,
                    "ironlock_vault.db",
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
