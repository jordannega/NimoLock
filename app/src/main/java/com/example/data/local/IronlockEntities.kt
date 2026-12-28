package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "locked_app_rules")
data class LockedAppRuleEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val isSocialMedia: Boolean,
    val isSelected: Boolean,
    val totalBlockedAttempts: Int = 0,
    val lastBlockedAtEpochMs: Long = 0L,
)

@Entity(tableName = "lock_sessions")
data class LockSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val label: String,
    val lockedPackagesCsv: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val durationMs: Long,
    val startElapsedRealtimeMs: Long,
    val endElapsedRealtimeMs: Long,
    val bootCountAtStart: Int,
    val isAntiBypassEnabled: Boolean,
    val isOverlayEnabled: Boolean,
    val isCompleted: Boolean = false,
    val completedAtEpochMs: Long = 0L,
    val blockedAttemptsCount: Int = 0,
)

@Entity(tableName = "block_events")
data class BlockEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val packageName: String,
    val appName: String,
    val timestampEpochMs: Long,
    val reason: String,
)
