@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package org.home.ccl.data.epub

import android.content.Context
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
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.util.asset.Asset
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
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
            return@withLock session
        }

        activeSession?.close()
        activeSession = null
        withContext(Dispatchers.IO) {
            val asset = assetRetriever.retrieve(file).getOrNull()
                ?: throw LocalizedException(R.string.error_epub_open)
            try {
                val publication = publicationOpener.open(asset, allowUserInteraction = false).getOrNull()
                    ?: throw LocalizedException(R.string.error_epub_open)
                val initialLocator = locatorJson?.let(::parseLocator)
                    ?: restorePercentage?.let { nearestLocator(publication, it) }
                EpubReaderSession(
                    key = key,
                    asset = asset,
                    publication = publication,
                    initialLocator = initialLocator,
                    preferences = settings.toReadiumPreferences(),
                ).also { activeSession = it }
            } catch (error: CancellationException) {
                asset.close()
                throw error
            } catch (error: Exception) {
                asset.close()
                if (error is LocalizedException) throw error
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
) {
    @Volatile
    private var closed = false

    fun createFragmentFactory(
        listener: EpubNavigatorFragment.Listener,
    ) = EpubNavigatorFactory(publication).createFragmentFactory(
        initialLocator = initialLocator,
        paginationListener = null,
        initialPreferences = preferences,
        listener = listener,
        configuration = EpubNavigatorFragment.Configuration(),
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
    theme = when (theme) {
        EpubReaderTheme.LIGHT -> ReadiumTheme.LIGHT
        EpubReaderTheme.DARK -> ReadiumTheme.DARK
        EpubReaderTheme.SEPIA -> ReadiumTheme.SEPIA
    },
)
