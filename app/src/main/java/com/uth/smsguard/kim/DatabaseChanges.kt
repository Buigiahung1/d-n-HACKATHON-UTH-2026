package com.uth.smsguard.kim

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** In-process invalidation for SQLite readers. Initial state triggers a first read. */
class DatabaseChanges {
    private val mutableVersion = MutableStateFlow(0L)
    val version = mutableVersion.asStateFlow()

    @Synchronized
    fun publish() {
        mutableVersion.value += 1
    }
}
