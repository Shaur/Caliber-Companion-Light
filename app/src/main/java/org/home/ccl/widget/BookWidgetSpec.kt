package org.home.ccl.widget

import org.home.ccl.domain.model.BookFormat

/** Everything the widget needs to draw a book and open it; stored per appWidgetId. */
data class BookWidgetSpec(
    val appWidgetId: Int,
    val bookId: Int,
    val title: String,
    val format: BookFormat,
    val filePath: String,
    val coverUrl: String?,
    val showTitle: Boolean,
)
