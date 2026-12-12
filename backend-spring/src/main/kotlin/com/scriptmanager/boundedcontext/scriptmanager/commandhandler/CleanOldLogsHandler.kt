package com.scriptmanager.boundedcontext.scriptmanager.commandhandler

import com.machingclee.domain.util.common.interfaces.CommandHandler
import com.machingclee.domain.util.common.interfaces.EventQueue
import com.scriptmanager.boundedcontext.scriptmanager.command.eventlog.CleanOldLogsCommand
import com.scriptmanager.boundedcontext.scriptmanager.event.LogsCleanedEvent
import com.scriptmanager.repository.EventRepository
import org.springframework.stereotype.Component

@Component
class CleanOldLogsHandler(
    private val eventRepository: EventRepository
) : CommandHandler<CleanOldLogsCommand, Int> {

    override fun handle(eventQueue: EventQueue, command: CleanOldLogsCommand): Int {
        require(command.retainDays > 0) { "retainDays must be positive" }
        val cutoff = System.currentTimeMillis() - command.retainDays * 24L * 60 * 60 * 1000
        val deleted = eventRepository.deleteOlderThan(cutoff.toDouble())
        eventQueue.add(
            LogsCleanedEvent(
                retainDays = command.retainDays,
                cutoffMillis = cutoff,
                deletedCount = deleted
            )
        )
        return deleted
    }
}
