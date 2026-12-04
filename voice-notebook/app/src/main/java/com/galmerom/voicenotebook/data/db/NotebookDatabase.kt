package com.galmerom.voicenotebook.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [CategoryEntity::class, IdeaEntity::class, ClipEntity::class, ReminderEntity::class],
    version = 4,
    exportSchema = false,
)
abstract class NotebookDatabase : RoomDatabase() {
    abstract fun dao(): NotebookDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ideas ADD COLUMN summary TEXT")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ideas ADD COLUMN suggestedCategory TEXT")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reminders` (`id` TEXT NOT NULL, `ideaId` TEXT NOT NULL, " +
                        "`fireAt` INTEGER NOT NULL, `kind` TEXT NOT NULL, `recurrence` TEXT, PRIMARY KEY(`id`), " +
                        "FOREIGN KEY(`ideaId`) REFERENCES `ideas`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_ideaId` ON `reminders` (`ideaId`)")
                db.execSQL(
                    """
                    INSERT INTO reminders (id, ideaId, fireAt, kind, recurrence)
                    SELECT id || '-legacy', id, reminderAt, 'notify', NULL
                    FROM ideas WHERE reminderAt IS NOT NULL
                    """.trimIndent(),
                )
            }
        }

        fun create(context: Context): NotebookDatabase =
            Room.databaseBuilder(context, NotebookDatabase::class.java, "voice-notebook.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}
