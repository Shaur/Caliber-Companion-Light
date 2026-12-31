package org.home.ccl.domain.model

data class UserProfile(
    val id: Int,
    val name: String,
    val instanceName: String,
    val canDownload: Boolean,
    val koSyncEnabled: Boolean,
)

data class AccountSettings(
    val serverUrl: String = "",
    val username: String = "",
)

data class PdfReaderSettings(
    val autoCrop: Boolean = false,
    val continuousScroll: Boolean = false,
    val rightToLeft: Boolean = false,
)

data class EpubReaderSettings(
    val continuousScroll: Boolean = false,
    val font: EpubFont = EpubFont.PUBLISHER,
    val fontSize: Double = EpubTypography.FONT_SIZE_DEFAULT,
    val lineHeight: Double? = null,
    val pageMargins: Double = EpubTypography.PAGE_MARGINS_DEFAULT,
    val columnCount: EpubColumnCount = EpubColumnCount.AUTO,
    val theme: EpubReaderTheme = EpubReaderTheme.LIGHT,
)

/** Text font choice; PUBLISHER keeps the book's own typography. */
enum class EpubFont {
    PUBLISHER,
    /** [org.home.ccl.core.epub.BionicReading]: bold first half of each word. */
    BIONIC,
}

/** Layout column preference; see [resolveEpubColumns] for what AUTO means. */
enum class EpubColumnCount {
    AUTO,
    ONE,
    TWO,
}

/** Resolves [EpubColumnCount] into a concrete column count for a given window. */
object EpubColumns {
    const val TWO_COLUMN_MIN_WIDTH_DP = 700
    const val TWO_COLUMN_MIN_HEIGHT_DP = 500

    /** Width-to-height ratio below which a window is considered portrait. */
    const val TWO_COLUMN_MIN_ASPECT = 0.9

    /**
     * AUTO renders two columns when the window is wide and tall enough and is
     * landscape or nearly square. Portrait windows keep one column: two tall,
     * narrow columns are harder to read. An unfolded Fold (~850x880 dp) counts
     * as nearly square, so it still reads like an open book, although Android
     * reports it as portrait. Readium's own auto switches at 60em (~960 px)
     * in landscape only, which never matches such a screen.
     */
    fun resolve(setting: EpubColumnCount, widthDp: Int, heightDp: Int): Int = when (setting) {
        EpubColumnCount.ONE -> 1
        EpubColumnCount.TWO -> 2
        EpubColumnCount.AUTO -> if (
            widthDp >= TWO_COLUMN_MIN_WIDTH_DP &&
            heightDp >= TWO_COLUMN_MIN_HEIGHT_DP &&
            widthDp >= heightDp * TWO_COLUMN_MIN_ASPECT
        ) {
            2
        } else {
            1
        }
    }
}

/**
 * Typography ranges mirror Readium's EpubPreferencesEditor (3.4.0) so the
 * sliders and presets never submit unsupported values. Line height only
 * takes effect when publisher styles are overridden, see
 * [EpubReaderSettings.overridesPublisherStyles].
 */
object EpubTypography {
    const val FONT_SIZE_MIN = 0.5
    const val FONT_SIZE_MAX = 3.0
    const val FONT_SIZE_DEFAULT = 1.0
    const val FONT_SIZE_STEP = 0.05

    const val PAGE_MARGINS_MIN = 0.0
    const val PAGE_MARGINS_MAX = 4.0
    const val PAGE_MARGINS_DEFAULT = 1.0

    const val LINE_HEIGHT_MIN = 1.0
    const val LINE_HEIGHT_MAX = 2.0
    const val LINE_HEIGHT_DEFAULT = 1.2

    val FONT_SIZE_PRESETS = listOf(0.85, 1.0, 1.25, 1.5)
    val PAGE_MARGIN_PRESETS = listOf(0.5, 1.0, 2.0)
    val LINE_HEIGHT_PRESETS = listOf(1.1, 1.3, 1.5)
}

enum class EpubReaderTheme {
    LIGHT,
    DARK,
    SEPIA,
}

enum class BookFormat(val extension: String) {
    PDF("pdf"),
    EPUB("epub"),
}

/** Parses "<id>.<ext>" names of the downloads directory; null for anything that is not a book file. */
fun parseBookFileName(name: String): Pair<Int, BookFormat>? {
    val dot = name.lastIndexOf('.')
    if (dot <= 0 || dot == name.length - 1) return null
    val id = name.substring(0, dot).toIntOrNull() ?: return null
    val extension = name.substring(dot + 1).lowercase()
    val format = BookFormat.entries.firstOrNull { it.extension == extension } ?: return null
    return id to format
}

data class Shelf(
    val id: Int,
    val name: String,
    val bookCount: Int,
)

data class CatalogBook(
    val id: Int,
    val title: String,
    val authors: List<String>,
    val series: String?,
    val seriesId: Int?,
    val seriesIndex: Double?,
    val coverUrl: String?,
    val formats: List<String>,
    val readStatus: String,
    val inProgress: Boolean,
)

data class CatalogPage(
    val items: List<CatalogBook>,
    val page: Int,
    val perPage: Int,
    val total: Int,
)

data class NamedEntity(
    val id: Int,
    val name: String,
)

data class Language(
    val code: String,
    val name: String,
)

data class BookFileFormat(
    val format: String,
    val sizeBytes: Long?,
    val downloadUrl: String,
)

data class BookDetails(
    val id: Int,
    val uuid: String?,
    val title: String,
    val authors: List<NamedEntity>,
    val series: NamedEntity?,
    val seriesIndex: Double?,
    val rating: Int?,
    val coverUrl: String?,
    val publicationDate: String?,
    val description: String?,
    val tags: List<NamedEntity>,
    val languages: List<Language>,
    val publishers: List<NamedEntity>,
    val formats: List<BookFileFormat>,
    val readStatus: String,
    val inProgress: Boolean,
) {
    val pdfFormat: BookFileFormat?
        get() = format(BookFormat.PDF)

    val epubFormat: BookFileFormat?
        get() = format(BookFormat.EPUB)

    fun format(format: BookFormat): BookFileFormat? =
        formats.firstOrNull { it.format.equals(format.name, ignoreCase = true) }
}
