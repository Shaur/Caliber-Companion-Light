package org.home.ccl.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

/** Home-screen widget: one book's cover (title optional); tapping opens the book for reading. */
class BookWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        BookWidgetUpdater.update(context, appWidgetIds)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val store = BookWidgetUpdater.store(context)
        appWidgetIds.forEach { store.remove(it) }
    }
}
