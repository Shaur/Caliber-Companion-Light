@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package org.home.ccl.data.epub

import android.content.Context
import android.util.Log
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.home.ccl.R
import org.home.ccl.core.LocalizedException
import org.home.ccl.domain.model.EpubReaderSettings
import org.home.ccl.domain.model.EpubReaderTheme
import org.json.JSONObject
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.epub.css.Length
import org.readium.r2.navigator.epub.css.RsProperties
import org.readium.r2.navigator.epub.css.ColCount as ReadiumColCount
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.util.asset.Asset
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import org.home.ccl.domain.model.EpubFont
import org.readium.r2.navigator.preferences.Theme as ReadiumTheme

class EpubReaderRepository(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val httpClient = DefaultHttpClient()
    private val assetRetriever = AssetRetriever(appContext.contentResolver, httpClient)
    private val publicationOpener = PublicationOpener(
        DefaultPublicationParser(appContext, httpClient, assetRetriever, null),
    )
    private val openMutex = Mutex()

    @Volatile
    var activeSession: EpubReaderSession? = null
        private set

    suspend fun open(
        accountKey: String,
        bookId: Int,
        file: File,
        locatorJson: String?,
        restorePercentage: Double?,
        settings: EpubReaderSettings,
    ): EpubReaderSession = openMutex.withLock {
        val key = EpubReaderSessionKey(accountKey, bookId, file.absolutePath)
        activeSession?.takeIf { it.key == key }?.let { session ->
            session.preferences = settings.toReadiumPreferences()
            session.font = settings.font
            return@withLock session
        }

        activeSession?.close()
        activeSession = null
        withContext(Dispatchers.IO) {
            val asset = assetRetriever.retrieve(file).getOrNull()
                ?: throw LocalizedException(R.string.error_epub_open)
            try {
                // The Bionic Reading flag must exist before the publication is built,
                // because the container wrapper reads it on every resource access.
                val font = FontSetting(settings.font)
                val publication = publicationOpener
                    .open(
                        asset,
                        allowUserInteraction = false,
                        onCreatePublication = {
                            withBionicReading { font.value == EpubFont.BIONIC }
                        },
                    )
                    .onFailure { error -> Log.w(TAG, "EPUB could not be opened: $error") }
                    .getOrNull()
                    ?: throw LocalizedException(R.string.error_epub_open)
                val initialLocator = locatorJson?.let(::parseLocator)
                    ?: restorePercentage?.let { nearestLocator(publication, it) }
                EpubReaderSession(
                    key = key,
                    asset = asset,
                    publication = publication,
                    initialLocator = initialLocator,
                    preferences = settings.toReadiumPreferences(),
                    fontSetting = font,
                ).also { activeSession = it }
            } catch (error: CancellationException) {
                asset.close()
                throw error
            } catch (error: Exception) {
                asset.close()
                if (error is LocalizedException) throw error
                Log.w(TAG, "EPUB could not be opened", error)
                throw LocalizedException(R.string.error_epub_open)
            }
        }
    }

    fun close(session: EpubReaderSession) {
        if (activeSession === session) {
            activeSession = null
            session.close()
        }
    }

    private fun parseLocator(value: String): Locator? = try {
        Locator.fromJSON(JSONObject(value))
    } catch (_: Exception) {
        null
    }

    /**
     * Percentage-based restoration: picks the Readium position closest to the
     * synced progress. Used when the stored locator is missing or stale (for
     * example after a remote revision won conflict resolution).
     */
    private suspend fun nearestLocator(publication: Publication, percentage: Double): Locator? {
        val target = percentage.coerceIn(0.0, 1.0)
        return publication.positions().minByOrNull { locator ->
            val progression = locator.locations.totalProgression ?: return@minByOrNull Double.MAX_VALUE
            kotlin.math.abs(progression - target)
        }
    }
}

data class EpubReaderSessionKey(
    val accountKey: String,
    val bookId: Int,
    val filePath: String,
)

class EpubReaderSession(
    val key: EpubReaderSessionKey,
    private val asset: Asset,
    val publication: Publication,
    @Volatile var initialLocator: Locator?,
    @Volatile var preferences: EpubPreferences,
    private val fontSetting: FontSetting,
) {
    /** Current font choice; BIONIC is applied by the container wrapper on the next resource read. */
    var font: EpubFont
        get() = fontSetting.value
        set(value) {
            fontSetting.value = value
        }

    @Volatile
    private var closed = false

    /**
     * Builds the navigator factory for this session.
     *
     * Column count and line length go through [RsProperties], not preferences:
     * Readium honours the user's column preference only above a `60em` media
     * threshold, so an unfolded Fold (~850 CSS px) silently fell back to one
     * column. RS properties are injected inline with `!important` and take
     * effect on any screen. The column width must be set as well: with both
     * count and width present a browser lays out `min(count, width/column-width)`
     * columns, and Readium's 45em floor fits only once into an unfolded Fold.
     * The line length is lifted so that the body fills the column; page
     * margins are then controlled solely by the margin presets, in pixels,
     * independent of the font size.
     */
    fun createFragmentFactory(
        listener: EpubNavigatorFragment.Listener,
        columns: ReadiumColCount,
    ) = EpubNavigatorFactory(publication).createFragmentFactory(
        initialLocator = initialLocator,
        paginationListener = null,
        initialPreferences = preferences,
        listener = listener,
        configuration = EpubNavigatorFragment.Configuration(
            readiumCssRsProperties = RsProperties(
                colCount = columns,
                colWidth = Length.Px(COLUMN_MIN_WIDTH_PX),
                maxLineLength = Length.Rem(UNRESTRICTED_LINE_LENGTH_REM),
            ),
        ),
    )

    fun close() {
        if (closed) return
        closed = true
        publication.close()
        asset.close()
    }
}

fun EpubReaderSettings.toReadiumPreferences(): EpubPreferences = EpubPreferences(
    scroll = continuousScroll,
    fontSize = fontSize,
    // Readium ignores lineHeight while publisher styles are on, so an explicit
    // line height implies overriding them; null keeps the publisher's value.
    lineHeight = lineHeight,
    publisherStyles = lineHeight == null,
    pageMargins = pageMargins,
    theme = when (theme) {
        EpubReaderTheme.LIGHT -> ReadiumTheme.LIGHT
        EpubReaderTheme.DARK -> ReadiumTheme.DARK
        EpubReaderTheme.SEPIA -> ReadiumTheme.SEPIA
    },
)

private const val TAG = "EpubReader"

/** Larger than any Android screen at any supported font size: effectively "no line length cap". */
internal const val UNRESTRICTED_LINE_LENGTH_REM = 200.0

/** Narrowest column Readium may lay out; two of them fit an unfolded Fold (~850 dp). */
internal const val COLUMN_MIN_WIDTH_PX = 320.0
