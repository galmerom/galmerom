package com.galmerom.voicenotebook.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [CategoryEntity::class, IdeaEntity::class, ClipEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class IdeaDatabase : RoomDatabase() {
    abstract fun ideaDao(): IdeaDao

    companion object {
        @Volatile private var instance: IdeaDatabase? = null

        fun get(context: Context): IdeaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    IdeaDatabase::class.java,
                    "voice-notebook.db",
                ).build().also { instance = it }
            }
    }
}
