package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SessionEntity::class, SampleEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ChargeLensDatabase : RoomDatabase() {
    abstract fun chargeSessionDao(): ChargeSessionDao

    companion object {
        @Volatile
        private var INSTANCE: ChargeLensDatabase? = null

        fun getInstance(context: Context): ChargeLensDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChargeLensDatabase::class.java,
                    "chargelens.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
