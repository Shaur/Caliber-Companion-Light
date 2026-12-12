package org.home.ccl.core.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import java.io.File

/** PdfRenderer has no outline API, so PDFBox is used only for bookmarks. */
object PdfTableOfContents {
    data class Entry(
        val title: String,
        val pageIndex: Int,
        val level: Int,
    )

    /** Performs disk/parse work; call from a background dispatcher. */
    fun load(file: File): List<Entry> = try {
        PDDocument.load(file).use { document ->
            val outline = document.documentCatalog.documentOutline ?: return emptyList()
            val pages = document.pages
            val result = mutableListOf<Entry>()

            fun walk(node: PDOutlineItem?, level: Int) {
                var current = node
                while (current != null) {
                    val pageIndex = runCatching { current.findDestinationPage(document) }
                        .getOrNull()
                        ?.let { page -> runCatching { pages.indexOf(page) }.getOrNull() }
                        ?: -1
                    if (pageIndex >= 0) {
                        result += Entry(current.title.orEmpty().ifBlank { "…" }, pageIndex, level)
                    }
                    walk(current.firstChild, level + 1)
                    current = current.nextSibling
                }
            }

            walk(outline.firstChild, 0)
            result
        }
    } catch (_: Exception) {
        emptyList()
    }
}
