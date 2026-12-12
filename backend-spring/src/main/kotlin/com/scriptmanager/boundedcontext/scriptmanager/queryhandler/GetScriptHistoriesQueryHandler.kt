package com.scriptmanager.boundedcontext.scriptmanager.queryhandler

import com.machingclee.domain.util.common.query.interfaces.QueryHandler
import com.scriptmanager.boundedcontext.scriptmanager.query.GetScriptHistoriesQuery
import com.scriptmanager.common.dto.HistoricalShellScriptResponse
import com.scriptmanager.common.dto.PinnedWorkspaceBrief
import com.scriptmanager.common.dto.ScriptPinInfo
import com.scriptmanager.common.dto.toResponse
import com.scriptmanager.common.entity.ScriptsFolder
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.repository.HistoricalShellScriptRepository
import com.scriptmanager.repository.PinnedShellScriptRepository
import com.scriptmanager.repository.PinnedWorkspaceItemRepository
import com.scriptmanager.repository.PinnedWorkspaceRepository
import com.scriptmanager.repository.ShellScriptRepository
import org.springframework.stereotype.Component

@Component
class GetScriptHistoriesQueryHandler(
    private val historicalShellScriptRepository: HistoricalShellScriptRepository,
    private val shellScriptRepository: ShellScriptRepository,
    private val pinnedShellScriptRepository: PinnedShellScriptRepository,
    private val pinnedWorkspaceItemRepository: PinnedWorkspaceItemRepository,
    private val pinnedWorkspaceRepository: PinnedWorkspaceRepository,
) : QueryHandler<GetScriptHistoriesQuery, List<HistoricalShellScriptResponse>> {

    override fun handle(query: GetScriptHistoriesQuery): List<HistoricalShellScriptResponse> {
        val histories = historicalShellScriptRepository.findTenWithShellScript()
            .filter { it.shellScript != null }
        val scriptIds = histories.mapNotNull { it.shellScript?.id }
        if (scriptIds.isNotEmpty()) {
            // Same persistence context: this initializes assignedTags on the scripts above.
            shellScriptRepository.fetchAssignedTags(scriptIds)
        }
        val pinsByScriptId = loadPins(scriptIds.distinct())

        return histories.map {
                val folderPath = mutableListOf<String>()

                var currentFolder: ScriptsFolder? = it.shellScript?.parentFolder
                var currentWorkspace: String? = null
                var rootFolderId: Int? = null
                while (currentFolder != null) {
                    folderPath.add(0, currentFolder.name ?: "")
                    if (currentFolder.parentFolder != null) {
                        currentFolder = currentFolder.parentFolder
                    } else {
                        // Root-level folder (direct child of workspace / top-level root)
                        rootFolderId = currentFolder.id
                        currentWorkspace = currentFolder.parentWorkspace?.name?.value
                        break
                    }
                }

                var parentFolderPath = folderPath.joinToString(" > ") + " /"

                if (currentWorkspace != null) {
                    parentFolderPath = currentWorkspace + " > " + parentFolderPath
                }

                HistoricalShellScriptResponse(
                    parentFolderPath = parentFolderPath,
                    rootFolderId = rootFolderId,
                    history = it.toDTO(),
                    shellScript = it.shellScript!!.toResponse(),
                    pins = it.shellScript?.id?.let { scriptId -> pinsByScriptId[scriptId] } ?: emptyList()
                )
            }
    }

    /**
     * One batch per table for the whole page: pin rows → memberships → workspace
     * names, grouped by `shell_script.id`. A script can be pinned several times
     * (each pin is a placement), so the value is a list in pin order.
     */
    private fun loadPins(scriptIds: List<Int>): Map<Int, List<ScriptPinInfo>> {
        if (scriptIds.isEmpty()) return emptyMap()

        val pins = pinnedShellScriptRepository.findAllByShellScriptIdIn(scriptIds)
        if (pins.isEmpty()) return emptyMap()

        val memberships = pinnedWorkspaceItemRepository
            .findAllByPinnedItemIdIn(pins.mapNotNull { it.id })
            .associateBy { it.pinnedItemId }

        val workspaceIds = memberships.values.map { it.pinnedWorkspaceId }.toSet()
        val workspaces = if (workspaceIds.isEmpty()) {
            emptyMap()
        } else {
            pinnedWorkspaceRepository.findAllById(workspaceIds).associateBy { it.id }
        }

        return pins
            .sortedBy { it.ordering }
            .groupBy { it.shellScriptId }
            .mapValues { (_, scriptPins) ->
                scriptPins.map { pin ->
                    val pinId = pin.id!!
                    val member = memberships[pinId]
                    ScriptPinInfo(
                        pinnedItemId = pinId,
                        workspace = member?.let { ref ->
                            workspaces[ref.pinnedWorkspaceId]?.let { workspace ->
                                PinnedWorkspaceBrief(id = workspace.id!!, name = workspace.name)
                            }
                        }
                    )
                }
            }
    }
}
