package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface IronlockDao {
    @Query("SELECT * FROM locked_app_rules ORDER BY isSocialMedia DESC, appName ASC")
    fun observeAllRules(): Flow<List<LockedAppRuleEntity>>

    @Query("SELECT * FROM locked_app_rules WHERE isSelected = 1 ORDER BY appName ASC")
    suspend fun getSelectedRules(): List<LockedAppRuleEntity>

    @Query("SELECT * FROM locked_app_rules WHERE packageName = :packageName LIMIT 1")
    suspend fun getRule(packageName: String): LockedAppRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: LockedAppRuleEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRulesIgnore(rules: List<LockedAppRuleEntity>)

    @Query("UPDATE locked_app_rules SET isSelected = :selected WHERE packageName = :packageName")
    suspend fun updateRuleSelected(packageName: String, selected: Boolean)

    @Query("UPDATE locked_app_rules SET isSelected = 1 WHERE isSocialMedia = 1")
    suspend fun selectAllSocialMedia()

    @Query("UPDATE locked_app_rules SET isSelected = 0")
    suspend fun clearAllSelections()

    @Query(
        "UPDATE locked_app_rules SET totalBlockedAttempts = totalBlockedAttempts + 1, " +
            "lastBlockedAtEpochMs = :timestamp WHERE packageName = :packageName"
    )
    suspend fun incrementAppBlockedAttempts(packageName: String, timestamp: Long)

    @Query("SELECT * FROM lock_sessions WHERE isCompleted = 0 ORDER BY id DESC LIMIT 1")
    fun observeActiveSession(): Flow<LockSessionEntity?>

    @Query("SELECT * FROM lock_sessions WHERE isCompleted = 0 ORDER BY id DESC LIMIT 1")
    suspend fun getActiveSession(): LockSessionEntity?

    @Query("SELECT * FROM lock_sessions ORDER BY startEpochMs DESC")
    fun observeAllSessions(): Flow<List<LockSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: LockSessionEntity): Long

    @Update
    suspend fun updateSession(session: LockSessionEntity)

    @Query(
        "UPDATE lock_sessions SET isCompleted = 1, completedAtEpochMs = :completedAt " +
            "WHERE id = :sessionId"
    )
    suspend fun markSessionCompleted(sessionId: Long, completedAt: Long)

    @Query(
        "UPDATE lock_sessions SET blockedAttemptsCount = blockedAttemptsCount + 1 " +
            "WHERE id = :sessionId"
    )
    suspend fun incrementSessionBlockedCount(sessionId: Long)

    @Query("SELECT * FROM block_events ORDER BY timestampEpochMs DESC LIMIT 120")
    fun observeRecentEvents(): Flow<List<BlockEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: BlockEventEntity)
}
