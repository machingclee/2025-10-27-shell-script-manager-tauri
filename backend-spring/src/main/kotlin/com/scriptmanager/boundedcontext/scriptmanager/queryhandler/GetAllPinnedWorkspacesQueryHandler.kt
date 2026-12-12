package com.scriptmanager.boundedcontext.scriptmanager.queryhandler

import com.machingclee.domain.util.common.query.interfaces.QueryHandler
import com.scriptmanager.boundedcontext.scriptmanager.query.GetAllPinnedWorkspacesQuery
import com.scriptmanager.common.entity.PinnedWorkspaceDTO
import com.scriptmanager.common.entity.toDTO
import com.scriptmanager.repository.PinnedWorkspaceRepository
import org.springframework.stereotype.Component

@Component
class GetAllPinnedWorkspacesQueryHandler(
    private val pinnedWorkspaceRepository: PinnedWorkspaceRepository
) : QueryHandler<GetAllPinnedWorkspacesQuery, List<PinnedWorkspaceDTO>> {

    override fun handle(query: GetAllPinnedWorkspacesQuery): List<PinnedWorkspaceDTO> {
        return pinnedWorkspaceRepository.findAllOrderByOrdering().map { it.toDTO() }
    }
}
