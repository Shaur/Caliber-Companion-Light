package org.home.ccl.widget

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.home.ccl.R
import org.home.ccl.CclApplication
import org.home.ccl.domain.model.BookFormat
import org.home.ccl.domain.model.parseBookFileName
import org.home.ccl.feature.reader.epub.TestEpub
import org.home.ccl.feature.reader.epub.EpubReaderActivity
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end: binds a real widget id, lets the provider render it into an AppWidgetHostView,
 * checks that something is drawn, and that the tap PendingIntent opens the EPUB reader.
 * Skipped only without the bind grant
 * (`adb shell appwidget grantbind --package org.home.ccl`).
 */
@RunWith(AndroidJUnit4::class)
class BookWidgetRenderTest {
    @Test
    fun rendersAndTapOpensReader(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // A generated EPUB keeps the test independent of a logged-in session or a downloaded book.
        val book = TestEpub.write(context, "widget-test.epub")
        // When a downloaded book exists, use its real title and cover so the Coil path is exercised too.
        val downloaded = File(context.filesDir, "books").walkTopDown()
            .firstOrNull { it.isFile && it.extension.equals("epub", ignoreCase = true) }
            ?.let { parseBookFileName(it.name) }
        val details = downloaded?.let { (id, _) ->
            runCatching { (context.applicationContext as CclApplication).container.catalogRepository.getBook(id) }.getOrNull()
        }

        val manager = AppWidgetManager.getInstance(context)
        val host = AppWidgetHost(context, HOST_ID)
        val id = host.allocateAppWidgetId()
        try {
            assumeTrue(
                "widget bind not allowed: run `adb shell appwidget grantbind --package org.home.ccl`",
                manager.bindAppWidgetIdIfAllowed(id, BookWidgetUpdater.provider(context)),
            )
            val spec = BookWidgetSpec(
                appWidgetId = id, bookId = 12, title = details?.title ?: "Widget test book", format = BookFormat.EPUB,
                filePath = book.absolutePath, coverUrl = details?.coverUrl, showTitle = true,
            )
            BookWidgetUpdater.store(context).save(spec)
            manager.updateAppWidget(id, BookWidgetUpdater.renderWithCover(context, spec))
            val hostView = host.createView(context, id, manager.getAppWidgetInfo(id))

            ActivityScenario.launch(WidgetHostTestActivity::class.java).use { scenario ->
                scenario.onActivity { it.show(hostView) }
                // The cover arrives asynchronously through Coil: poll until the view is painted and,
                // when a cover is expected, until "colourful" pixels (neither background, nor white, nor grey) show up.
                var painted = 0.0
                var colourful = 0.0
                val deadline = System.currentTimeMillis() + 8_000
                while (System.currentTimeMillis() < deadline) {
                    Thread.sleep(500)
                    painted = paintedFraction()
                    colourful = colourfulFraction()
                    if (painted > 0.1 && (spec.coverUrl == null || colourful > 0.05)) break
                }
                dump(hostView, spec.title)
                assertTrue("cover must be visible (painted=$painted)", painted > 0.1)
                if (spec.coverUrl != null) {
                    assertTrue("cover must be loaded (colourful=$colourful)", colourful > 0.05)
                }
                val title = hostView.findViewById<android.widget.TextView>(R.id.widget_title)
                assertTrue("title must be shown", title.visibility == android.view.View.VISIBLE && title.text == spec.title)
            }

            val monitor = instrumentation.addMonitor(EpubReaderActivity::class.java.name, null, false)
            BookWidgetUpdater.openIntent(context, spec).send()
            val opened = monitor.waitForActivityWithTimeout(10_000)
            assertNotNull("tapping the widget must open the EPUB reader", opened)
            instrumentation.removeMonitor(monitor)
            (opened as? EpubReaderActivity)?.finish()
            book.delete()
        } finally {
            val store = BookWidgetUpdater.store(context)
            store.remove(id)
            // Leftovers of runs that died before their cleanup: configured ids no launcher has bound.
            val bound = manager.getAppWidgetIds(BookWidgetUpdater.provider(context)).toSet()
            store.configuredIds().filter { it !in bound }.forEach { store.remove(it) }
            host.deleteAppWidgetId(id)
            host.deleteHost()
        }
    }

    /** Share of pixels in the screen centre that are neither the widget background, nor white, nor grey. */
    private fun colourfulFraction(): Double {
        val bitmap: Bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return 0.0
        val left = bitmap.width / 4; val right = bitmap.width * 3 / 4
        val top = bitmap.height / 4; val bottom = bitmap.height * 3 / 4
        val pixels = IntArray((right - left) * (bottom - top))
        bitmap.getPixels(pixels, 0, right - left, left, top, right - left, bottom - top)
        var colourful = 0
        for (px in pixels) {
            val r = px shr 16 and 0xFF; val g = px shr 8 and 0xFF; val b = px and 0xFF
            val max = maxOf(r, g, b); val min = minOf(r, g, b)
            val grey = max - min < 30                      // white, black scrim, status icons
            val background = kotlin.math.abs(r - 0x67) + kotlin.math.abs(g - 0x50) + kotlin.math.abs(b - 0xA4) < 60
            if (!grey && !background) colourful++
        }
        return colourful.toDouble() / pixels.size
    }

    /** Screenshot + view size + title visibility, for post-mortems: external files/probe/. */
    private fun dump(view: android.view.View, title: String) {
        val dir = java.io.File(instrumentationContext().getExternalFilesDir(null), "probe").apply { mkdirs() }
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { bitmap ->
            java.io.File(dir, "widget.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val textView = view.findViewById<android.widget.TextView>(R.id.widget_title)
        java.io.File(dir, "widget-view.txt").writeText(
            "host=${view.width}x${view.height} title=${textView?.text} titleVisible=${textView?.visibility} titleSize=${textView?.width}x${textView?.height}\n",
        )
    }

    private fun instrumentationContext(): Context = InstrumentationRegistry.getInstrumentation().targetContext

    /** Share of non-white pixels in the centre of the screen; the host paints a flat colour, so
     * transparent widget areas count as unpainted. */
    private fun paintedFraction(): Double {
        val bitmap: Bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return 0.0
        val left = bitmap.width / 4; val right = bitmap.width * 3 / 4
        val top = bitmap.height / 4; val bottom = bitmap.height * 3 / 4
        val pixels = IntArray((right - left) * (bottom - top))
        bitmap.getPixels(pixels, 0, right - left, left, top, right - left, bottom - top)
        var painted = 0
        for (px in pixels) {
            val r = px shr 16 and 0xFF; val g = px shr 8 and 0xFF; val b = px and 0xFF
            if (r < 250 || g < 250 || b < 250) painted++
        }
        return painted.toDouble() / pixels.size
    }

    private companion object { const val HOST_ID = 4242 }
}
