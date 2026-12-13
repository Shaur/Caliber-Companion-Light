package org.home.ccl.core.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.File
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.roundToInt
import org.home.ccl.R
import org.home.ccl.core.LocalizedException

/** Owns a renderer and its file descriptor. All public operations are thread-safe. */
class PdfDocumentHandle private constructor(
    private val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
) : Closeable {
    val pageCount: Int = renderer.pageCount

    private val rendererLock = ReentrantLock()
    private val cropper = PdfMarginCropper(renderer)

    @Volatile
    private var closed = false

    /** Blocking bitmap work: call from a background dispatcher. */
    fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int,
        autoCrop: Boolean,
    ): Bitmap = rendererLock.withLock {
        check(!closed) { "PDF document is closed" }
        val index = pageIndex.coerceIn(0, pageCount - 1)
        val bounds = if (autoCrop) cropper.boundsForPage(index) else null

        val bitmap = renderer.openPage(index).use { page ->
            val cropLeft = bounds?.left?.times(page.width) ?: 0f
            val cropTop = bounds?.top?.times(page.height) ?: 0f
            val contentWidth = bounds?.let { (it.right - it.left) * page.width } ?: page.width.toFloat()
            val contentHeight = bounds?.let { (it.bottom - it.top) * page.height } ?: page.height.toFloat()
            val scale = targetWidthPx.coerceAtLeast(1).toFloat() / contentWidth
            val bitmapWidth = (contentWidth * scale).roundToInt().coerceAtLeast(1)
            val bitmapHeight = (contentHeight * scale).roundToInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            val matrix = Matrix().apply {
                setScale(scale, scale)
                postTranslate(-cropLeft * scale, -cropTop * scale)
            }
            page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }
        if (autoCrop) cropper.prefetchAround(index)
        bitmap
    }

    override fun close() = rendererLock.withLock {
        if (!closed) {
            closed = true
            renderer.close()
            descriptor.close()
        }
    }

    companion object {
        fun open(file: File): PdfDocumentHandle {
            if (!file.isFile) throw LocalizedException(R.string.error_pdf_not_found)
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                val renderer = PdfRenderer(descriptor)
                if (renderer.pageCount <= 0) {
                    renderer.close()
                    throw LocalizedException(R.string.error_pdf_empty)
                }
                return PdfDocumentHandle(descriptor, renderer)
            } catch (error: Throwable) {
                descriptor.close()
                throw error
            }
        }
    }
}
