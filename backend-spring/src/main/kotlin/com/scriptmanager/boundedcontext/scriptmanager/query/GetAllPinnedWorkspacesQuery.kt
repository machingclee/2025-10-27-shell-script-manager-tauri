package com.scriptmanager.boundedcontext.scriptmanager.query

import com.machingclee.domain.util.common.query.interfaces.Query
import com.scriptmanager.common.entity.PinnedWorkspaceDTO

/** Every pin group, in stored order. */
data class GetAllPinnedWorkspacesQuery(
    val dummy: Boolean = true
) : Query<List<PinnedWorkspaceDTO>>
