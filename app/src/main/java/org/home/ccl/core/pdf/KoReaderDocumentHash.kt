package org.home.ccl.core.pdf

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/** KOReader util.partialMD5(): twelve 1 KiB samples at exponentially spaced offsets. */
object KoReaderDocumentHash {
    fun calculate(file: File): String {
        val digest = MessageDigest.getInstance("MD5")
        RandomAccessFile(file, "r").use { input ->
            val buffer = ByteArray(SAMPLE_SIZE)
            var offset = 0L
            repeat(SAMPLE_COUNT) { sampleIndex ->
                if (sampleIndex == 1) offset = FIRST_EXPONENTIAL_OFFSET
                if (sampleIndex > 1) offset *= OFFSET_MULTIPLIER
                input.seek(offset)
                var readTotal = 0
                while (readTotal < buffer.size) {
                    val count = input.read(buffer, readTotal, buffer.size - readTotal)
                    if (count < 0) break
                    readTotal += count
                }
                if (readTotal == 0) return digest.hex()
                digest.update(buffer, 0, readTotal)
            }
        }
        return digest.hex()
    }

    private fun MessageDigest.hex(): String = digest().joinToString("") { "%02x".format(it) }

    private const val SAMPLE_SIZE = 1024
    private const val SAMPLE_COUNT = 12
    private const val FIRST_EXPONENTIAL_OFFSET = 1024L
    private const val OFFSET_MULTIPLIER = 4L
}
