package com.galmerom.readar.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        BookEntity::class,
        RecommendationEntity::class,
        PersonEntity::class,
        PendingAudioEntity::class,
        TombstoneEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class ReadarDatabase : RoomDatabase() {
    abstract fun dao(): ReadarDao
}
