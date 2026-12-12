package com.scriptmanager.controller

import com.machingclee.domain.util.common.interfaces.CommandBus
import com.scriptmanager.boundedcontext.history.command.ApplyHistoryCommand
import com.scriptmanager.boundedcontext.history.service.HistoryDirection
import com.scriptmanager.boundedcontext.history.service.HistoryStatus
import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.common.dto.ApiResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * `POST /history/undo` and `POST /history/redo` are the only writers of the
 * session stack from the outside. Both return the stack status *after* the
 * step; pressing Cmd+Z on an empty stack is a 409 (`HistoryEmptyException`) so
 * the frontend can treat it as a quiet no-op.
 */
@RestController
@RequestMapping("/history")
@Tag(name = "Undo / Redo", description = "Session-scoped undo and redo of domain changes")
class HistoryController(
    private val commandBus: CommandBus,
    private val history: SessionHistory
) {

    @Operation(summary = "Undo the latest change", description = "Cmd+Z. 409 when there is nothing to undo.")
    @PostMapping("/undo")
    fun undo(): ApiResponse<HistoryStatus> = ApiResponse(
        history.runExclusive {
            commandBus.send(ApplyHistoryCommand(HistoryDirection.UNDO))
        }
    )

    @Operation(summary = "Redo the latest undone change", description = "Cmd+Y / Cmd+Shift+Z. 409 when there is nothing to redo.")
    @PostMapping("/redo")
    fun redo(): ApiResponse<HistoryStatus> = ApiResponse(
        history.runExclusive {
            commandBus.send(ApplyHistoryCommand(HistoryDirection.REDO))
        }
    )

    @Operation(summary = "Current stack status", description = "Label of the step Cmd+Z would undo, plus canUndo / canRedo.")
    @GetMapping("/status")
    fun status(): ApiResponse<HistoryStatus> = ApiResponse(history.currentStatus())
}
