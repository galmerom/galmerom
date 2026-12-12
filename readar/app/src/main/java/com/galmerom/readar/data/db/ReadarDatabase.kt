package com.galmerom.readar.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BookEntity::class,
        RecommendationEntity::class,
        PersonEntity::class,
        PendingAudioEntity::class,
        TombstoneEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class ReadarDatabase : RoomDatabase() {
    abstract fun dao(): ReadarDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE pending_audio ADD COLUMN bookIcons INTEGER NOT NULL DEFAULT 3")
            }
        }
    }
}
