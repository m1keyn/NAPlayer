package com.noagenda.archive.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "bookmarks",
    indices = [Index(value = ["episodeCode"])]
)
data class Bookmark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val episodeCode: String,
    val episodeTitle: String,
    val positionMs: Long,
    val note: String,
    val chapterTitle: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "queue_items")
data class QueueItem(
    @PrimaryKey val episodeCode: String,
    val sortOrder: Int,
    val addedAt: Long = System.currentTimeMillis()
)
