package com.scriptmanager.controller

import com.machingclee.domain.util.common.interfaces.CommandBus
import com.machingclee.domain.util.common.query.interfaces.QueryBus
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.CreatePinnedWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.DeletePinnedWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.ReorderPinnedWorkspacesCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.UpdatePinnedWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.query.GetAllPinnedWorkspacesQuery
import com.scriptmanager.common.dto.ApiResponse
import com.scriptmanager.common.dto.CreatePinnedWorkspaceRequest
import com.scriptmanager.common.dto.ReorderPinnedWorkspacesRequest
import com.scriptmanager.common.dto.UpdatePinnedWorkspaceRequest
import com.scriptmanager.common.entity.PinnedWorkspaceDTO
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/pinned-workspaces")
@Tag(
    name = "Pinned Workspaces",
    description = "APIs for grouping pinned folders and scripts into user-created collections"
)
class PinnedWorkspaceController(
    private val commandBus: CommandBus,
    private val queryBus: QueryBus
) {

    @Operation(summary = "Get all pinned workspaces", description = "Retrieves every pin group in stored order")
    @GetMapping
    fun getAllPinnedWorkspaces(): ApiResponse<List<PinnedWorkspaceDTO>> {
        return ApiResponse(queryBus.send(GetAllPinnedWorkspacesQuery()))
    }

    @Operation(summary = "Create a pinned workspace", description = "Creates a group at the end of the list")
    @PostMapping
    fun createPinnedWorkspace(
        @Parameter(description = "Pinned workspace details", required = true)
        @RequestBody request: CreatePinnedWorkspaceRequest
    ): ApiResponse<PinnedWorkspaceDTO> {
        return ApiResponse(commandBus.send(CreatePinnedWorkspaceCommand(name = request.name)))
    }

    @Operation(summary = "Rename a pinned workspace", description = "Updates a pin group's name")
    @PutMapping("/{id}")
    fun updatePinnedWorkspace(
        @Parameter(description = "Pinned workspace ID", required = true)
        @PathVariable id: Int,
        @Parameter(description = "Updated pinned workspace details", required = true)
        @RequestBody request: UpdatePinnedWorkspaceRequest
    ): ApiResponse<PinnedWorkspaceDTO> {
        return ApiResponse(
            commandBus.send(UpdatePinnedWorkspaceCommand(id = id, name = request.name))
        )
    }

    @Operation(
        summary = "Delete a pinned workspace",
        description = "Deletes the group. Its pins are kept and become unfiled"
    )
    @DeleteMapping("/{id}")
    fun deletePinnedWorkspace(
        @Parameter(description = "Pinned workspace ID", required = true)
        @PathVariable id: Int
    ): ApiResponse<Unit> {
        commandBus.send(DeletePinnedWorkspaceCommand(pinnedWorkspaceId = id))
        return ApiResponse()
    }

    @Operation(summary = "Reorder pinned workspaces", description = "Moves a pin group from one position to another")
    @PatchMapping("/reorder")
    fun reorderPinnedWorkspaces(
        @RequestBody request: ReorderPinnedWorkspacesRequest
    ): ApiResponse<Unit> {
        commandBus.send(
            ReorderPinnedWorkspacesCommand(
                fromIndex = request.fromIndex,
                toIndex = request.toIndex
            )
        )
        return ApiResponse()
    }
}
