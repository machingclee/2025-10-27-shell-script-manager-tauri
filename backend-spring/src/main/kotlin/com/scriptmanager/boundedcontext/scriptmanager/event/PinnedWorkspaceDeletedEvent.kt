package com.scriptmanager.boundedcontext.scriptmanager.event

import com.scriptmanager.common.dto.PinnedItemResponse
import com.scriptmanager.common.entity.PinnedWorkspaceDTO

/**
 * Raised after the group row is deleted (the transaction is rolled back if
 * [PinningPolicy] refuses the delete).
 *
 * [pinnedItems] is captured *before* the delete: it is the payload the policy
 * inspects to refuse deleting a group that still holds pins.
 */
data class PinnedWorkspaceDeletedEvent(
    val pinnedWorkspace: PinnedWorkspaceDTO,
    val pinnedItems: List<PinnedItemResponse> = emptyList()
)
