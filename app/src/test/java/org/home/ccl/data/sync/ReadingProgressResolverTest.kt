package org.home.ccl.data.sync

import org.home.ccl.data.local.ReadingProgressEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingProgressResolverTest {
    @Test
    fun `newer remote position wins`() {
        val decision = ReadingProgressResolver.decide(
            local = local(page = 10, updatedAt = 100, pending = false),
            remote = remote(page = 20, updatedAt = 101),
        )

        assertEquals(ProgressSource.REMOTE, decision.source)
        assertEquals(20, decision.pageIndex)
        assertFalse(decision.needsPush)
    }

    @Test
    fun `pending local position wins timestamp tie`() {
        val decision = ReadingProgressResolver.decide(
            local = local(page = 30, updatedAt = 100, pending = true),
            remote = remote(page = 20, updatedAt = 100),
        )

        assertEquals(ProgressSource.LOCAL, decision.source)
        assertEquals(30, decision.pageIndex)
        assertTrue(decision.needsPush)
    }

    @Test
    fun `newer local position is pushed even after prior sync`() {
        val decision = ReadingProgressResolver.decide(
            local = local(page = 30, updatedAt = 102, pending = false),
            remote = remote(page = 20, updatedAt = 101),
        )

        assertEquals(ProgressSource.LOCAL, decision.source)
        assertTrue(decision.needsPush)
    }

    @Test
    fun `remote wins timestamp tie when local is not pending`() {
        val decision = ReadingProgressResolver.decide(
            local = local(page = 30, updatedAt = 100, pending = false),
            remote = remote(page = 20, updatedAt = 100),
        )

        assertEquals(ProgressSource.REMOTE, decision.source)
        assertEquals(20, decision.pageIndex)
        assertFalse(decision.needsPush)
    }

    @Test
    fun `synced local position is not uploaded without remote conflict`() {
        val decision = ReadingProgressResolver.decide(
            local = local(page = 30, updatedAt = 100, pending = false),
            remote = null,
        )

        assertEquals(ProgressSource.LOCAL, decision.source)
        assertFalse(decision.needsPush)
    }

    @Test
    fun `empty history starts at first page without upload`() {
        val decision = ReadingProgressResolver.decide(local = null, remote = null)

        assertEquals(ProgressSource.NONE, decision.source)
        assertEquals(0, decision.pageIndex)
        assertFalse(decision.needsPush)
    }

    @Test
    fun `epub remote percentage without page index wins by timestamp`() {
        val decision = ReadingProgressResolver.decide(
            local = local(page = 0, updatedAt = 1_000L, pending = false),
            remote = RemoteReadingProgress(
                document = "hash",
                pageIndex = null,
                percentage = 0.42,
                timestamp = 2_000L,
                deviceId = "other-device",
            ),
        )

        assertEquals(ProgressSource.REMOTE, decision.source)
        assertEquals(0, decision.pageIndex)
        assertEquals(0.42, decision.percentage)
        assertFalse(decision.needsPush)
    }

    @Test
    fun `epub pending local wins equal timestamp without page index`() {
        val decision = ReadingProgressResolver.decide(
            local = local(page = 0, updatedAt = 2_000L, pending = true),
            remote = RemoteReadingProgress(
                document = "hash",
                pageIndex = null,
                percentage = 0.42,
                timestamp = 2_000L,
                deviceId = "other-device",
            ),
        )

        assertEquals(ProgressSource.LOCAL, decision.source)
        assertTrue(decision.needsPush)
    }

    private fun local(page: Int, updatedAt: Long, pending: Boolean) = ReadingProgressEntity(
        accountKey = "account",
        bookId = 7,
        documentHash = "hash",
        pageIndex = page,
        pageCount = 55,
        percentage = (page + 1) / 55.0,
        updatedAt = updatedAt,
        pendingSync = pending,
    )

    private fun remote(page: Int, updatedAt: Long) = RemoteReadingProgress(
        document = "hash",
        pageIndex = page,
        percentage = (page + 1) / 55.0,
        timestamp = updatedAt,
        deviceId = "other-device",
    )
}
