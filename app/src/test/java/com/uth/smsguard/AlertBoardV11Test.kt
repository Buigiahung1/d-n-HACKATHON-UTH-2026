package com.uth.smsguard

import com.uth.smsguard.kim.InboxEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uth.antiscam.core.model.Risk

class AlertBoardV11Test {
    private val sample = listOf(
        InboxEntry("older", Risk.HIGH, "DO_NOT_SHOW", 1, false),
        InboxEntry("latest", Risk.CAUTION, "DO_NOT_SHOW", 3, true),
        InboxEntry("new", Risk.INSUFFICIENT, "DO_NOT_SHOW", 2, false),
    )

    @Test fun recentCountsAreLocalAndDisplayDoesNotCopyText() {
        val board = alertBoardV11(sample, AlertFilterV11.ALL)
        assertEquals(2, board.unread)
        assertEquals(1, board.high)
        assertEquals(listOf("latest","new","older"), board.rows.map { it.caseId })
        assertFalse(board.toString().contains("DO_NOT_SHOW"))
        assertEquals("older", sample.first().caseId)
    }

    @Test fun filtersFollowSeenAndRiskIndependently() {
        assertEquals(listOf("new", "older"),
            alertBoardV11(sample, AlertFilterV11.UNREAD).rows.map { it.caseId })
        val allSeen = sample.map { it.copy(seen=true) }
        assertTrue(alertBoardV11(allSeen, AlertFilterV11.UNREAD).rows.isEmpty())
        assertEquals("older", alertBoardV11(allSeen, AlertFilterV11.HIGH).rows.single().caseId)
        assertTrue(alertBoardV11(emptyList(), AlertFilterV11.ALL).rows.isEmpty())
    }
}
