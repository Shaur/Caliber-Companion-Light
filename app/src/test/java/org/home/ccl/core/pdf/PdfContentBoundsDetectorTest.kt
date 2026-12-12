package org.home.ccl.core.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PdfContentBoundsDetectorTest {
    @Test
    fun `detects content and adds safety padding`() {
        val width = 100
        val height = 100
        val pixels = IntArray(width * height) { WHITE }
        for (y in 30..69) {
            for (x in 20..79) {
                pixels[y * width + x] = BLACK
            }
        }

        val bounds = PdfContentBoundsDetector.detect(pixels, width, height)!!

        assertEquals(0.185f, bounds.left, 0.0001f)
        assertEquals(0.285f, bounds.top, 0.0001f)
        assertEquals(0.815f, bounds.right, 0.0001f)
        assertEquals(0.715f, bounds.bottom, 0.0001f)
    }

    @Test
    fun `full bleed page keeps original bounds`() {
        val pixels = IntArray(40 * 60) { BLACK }

        val bounds = PdfContentBoundsDetector.detect(pixels, 40, 60)!!

        assertEquals(0f, bounds.left, 0f)
        assertEquals(0f, bounds.top, 0f)
        assertEquals(1f, bounds.right, 0f)
        assertEquals(1f, bounds.bottom, 0f)
    }

    @Test
    fun `blank page falls back to uncropped rendering`() {
        val pixels = IntArray(80 * 100) { WHITE }

        assertNull(PdfContentBoundsDetector.detect(pixels, 80, 100))
    }

    @Test
    fun `invalid pixel buffer is rejected`() {
        assertNull(PdfContentBoundsDetector.detect(IntArray(10), width = 20, height = 20))
    }

    private companion object {
        val WHITE = 0xFFFFFFFF.toInt()
        val BLACK = 0xFF000000.toInt()
    }
}
