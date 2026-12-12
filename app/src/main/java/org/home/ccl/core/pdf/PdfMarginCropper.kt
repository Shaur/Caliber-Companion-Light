package org.home.ccl.core.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer

/**
 * Detects and caches content bounds for individual pages.
 * Calls must be serialized with other [PdfRenderer] operations by the caller.
 */
class PdfMarginCropper(
    private val renderer: PdfRenderer,
    private val probeWidthPx: Int = 256,
) {
    private val cache = HashMap<Int, CropBounds?>()

    fun boundsForPage(pageIndex: Int): CropBounds? {
        if (pageIndex < 0 || pageIndex >= renderer.pageCount) return null
        if (cache.containsKey(pageIndex)) return cache[pageIndex]
        val bounds = renderProbe(pageIndex)
        cache[pageIndex] = bounds
        return bounds
    }

    fun prefetchAround(pageIndex: Int) {
        boundsForPage(pageIndex - 1)
        boundsForPage(pageIndex + 1)
    }

    private fun renderProbe(index: Int): CropBounds? = try {
        renderer.openPage(index).use { page ->
            val scale = probeWidthPx.toFloat() / page.width
            val height = (page.height * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(probeWidthPx, height, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.WHITE)
                val matrix = Matrix().apply { setScale(scale, scale) }
                page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                PdfContentBoundsDetector.detect(pixels, bitmap.width, bitmap.height)
            } finally {
                bitmap.recycle()
            }
        }
    } catch (_: Exception) {
        // A failed probe must not prevent ordinary, uncropped rendering.
        null
    }
}
