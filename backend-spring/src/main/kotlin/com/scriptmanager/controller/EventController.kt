package com.scriptmanager.controller

import com.machingclee.domain.util.common.query.interfaces.QueryBus
import com.scriptmanager.boundedcontext.scriptmanager.query.GetEventsQuery
import com.scriptmanager.common.dto.ApiResponse
import com.scriptmanager.common.dto.EventsWithTotal
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import com.machingclee.domain.util.common.interfaces.CommandBus
import com.scriptmanager.boundedcontext.scriptmanager.command.eventlog.CleanOldLogsCommand
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@Tag(name = "Event Log", description = "Audit event log listing")
@RequestMapping("/events")
class EventController(
    private val queryBus: QueryBus,
    private val commandBus: CommandBus
) {

    @Operation(summary = "Delete events older than the given number of days")
    @DeleteMapping("/old")
    fun cleanOldEvents(@RequestParam(defaultValue = "30") days: Long): ApiResponse<Int> {
        return ApiResponse(commandBus.send(CleanOldLogsCommand(retainDays = days)))
    }

    @Operation(summary = "Get events page by page")
    @GetMapping
    fun getEvents(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") limit: Int,
        @RequestParam(required = false) requestId: String?,
        @RequestParam(required = false) success: Boolean?,
        @RequestParam(required = false) requestUserEmail: String?,
        @RequestParam(required = false) eventType: String?,
        @RequestParam(required = false) sortOrder: String?
    ): ApiResponse<EventsWithTotal> {
        val query = GetEventsQuery(
            page = page,
            limit = limit,
            requestId = requestId,
            success = success,
            requestUserEmail = requestUserEmail,
            eventType = eventType,
            sortOrder = sortOrder
        )
        return ApiResponse(queryBus.send(query))
    }
}
