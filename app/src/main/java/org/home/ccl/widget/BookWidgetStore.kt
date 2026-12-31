package org.home.ccl.widget

import android.content.SharedPreferences
import androidx.core.content.edit
import org.home.ccl.domain.model.BookFormat

/** Key-value persistence behind the store; SharedPreferences in the app, a map in tests. */
interface KeyValueStorage {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
    fun keys(): Set<String>
}

class PrefsKeyValueStorage(private val prefs: SharedPreferences) : KeyValueStorage {
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) = prefs.edit { putString(key, value) }
    override fun remove(key: String) = prefs.edit { remove(key) }
    override fun keys(): Set<String> = prefs.all.keys
}

/** One widget = one book. Keys are prefixed with the appWidgetId so they can be listed and cleared. */
class BookWidgetStore(private val storage: KeyValueStorage) {
    fun save(spec: BookWidgetSpec) {
        val p = prefix(spec.appWidgetId)
        storage.putString(p + BOOK_ID, spec.bookId.toString())
        storage.putString(p + TITLE, spec.title)
        storage.putString(p + FORMAT, spec.format.name)
        storage.putString(p + FILE_PATH, spec.filePath)
        storage.putString(p + COVER_URL, spec.coverUrl.orEmpty())
        storage.putString(p + SHOW_TITLE, spec.showTitle.toString())
    }

    fun load(appWidgetId: Int): BookWidgetSpec? {
        val p = prefix(appWidgetId)
        val bookId = storage.getString(p + BOOK_ID)?.toIntOrNull() ?: return null
        val format = storage.getString(p + FORMAT)?.let { name -> BookFormat.entries.firstOrNull { it.name == name } } ?: return null
        return BookWidgetSpec(
            appWidgetId = appWidgetId,
            bookId = bookId,
            title = storage.getString(p + TITLE).orEmpty(),
            format = format,
            filePath = storage.getString(p + FILE_PATH).orEmpty(),
            coverUrl = storage.getString(p + COVER_URL)?.takeIf { it.isNotEmpty() },
            showTitle = storage.getString(p + SHOW_TITLE) != "false",
        )
    }

    fun remove(appWidgetId: Int) {
        val p = prefix(appWidgetId)
        listOf(BOOK_ID, TITLE, FORMAT, FILE_PATH, COVER_URL, SHOW_TITLE).forEach { storage.remove(p + it) }
    }

    /** Ids that have a book configured. */
    fun configuredIds(): List<Int> = storage.keys()
        .filter { it.endsWith(".$BOOK_ID") }
        .mapNotNull { key -> key.removeSuffix(".$BOOK_ID").removePrefix(PREFIX).toIntOrNull() }

    private fun prefix(appWidgetId: Int) = "$PREFIX$appWidgetId."

    private companion object {
        const val PREFIX = "widget."
        const val BOOK_ID = "book_id"
        const val TITLE = "title"
        const val FORMAT = "format"
        const val FILE_PATH = "file_path"
        const val COVER_URL = "cover_url"
        const val SHOW_TITLE = "show_title"
    }
}
