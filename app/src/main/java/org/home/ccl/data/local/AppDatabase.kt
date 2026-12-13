package org.home.ccl.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ReadingProgressEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun readingProgressDao(): ReadingProgressDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS reading_progress_new (
                        account_key TEXT NOT NULL,
                        book_id INTEGER NOT NULL,
                        format TEXT NOT NULL DEFAULT 'PDF',
                        document_hash TEXT NOT NULL,
                        page_index INTEGER NOT NULL,
                        page_count INTEGER NOT NULL,
                        percentage REAL NOT NULL,
                        updated_at INTEGER NOT NULL,
                        pending_sync INTEGER NOT NULL,
                        locator TEXT,
                        PRIMARY KEY(account_key, book_id, format)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO reading_progress_new (
                        account_key, book_id, format, document_hash, page_index, page_count,
                        percentage, updated_at, pending_sync, locator
                    )
                    SELECT account_key, book_id, 'PDF', document_hash, page_index, page_count,
                           percentage, updated_at, pending_sync, NULL
                    FROM reading_progress
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE reading_progress")
                db.execSQL("ALTER TABLE reading_progress_new RENAME TO reading_progress")
            }
        }

        // EPUB rows written before percentage-based sync stored timestamps in
        // milliseconds while every other revision uses seconds; normalize them
        // so conflict resolution compares comparable values.
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    UPDATE reading_progress
                    SET updated_at = updated_at / 1000
                    WHERE updated_at > 10000000000
                    """.trimIndent(),
                )
            }
        }
    }
}
