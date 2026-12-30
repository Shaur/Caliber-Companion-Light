package org.home.ccl.data.sync

import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class RemoteReadingProgress(
    val document: String,
    val pageIndex: Int?,
    val percentage: Double?,
    val timestamp: Long,
    val deviceId: String?,
    /** Exact Readium Locator JSON from another CCL, when the progress text carries one. */
    val locatorJson: String? = null,
)

enum class ReadingSyncStatus {
    RESOLVING,
    SYNCED,
    PENDING,
    UNAVAILABLE,
}

data class InitialReadingProgress(
    val accountKey: String,
    val documentHash: String,
    val pageIndex: Int,
    val percentage: Double?,
    val usePercentage: Boolean = false,
    val locatorJson: String? = null,
    val status: ReadingSyncStatus,
)

enum class PushResult {
    SUCCESS,
    RETRY,
    FAILURE,
}

/**
 * KOSync progress text for EPUB books.
 *
 * CCL writes a small JSON record carrying the exact Readium Locator, so another CCL
 * device restores the same text location instead of the nearest position by percentage:
 * `{"ccl":1,"pct":34.5,"loc":{...locator...}}`. The record's `percentage` field is still
 * sent, so a client that cannot read the record — an older CCL, KOReader — restores the
 * nearest position, and a legacy bare percentage (`"34.5"`) from such a client is still
 * accepted when it wins the timestamp check.
 */
fun epubProgressText(percentage: Double, locatorJson: String? = null): String {
    val percent = percentText(percentage)
    val locator = locatorJson?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
        ?: return percent
    return buildJsonObject {
        put("ccl", 1)
        put("pct", percent.toDouble())
        put("loc", locator)
    }.toString()
}

/** An EPUB `progress` text: CCL's locator record, or a bare percentage from an older record. */
data class EpubProgressText(
    val percentage: Double?,
    val locatorJson: String?,
)

/** Parses an EPUB `progress` text; null when it is neither CCL's record nor a bare percentage. */
fun parseEpubProgressText(progress: String?): EpubProgressText? {
    val text = progress?.trim()?.takeUnless { it.isEmpty() } ?: return null
    if (!text.startsWith("{")) {
        return text.toDoubleOrNull()?.let { EpubProgressText(percentage = it / 100.0, locatorJson = null) }
    }
    return runCatching {
        val root = Json.parseToJsonElement(text) as? JsonObject ?: return@runCatching null
        if (root["ccl"]?.jsonPrimitive?.intOrNull != 1) return@runCatching null
        val locator = root["loc"] as? JsonObject ?: return@runCatching null
        EpubProgressText(percentage = root["pct"]?.jsonPrimitive?.doubleOrNull?.div(100.0), locatorJson = locator.toString())
    }.getOrNull()
}

private fun percentText(percentage: Double): String =
    String.format(Locale.US, "%.1f", percentage.coerceIn(0.0, 1.0) * 100.0)
