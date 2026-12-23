package org.home.ccl.feature.reader

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies the paged PDF viewer: edge tap zones turn pages (center toggles
 * the controls), and the pager reports the settled page back to the caller.
 * Uses a generated three-page PDF, so no account or network is involved.
 */
@RunWith(AndroidJUnit4::class)
class PdfPageViewerTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun edgeTapZonesTurnPagesAndCenterTogglesControls() = runBlocking {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val pdf = writeGeneratedPdf(context, pages = 3)
        var controlsToggled = 0
        var currentPage by mutableIntStateOf(0)

        composeRule.setContent {
            MaterialTheme {
                PdfPageViewer(
                    file = pdf,
                    currentPage = currentPage,
                    autoCrop = false,
                    continuous = false,
                    rightToLeft = false,
                    onTap = { controlsToggled++ },
                    onRequestPage = { requested -> currentPage = requested.coerceIn(0, 2) },
                    onPageChanged = { page, _ -> currentPage = page },
                    onDocumentOpened = { },
                    onError = { },
                )
            }
        }

        // First page rendered.
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithContentDescription(
                pageLabel(1), substring = true, useUnmergedTree = true,
            ).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        composeRule.onAllNodesWithContentDescription(
            pageLabel(1), substring = true, useUnmergedTree = true,
        ).onFirst().assertExists()

        // Right edge -> next page (rendered from the neighbor prefetch cache).
        composeRule.onNodeWithTag("pdfPager").performTouchInput {
            click(percentOffset(0.97f, 0.5f))
        }
        composeRule.waitUntil(timeoutMillis = 15_000) { currentPage == 1 }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription(
            pageLabel(2), substring = true, useUnmergedTree = true,
        ).onFirst().assertExists()
        assertEquals(1, currentPage)

        // Left edge -> back to the first page.
        composeRule.onNodeWithTag("pdfPager").performTouchInput {
            click(percentOffset(0.15f, 0.5f))
        }
        composeRule.waitUntil(timeoutMillis = 15_000) { currentPage == 0 }
        composeRule.waitForIdle()

        // Center tap toggles the controls and does not turn the page.
        composeRule.onNodeWithTag("pdfPager").performTouchInput {
            click(percentOffset(0.5f, 0.5f))
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { controlsToggled > 0 }
        assertEquals(0, currentPage)
    }


    @Test
    fun rightToLeftFlipsTheForwardTapZone() = runBlocking {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val pdf = writeGeneratedPdf(context, pages = 3)
        var controlsToggled = 0
        var currentPage = 0

        composeRule.setContent {
            MaterialTheme {
                PdfPageViewer(
                    file = pdf,
                    currentPage = 0,
                    autoCrop = false,
                    continuous = false,
                    rightToLeft = true,
                    onTap = { controlsToggled++ },
                    onRequestPage = { requested -> currentPage = requested.coerceIn(0, 2) },
                    onPageChanged = { page, _ -> currentPage = page },
                    onDocumentOpened = { },
                    onError = { },
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithContentDescription(
                pageLabel(1), substring = true, useUnmergedTree = true,
            ).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }

        // In right-to-left mode the right edge is the backward zone; at the
        // first page it falls through to the controls toggle.
        composeRule.onNodeWithTag("pdfPager").performTouchInput {
            click(percentOffset(0.97f, 0.5f))
        }
        composeRule.waitUntil(timeoutMillis = 5_000) { controlsToggled > 0 }
        assertEquals(0, currentPage)

        // The left edge is the forward zone and must open page two.
        composeRule.onNodeWithTag("pdfPager").performTouchInput {
            click(percentOffset(0.15f, 0.5f))
        }
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithContentDescription(
                pageLabel(2), substring = true, useUnmergedTree = true,
            ).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        assertEquals(1, currentPage)
        assertTrue(controlsToggled >= 1)
    }

    private fun pageLabel(page: Int): String {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resId = context.resources.getIdentifier("reader_page_description", "string", context.packageName)
        return context.getString(resId, page)
    }

    /** Builds a minimal, valid three-tone PDF so every page renders uniquely. */
    private fun writeGeneratedPdf(context: Context, pages: Int): File {
        val file = File(context.cacheDir, "tap-zones-test.pdf")
        file.writeBytes(buildPdfBytes(pages))
        return file
    }

    private fun buildPdfBytes(pages: Int): ByteArray {
        val objects = mutableListOf<String>()
        val kids = (0 until pages).joinToString(" ") { index -> "${3 + index * 2} 0 R" }
        objects += "<< /Type /Catalog /Pages 2 0 R >>"
        objects += "<< /Type /Pages /Kids [$kids] /Count $pages >>"
        for (page in 0 until pages) {
            val shade = 0.1 + page * (0.7 / pages.coerceAtLeast(1))
            val content = "%.2f %.2f %.2f rg 10 10 180 180 re f".format(shade, shade, shade)
            objects += "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 200 283] /Contents ${4 + page * 2} 0 R >>"
            objects += "<< /Length ${content.length} >>\nstream\n$content\nendstream"
        }

        val out = ByteArrayOutputStream()
        var offset = 0
        val offsets = mutableListOf<Int>()
        fun write(text: String) {
            val bytes = text.toByteArray(Charsets.ISO_8859_1)
            out.write(bytes)
            offset += bytes.size
        }

        write("%PDF-1.4\n")
        objects.forEachIndexed { index, body ->
            offsets += offset
            write("${index + 1} 0 obj\n$body\nendobj\n")
        }
        val xrefOffset = offset
        write("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { entryOffset ->
            write("%010d 00000 n \n".format(entryOffset))
        }
        write("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        return out.toByteArray()
    }
}
