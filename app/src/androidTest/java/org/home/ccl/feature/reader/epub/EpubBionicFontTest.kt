package org.home.ccl.feature.reader.epub

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.home.ccl.data.epub.EpubReaderRepository
import org.home.ccl.domain.model.EpubFont
import org.home.ccl.domain.model.EpubReaderSettings

/**
 * End-to-end check of the Bionic Reading font choice: the publication opened
 * through [EpubReaderRepository] must serve bolded HTML while BIONIC is
 * selected and the publisher's markup again once it is switched off. This
 * exercises the container wrapper installed on the publication builder, the
 * per-read flag, and the cache invalidation on toggle.
 */
@RunWith(AndroidJUnit4::class)
class EpubBionicFontTest {
    private val bold = "<span style=\"font-weight:700\">"

    @Test
    fun bionicFontBoldsResourcesAndPublisherRestoresThem() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = TestEpub.write(context, name = "bionic-test.epub")
        val repository = EpubReaderRepository(context)

        val session = repository.open(
            accountKey = "account",
            bookId = 1,
            file = file,
            locatorJson = null,
            restorePercentage = null,
            settings = EpubReaderSettings(font = EpubFont.BIONIC),
        )
        try {
            val resource = requireNotNull(session.publication.get(session.publication.readingOrder.first()))
            val bionicHtml = resource.read().getOrNull()?.toString(Charsets.UTF_8) ?: error("chapter not readable")
            assertTrue("expected bold spans in: $bionicHtml", bionicHtml.contains(bold))
            assertTrue("html: $bionicHtml", bionicHtml.contains("${bold}Rota</span>tion"))
            // Readium may run the publication hook twice; a second wrapper would nest spans.
            assertFalse("nested bold spans: $bionicHtml", bionicHtml.contains("</span><span style=\"font-weight:700\"><span"))
            assertFalse("raw text must be bolded", bionicHtml.contains("<p>Rotation regression"))

            // Switching the font must invalidate the transformed document.
            session.font = EpubFont.PUBLISHER
            val publisherHtml = resource.read().getOrNull()?.toString(Charsets.UTF_8) ?: error("chapter not readable")
            assertFalse("publisher markup must be restored: $publisherHtml", publisherHtml.contains(bold))
            assertTrue(publisherHtml.contains("<p>Chapter One paragraph 1."))

            // And back on again.
            session.font = EpubFont.BIONIC
            val again = resource.read().getOrNull()?.toString(Charsets.UTF_8) ?: error("chapter not readable")
            assertTrue(again.contains(bold))
        } finally {
            repository.close(session)
        }
    }

    @Test
    fun plainResourcesAreServedUnchangedForPublisherFont() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = TestEpub.write(context, name = "publisher-test.epub")
        val repository = EpubReaderRepository(context)
        val session = repository.open(
            accountKey = "account",
            bookId = 2,
            file = file,
            locatorJson = null,
            restorePercentage = null,
            settings = EpubReaderSettings(font = EpubFont.PUBLISHER),
        )
        try {
            val resource = requireNotNull(session.publication.get(session.publication.readingOrder.first()))
            val html = resource.read().getOrNull()?.toString(Charsets.UTF_8) ?: error("chapter not readable")
            assertFalse(html.contains(bold))
        } finally {
            repository.close(session)
        }
    }
}
