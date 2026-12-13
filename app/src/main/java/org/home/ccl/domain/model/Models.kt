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
    val fontSize: Double = 1.0,
    val theme: EpubReaderTheme = EpubReaderTheme.LIGHT,
)

enum class EpubReaderTheme {
    LIGHT,
    DARK,
    SEPIA,
}

enum class BookFormat(val extension: String) {
    PDF("pdf"),
    EPUB("epub"),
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
