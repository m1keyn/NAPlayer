package com.noagenda.archive.util

import java.util.Locale

object TimeFormat {
    fun formatMillis(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L)) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatDurationHuman(seconds: Int): String {
        if (seconds <= 0) return ""
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            m > 0 -> "${m}m"
            else -> "${seconds}s"
        }
    }

    fun formatRemainingHuman(positionMs: Long, durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val remainingSec = ((durationMs - positionMs).coerceAtLeast(0L) / 1000L).toInt()
        if (remainingSec < 60) return "< 1m left"
        return "${formatDurationHuman(remainingSec)} left"
    }
}
