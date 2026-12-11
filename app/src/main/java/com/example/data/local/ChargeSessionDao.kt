package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChargeSessionDao {

    @Query("SELECT * FROM charging_sessions ORDER BY startTime DESC")
    fun observeAllSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM charging_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: Long): SessionEntity?

    @Query("SELECT * FROM charging_sessions WHERE endTime IS NULL ORDER BY startTime DESC LIMIT 1")
    suspend fun getOpenSession(): SessionEntity?

    @Query("SELECT DISTINCT chargerLabel FROM charging_sessions ORDER BY startTime DESC LIMIT 12")
    fun observeRecentChargerLabels(): Flow<List<String>>

    @Query("SELECT * FROM charging_samples WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun observeSamplesForSession(sessionId: Long): Flow<List<SampleEntity>>

    @Query("SELECT * FROM charging_samples WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    suspend fun getSamplesForSession(sessionId: Long): List<SampleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SessionEntity): Long

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSamples(samples: List<SampleEntity>)

    @Query("UPDATE charging_sessions SET chargerLabel = :newLabel WHERE id = :sessionId")
    suspend fun updateChargerLabel(sessionId: Long, newLabel: String)

    @Query("DELETE FROM charging_sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: Long)

    @Query("DELETE FROM charging_sessions")
    suspend fun deleteAllSessions()
}
