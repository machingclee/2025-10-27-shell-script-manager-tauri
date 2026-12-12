package com.scriptmanager.controller

import com.machingclee.domain.util.common.interfaces.CommandBus
import com.machingclee.domain.util.common.query.interfaces.QueryBus
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.PinFolderCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.PinShellScriptCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.MovePinnedItemCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.ReorderPinnedItemsCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.SetPinnedItemWorkspaceCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.UnpinItemCommand
import com.scriptmanager.boundedcontext.scriptmanager.query.GetAllPinnedItemsQuery
import com.scriptmanager.common.dto.ApiResponse
import com.scriptmanager.common.dto.PinFolderRequest
import com.scriptmanager.common.dto.PinScriptRequest
import com.scriptmanager.common.dto.PinnedItemResponse
import com.scriptmanager.common.dto.MovePinnedItemRequest
import com.scriptmanager.common.dto.ReorderPinnedItemsRequest
import com.scriptmanager.common.dto.SetPinnedItemWorkspaceRequest
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/pinned-items")
@Tag(name = "Pinned Items", description = "APIs for pinning and ordering favourite folders and scripts")
class PinnedItemController(
    private val commandBus: CommandBus,
    private val queryBus: QueryBus
) {

    @Operation(summary = "Get all pinned items", description = "Retrieves every pinned folder and script in stored order")
    @GetMapping
    fun getAllPinnedItems(): ApiResponse<List<PinnedItemResponse>> {
        return ApiResponse(queryBus.send(GetAllPinnedItemsQuery()))
    }

    @Operation(summary = "Pin a folder", description = "Pins a folder at the end of the list. Pinning twice is a no-op")
    @PostMapping("/folders")
    fun pinFolder(
        @Parameter(description = "Folder to pin", required = true)
        @RequestBody request: PinFolderRequest
    ): ApiResponse<PinnedItemResponse> {
        return ApiResponse(commandBus.send(PinFolderCommand(folderId = request.folderId)))
    }

    @Operation(summary = "Pin a script", description = "Pins a shell script (or markdown) at the end of the list. Pinning twice is a no-op")
    @PostMapping("/scripts")
    fun pinScript(
        @Parameter(description = "Script to pin", required = true)
        @RequestBody request: PinScriptRequest
    ): ApiResponse<PinnedItemResponse> {
        return ApiResponse(commandBus.send(PinShellScriptCommand(scriptId = request.scriptId)))
    }

    @Operation(summary = "Unpin an item", description = "Removes a pin and re-indexes the remaining pins")
    @DeleteMapping("/{id}")
    fun unpinItem(
        @Parameter(description = "Pinned item ID", required = true)
        @PathVariable id: Int
    ): ApiResponse<Unit> {
        commandBus.send(UnpinItemCommand(pinnedItemId = id))
        return ApiResponse()
    }

    @Operation(
        summary = "Reorder pinned items",
        description = "Moves a pin from one position to another inside one group (or the unfiled list)"
    )
    @PatchMapping("/reorder")
    fun reorderPinnedItems(
        @RequestBody request: ReorderPinnedItemsRequest
    ): ApiResponse<Unit> {
        commandBus.send(
            ReorderPinnedItemsCommand(
                fromIndex = request.fromIndex,
                toIndex = request.toIndex,
                pinnedWorkspaceId = request.pinnedWorkspaceId
            )
        )
        return ApiResponse()
    }

    @Operation(
        summary = "Move a pin into a group at a position",
        description = "Cross-group drag placement. null means the unfiled list; " +
            "moving onto the unfiled list drops every membership"
    )
    @PutMapping("/{id}/placement")
    fun movePinnedItem(
        @Parameter(description = "Pinned item ID", required = true)
        @PathVariable id: Int,
        @RequestBody request: MovePinnedItemRequest
    ): ApiResponse<Unit> {
        commandBus.send(
            MovePinnedItemCommand(
                pinnedItemId = id,
                fromWorkspaceId = request.fromWorkspaceId,
                toWorkspaceId = request.toWorkspaceId,
                insertIndex = request.insertIndex
            )
        )
        return ApiResponse()
    }

    @Operation(
        summary = "Set the pinned workspace of an item",
        description = "Files the pin into one group; a null id makes it unfiled"
    )
    @PutMapping("/{id}/workspace")
    fun setPinnedItemWorkspace(
        @Parameter(description = "Pinned item ID", required = true)
        @PathVariable id: Int,
        @RequestBody request: SetPinnedItemWorkspaceRequest
    ): ApiResponse<Unit> {
        commandBus.send(
            SetPinnedItemWorkspaceCommand(
                pinnedItemId = id,
                pinnedWorkspaceId = request.pinnedWorkspaceId
            )
        )
        return ApiResponse()
    }
}
