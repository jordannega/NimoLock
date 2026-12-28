package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TimeFormatters {
    fun formatCountdown(remainingMs: Long): String {
        val totalSeconds = (remainingMs / 1000L).coerceAtLeast(0L)
        val days = totalSeconds / 86_400L
        val hours = (totalSeconds % 86_400L) / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L

        return if (days > 0L) {
            String.format(Locale.US, "%dd %02d:%02d:%02d", days, hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        }
    }

    fun formatDurationCompact(durationMs: Long): String {
        val totalMinutes = (durationMs / 60_000L).coerceAtLeast(0L)
        val days = totalMinutes / 1_440L
        val hours = (totalMinutes % 1_440L) / 60L
        val minutes = totalMinutes % 60L

        return when {
            days > 0L && hours > 0L -> "${days}d ${hours}h"
            days > 0L -> "${days}d"
            hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
            hours > 0L -> "${hours}h"
            else -> "${minutes.coerceAtLeast(1)}m"
        }
    }

    fun formatUnlockTimestamp(endEpochMs: Long): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = endEpochMs }
        val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        val dayFmt = SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault())

        return when {
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) -> {
                "Today at ${timeFmt.format(Date(endEpochMs))}"
            }
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                now.get(Calendar.DAY_OF_YEAR) + 1 == target.get(Calendar.DAY_OF_YEAR) -> {
                "Tomorrow at ${timeFmt.format(Date(endEpochMs))}"
            }
            else -> dayFmt.format(Date(endEpochMs))
        }
    }

    fun formatShortEventTime(epochMs: Long): String {
        val fmt = SimpleDateFormat("MMM d · h:mm a", Locale.getDefault())
        return fmt.format(Date(epochMs))
    }
}
