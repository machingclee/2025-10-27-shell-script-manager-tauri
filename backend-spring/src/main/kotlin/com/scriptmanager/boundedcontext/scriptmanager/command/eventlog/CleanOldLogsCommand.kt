package com.scriptmanager.boundedcontext.scriptmanager.command.eventlog

import com.machingclee.domain.util.common.interfaces.Command

/** Deletes every audit log row older than [retainDays] days. Returns the number of deleted rows. */
data class CleanOldLogsCommand(
    val retainDays: Long = 30,
) : Command<Int>
