package org.home.ccl.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity

@Entity(
    tableName = "reading_progress",
    primaryKeys = ["account_key", "book_id", "format"],
)
data class ReadingProgressEntity(
    @ColumnInfo(name = "account_key")
    val accountKey: String,
    @ColumnInfo(name = "book_id")
    val bookId: Int,
    @ColumnInfo(name = "format", defaultValue = "PDF")
    val format: String = "PDF",
    @ColumnInfo(name = "document_hash")
    val documentHash: String,
    @ColumnInfo(name = "page_index")
    val pageIndex: Int,
    @ColumnInfo(name = "page_count")
    val pageCount: Int,
    @ColumnInfo(name = "percentage")
    val percentage: Double,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "pending_sync")
    val pendingSync: Boolean,
    @ColumnInfo(name = "locator")
    val locator: String? = null,
)
