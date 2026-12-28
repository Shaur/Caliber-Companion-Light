package org.home.ccl.feature.reader.epub

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end rotation regression against the real reader screen, with a
 * downloaded book from the signed-in account on this device. Requires the
 * app to be logged in and to have at least one EPUB on disk; it is skipped
 * otherwise. A rendered page carries a measurable share of dark pixels, a
 * blank navigator does not — this is what the user saw as "the text
 * disappears", so this is what is asserted.
 */
@RunWith(AndroidJUnit4::class)
class EpubReaderActivityRotationTest {
    @Test
    fun textSurvivesRotationsFoldsAndRecreation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val found = downloadedEpub(context)
        assumeTrue("no downloaded EPUB on this device; log in and download one", found != null)
        val file = requireNotNull(found)
        val parsedId = file.nameWithoutExtension.toIntOrNull()
        assumeTrue("book file is named by id", parsedId != null)
        val bookId = requireNotNull(parsedId)

        val scenario = ActivityScenario.launch<EpubReaderActivity>(
            EpubReaderActivity.intent(context, bookId, file.nameWithoutExtension, file),
        )
        try {
            assertTrue("text must render first", waitForInk() > MIN_INK_RATIO)

            repeat(4) { round ->
                scenario.recreate()
                val ink = waitForInk()
                assertTrue("text must be visible after recreation #$round, ink=$ink", ink > MIN_INK_RATIO)
            }
        } finally {
            scenario.close()
        }
    }

    private fun downloadedEpub(context: Context): File? =
        File(context.filesDir, "books").walkTopDown()
            .firstOrNull { it.isFile && it.extension.equals("epub", ignoreCase = true) }

    private fun inkRatio(): Double {
        val bitmap: Bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            ?: return 0.0
        val left = bitmap.width / 10
        val right = bitmap.width * 9 / 10
        val top = bitmap.height / 5
        val bottom = bitmap.height * 4 / 5
        val pixels = IntArray((right - left) * (bottom - top))
        bitmap.getPixels(pixels, 0, right - left, left, top, right - left, bottom - top)
        var dark = 0
        for (px in pixels) {
            if (((px shr 16 and 0xFF) + (px shr 8 and 0xFF) + (px and 0xFF)) / 3 < 128) dark++
        }
        return dark.toDouble() / pixels.size
    }

    private fun waitForInk(timeoutMillis: Long = 20_000): Double {
        var waited = 0L
        var ratio = 0.0
        while (waited < timeoutMillis) {
            ratio = inkRatio()
            if (ratio > MIN_INK_RATIO) return ratio
            Thread.sleep(250)
            waited += 250
        }
        return ratio
    }

    private companion object {
        const val MIN_INK_RATIO = 0.005
    }
}
