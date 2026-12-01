package app.pol.data

import app.pol.core.Sms
import org.junit.Assert.assertEquals
import org.junit.Test

class SmsInboxTest {
    private fun sms(id: Long, thread: Long, date: Long, box: Int = 1, read: Boolean = true,
                    body: String = "m$id", addr: String = "100", sub: Int? = null) =
        Sms(id = id, thread = thread, addr = addr, body = body, date = date, box = box, read = read, sub = sub)

    @Test fun newestTextPerConversationNewestFirst() {
        val rows = listOf(   // provider order: newest first
            sms(9, thread = 2, date = 900, body = "b-new"),
            sms(8, thread = 1, date = 800, body = "a-new"),
            sms(7, thread = 2, date = 700, body = "b-old"),
            sms(6, thread = 1, date = 600, body = "a-old"),
        )
        val out = summarizeThreads(rows)
        assertEquals(listOf(2L, 1L), out.map { it.thread })
        assertEquals("b-new", out[0].snippet)
        assertEquals(900L, out[0].date)
        assertEquals("a-new", out[1].snippet)
    }

    @Test fun unreadCountsOnlyUnreadIncoming() {
        val rows = listOf(
            sms(5, thread = 1, date = 500, read = false),
            sms(4, thread = 1, date = 400, read = false),
            sms(3, thread = 1, date = 300, read = true),
            sms(2, thread = 1, date = 200, box = 2, read = false),   // sent rows never count
        )
        assertEquals(2, summarizeThreads(rows).single().unread)
    }

    @Test fun snippetAndSimComeFromTheNewestText() {
        val rows = listOf(
            sms(5, thread = 1, date = 500, body = "new", addr = "200", sub = 7),
            sms(4, thread = 1, date = 400, body = "old", addr = "200", sub = 3),
        )
        val t = summarizeThreads(rows).single()
        assertEquals("new", t.snippet)
        assertEquals("200", t.addr)
        assertEquals(7, t.sub)
    }

    @Test fun limitCapsConversations() {
        val rows = (1..10).map { sms(it.toLong(), thread = it.toLong(), date = it * 100L) }
        assertEquals(3, summarizeThreads(rows, limit = 3).size)
    }

    @Test fun emptyStoreGivesEmptyList() {
        assertEquals(emptyList<SmsThread>(), summarizeThreads(emptyList()))
    }
}
