package com.scriptmanager.boundedcontext.scriptmanager.query

import com.machingclee.domain.util.common.query.interfaces.Query
import com.scriptmanager.common.dto.ShellScriptResponse

/**
 * Query to get a specific script by ID.
 *
 * Returns the folder-listing shape on purpose: it is the one script DTO that
 * embeds `assignedTags`. The pinned popover renders a script from this endpoint
 * and its "Tag Assignment" dialog must start from the same tag set as the card
 * in the script column (which comes from the folder listing).
 */
data class GetScriptByIdQuery(
    val scriptId: Int
) : Query<ShellScriptResponse>

