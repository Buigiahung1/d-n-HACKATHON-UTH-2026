package com.uth.smsguard

import com.uth.smsguard.kim.InboxEntry
import uth.antiscam.core.model.Risk

internal enum class AlertFilterV11 { ALL, UNREAD, HIGH }

internal data class AlertRowV11(
    val caseId: String, val risk: Risk, val time: Long, val seen: Boolean,
)

internal data class AlertBoardV11(val unread: Int, val high: Int, val rows: List<AlertRowV11>)

/** The alert list never carries the message summary, sender or number into its UI. */
internal fun alertBoardV11(inbox: List<InboxEntry>, filter: AlertFilterV11) = AlertBoardV11(
    unread = inbox.count { !it.seen },
    high = inbox.count { it.risk == Risk.HIGH },
    rows = inbox.asSequence().filter {
        when (filter) {
            AlertFilterV11.ALL -> true
            AlertFilterV11.UNREAD -> !it.seen
            AlertFilterV11.HIGH -> it.risk == Risk.HIGH
        }
    }.sortedByDescending { it.updatedAtMillis }
        .map { AlertRowV11(it.caseId, it.risk, it.updatedAtMillis, it.seen) }.toList(),
)
