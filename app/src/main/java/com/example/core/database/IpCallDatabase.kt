package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SipAccountEntity::class,
        CallRecordEntity::class,
        ContactPreferenceEntity::class,
        BlockedNumberEntity::class,
        RecordingEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class IpCallDatabase : RoomDatabase() {
    abstract fun sipAccountDao(): SipAccountDao
    abstract fun callRecordDao(): CallRecordDao
    abstract fun contactPreferenceDao(): ContactPreferenceDao
    abstract fun blockedNumberDao(): BlockedNumberDao
    abstract fun recordingDao(): RecordingDao

    companion object {
        @Volatile
        private var INSTANCE: IpCallDatabase? = null

        fun getInstance(context: Context): IpCallDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    IpCallDatabase::class.java,
                    "ipcall_local.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
