package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "charging_sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val chargerLabel: String,
    val startTime: Long,
    val endTime: Long? = null,
    val startLevel: Int,
    val endLevel: Int,
    val avgPowerMw: Long = 0L,
    val peakPowerMw: Long = 0L,
    val energyWh: Double = 0.0,
    val avgTempC: Float = 0f,
    val maxTempC: Float = 0f,
    val sampleCount: Int = 0
)
