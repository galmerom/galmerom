package com.galmerom.voicenotebook.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [CategoryEntity::class, IdeaEntity::class, ClipEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class NotebookDatabase : RoomDatabase() {
    abstract fun dao(): NotebookDao

    companion object {
        fun create(context: Context): NotebookDatabase =
            Room.databaseBuilder(context, NotebookDatabase::class.java, "voice-notebook.db").build()
    }
}
