package org.home.ccl.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.widget.RemoteViews
import coil.imageLoader
import coil.size.Scale
import coil.request.ImageRequest
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.home.ccl.MainActivity
import org.home.ccl.R
import org.home.ccl.domain.model.BookFormat
import org.home.ccl.feature.reader.epub.EpubReaderActivity

/**
 * Builds the widget's RemoteViews and loads the cover. Covers come through the app's Coil
 * image loader (same cookies and disk cache as the catalog), so a cover cached while browsing
 * shows up even offline; without a cover the app icon placeholder is used.
 */
object BookWidgetUpdater {
    private const val COVER_CORNER_DP = 16f

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private const val PREFS = "book_widgets"

    fun update(context: Context, appWidgetIds: IntArray) {
        val store = store(context)
        val manager = AppWidgetManager.getInstance(context)
        for (id in appWidgetIds) {
            val spec = store.load(id) ?: continue
            manager.updateAppWidget(id, render(context, spec))
            scope.launch { manager.updateAppWidget(id, renderWithCover(context, spec)) }
        }
    }

    fun updateNow(context: Context, spec: BookWidgetSpec) {
        val manager = AppWidgetManager.getInstance(context)
        manager.updateAppWidget(spec.appWidgetId, render(context, spec))
        scope.launch { manager.updateAppWidget(spec.appWidgetId, renderWithCover(context, spec)) }
    }

    fun store(context: Context): BookWidgetStore =
        BookWidgetStore(PrefsKeyValueStorage(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)))

    /** Draws the widget with the placeholder cover; safe to call from any thread. */
    fun render(context: Context, spec: BookWidgetSpec): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.book_widget)
        views.setTextViewText(R.id.widget_title, spec.title)
        views.setViewVisibility(R.id.widget_title, if (spec.showTitle) android.view.View.VISIBLE else android.view.View.GONE)
        views.setContentDescription(R.id.widget_cover, spec.title)
        views.setImageViewResource(R.id.widget_cover, R.drawable.ic_widget_book)
        views.setOnClickPendingIntent(R.id.widget_root, openIntent(context, spec))
        return views
    }

    /** Same as [render], then swaps in the cover bitmap once Coil has fetched it (background). */
    suspend fun renderWithCover(context: Context, spec: BookWidgetSpec): RemoteViews {
        val views = render(context, spec)
        loadCover(context, spec.coverUrl)?.let { views.setImageViewBitmap(R.id.widget_cover, it) }
        return views
    }

    private suspend fun loadCover(context: Context, coverUrl: String?): Bitmap? {
        if (coverUrl.isNullOrBlank()) return null
        val request = ImageRequest.Builder(context)
            .data(coverUrl)
            .size(512)
            .scale(Scale.FIT)          // mirror the ImageView's fitCenter: keep the cover's aspect
            .allowHardware(false)
            .build()
        val bitmap = runCatching {
            (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
        }.getOrNull() ?: return null
        // RemoteViews cannot clip, so the corners are rounded in the bitmap itself. Coil's own
        // RoundedCornersTransformation crops non-square inputs to a square, hence this one.
        val radius = COVER_CORNER_DP * context.resources.displayMetrics.density
        return bitmap.roundedCorners(radius)
    }

    private fun Bitmap.roundedCorners(radius: Float): Bitmap {
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val path = Path().apply {
            addRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, Path.Direction.CW)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(this@roundedCorners, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        canvas.drawPath(path, paint)
        return output
    }

    fun openIntent(context: Context, spec: BookWidgetSpec): PendingIntent {
        val file = File(spec.filePath)
        val fileExists = file.isFile && file.length() > 0L
        val intent = if (fileExists && spec.format == BookFormat.EPUB) {
            EpubReaderActivity.intent(context, spec.bookId, spec.title, file)
        } else {
            MainActivity.openBookIntent(context, spec.bookId, spec.title, spec.filePath, spec.format)
        }
        return PendingIntent.getActivity(
            context,
            spec.appWidgetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun provider(context: Context): ComponentName = ComponentName(context, BookWidgetProvider::class.java)
}
