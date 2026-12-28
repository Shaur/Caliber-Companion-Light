package org.home.ccl.data.epub

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.home.ccl.core.epub.BionicReading
import org.home.ccl.domain.model.EpubFont
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.data.ReadError
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.Url

/**
 * Wraps a publication container so that HTML resources are transformed by
 * [BionicReading] before Readium injects its own scripts and paginates.
 * Doing this at the resource level (rather than via JavaScript after load)
 * keeps Readium's pagination consistent with the modified DOM, so the end
 * of a chapter is never cut off.
 *
 * The transform is switched on and off through [enabled], which is read on
 * every read so toggling the setting and reloading the current resource is
 * enough to apply it.
 */
class BionicContainer(
    val delegate: Container<Resource>,
    private val enabled: () -> Boolean,
) : Container<Resource> by delegate {
    override fun get(url: Url): Resource? = delegate.get(url)?.let { BionicResource(it, enabled) }
}

/**
 * Installs the Bionic Reading wrapper on a publication builder. Idempotent:
 * Readium may invoke the `onCreatePublication` hook more than once, and a
 * second wrapper around the first would transform every document twice.
 */
fun Publication.Builder.withBionicReading(enabled: () -> Boolean): Publication.Builder = apply {
    val base = (container as? BionicContainer)?.delegate ?: container
    container = BionicContainer(base, enabled)
}

/** Thread-safe font choice shared by the session and the container wrapper. */
class FontSetting(@Volatile var value: EpubFont)

private class BionicResource(
    private val delegate: Resource,
    private val enabled: () -> Boolean,
) : Resource by delegate {
    private val mutex = Mutex()
    private var cachedDocument: CachedDocument? = null

    private class CachedDocument(val bionic: Boolean, val bytes: ByteArray)

    override suspend fun read(range: LongRange?): Try<ByteArray, ReadError> =
        document().map { bytes -> if (range == null) bytes else slice(bytes, range) }

    override suspend fun length(): Try<Long, ReadError> = document().map { it.size.toLong() }

    /** Reads the whole document, applying the transform when it is enabled. */
    private suspend fun document(): Try<ByteArray, ReadError> {
        val bionic = enabled()
        mutex.withLock {
            val cached = cachedDocument
            if (cached != null && cached.bionic == bionic) return@withLock Try.success(cached.bytes)
        }
        return delegate.read().map { bytes ->
            val transformed = if (bionic && BionicReading.looksLikeHtml(bytes)) {
                BionicReading.transformBytes(bytes)
            } else {
                bytes
            }
            cachedDocument = CachedDocument(bionic, transformed)
            transformed
        }
    }

    private fun slice(bytes: ByteArray, range: LongRange): ByteArray {
        if (range.isEmpty()) return ByteArray(0)
        val from = range.first.coerceIn(0, bytes.size.toLong()).toInt()
        val to = (range.last + 1).coerceIn(from.toLong(), bytes.size.toLong()).toInt()
        return if (from == 0 && to == bytes.size) bytes else bytes.copyOfRange(from, to)
    }
}
