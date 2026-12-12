package com.scriptmanager.boundedcontext.scriptmanager.event

data class LogsCleanedEvent(
    val retainDays: Long,
    val cutoffMillis: Long,
    val deletedCount: Int
)
