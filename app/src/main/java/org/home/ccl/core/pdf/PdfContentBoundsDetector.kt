package org.home.ccl.core.pdf

/** Normalized content bounds of a page, as fractions of its width and height. */
data class CropBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/** Finds near-white margins in a rendered page. Kept JVM-only for fast unit tests. */
object PdfContentBoundsDetector {
    fun detect(
        pixels: IntArray,
        width: Int,
        height: Int,
        luminanceThreshold: Int = 240,
    ): CropBounds? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null

        val minRowDark = (width * 0.005f).toInt().coerceAtLeast(1)
        val minColDark = (height * 0.005f).toInt().coerceAtLeast(1)

        var top = 0
        while (top < height && countDarkRow(pixels, width, top, luminanceThreshold) < minRowDark) top++
        var bottom = height - 1
        while (bottom > top && countDarkRow(pixels, width, bottom, luminanceThreshold) < minRowDark) bottom--
        if (top >= bottom) return null

        var left = 0
        while (left < width && countDarkColumn(pixels, width, left, top, bottom, luminanceThreshold) < minColDark) left++
        var right = width - 1
        while (right > left && countDarkColumn(pixels, width, right, top, bottom, luminanceThreshold) < minColDark) right--
        if (left >= right) return null

        return CropBounds(
            left = (left.toFloat() / width - PADDING_FRACTION).coerceAtLeast(0f),
            top = (top.toFloat() / height - PADDING_FRACTION).coerceAtLeast(0f),
            right = ((right + 1).toFloat() / width + PADDING_FRACTION).coerceAtMost(1f),
            bottom = ((bottom + 1).toFloat() / height + PADDING_FRACTION).coerceAtMost(1f),
        )
    }

    private fun luminance(pixel: Int): Int {
        val red = (pixel shr 16) and 0xFF
        val green = (pixel shr 8) and 0xFF
        val blue = pixel and 0xFF
        return (red * 299 + green * 587 + blue * 114) / 1000
    }

    private fun countDarkRow(
        pixels: IntArray,
        width: Int,
        row: Int,
        threshold: Int,
    ): Int {
        val offset = row * width
        var count = 0
        for (x in 0 until width) {
            if (luminance(pixels[offset + x]) < threshold) count++
        }
        return count
    }

    private fun countDarkColumn(
        pixels: IntArray,
        width: Int,
        column: Int,
        top: Int,
        bottom: Int,
        threshold: Int,
    ): Int {
        var count = 0
        for (y in top..bottom) {
            if (luminance(pixels[y * width + column]) < threshold) count++
        }
        return count
    }

    private const val PADDING_FRACTION = 0.015f
}
