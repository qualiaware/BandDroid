package dev.kb896.airgestures

import org.junit.Assert.assertEquals
import org.junit.Test

class NoticeTest {
    @Test
    fun reminderAndIdleAreOffByDefault() {
        assertEquals(
            setOf(Notice.REMINDER, Notice.IDLE),
            Notice.entries.filter { !it.default }.toSet(),
        )
    }

    @Test
    fun keysAreUnique() {
        assertEquals(Notice.entries.size, Notice.entries.map { it.key }.toSet().size)
    }
}
