package com.noagenda.archive.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.noagenda.archive.data.model.Bookmark
import com.noagenda.archive.data.model.Episode
import com.noagenda.archive.data.model.QueueItem

@Database(
    entities = [Episode::class, Bookmark::class, QueueItem::class],
    version = 1,
    exportSchema = false
)
abstract class NoAgendaDatabase : RoomDatabase() {
    abstract fun episodeDao(): EpisodeDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun queueDao(): QueueDao

    companion object {
        @Volatile
        private var INSTANCE: NoAgendaDatabase? = null

        fun getInstance(context: Context): NoAgendaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NoAgendaDatabase::class.java,
                    "no_agenda_archive.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
