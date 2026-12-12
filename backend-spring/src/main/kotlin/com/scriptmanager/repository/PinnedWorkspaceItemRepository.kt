package com.scriptmanager.repository

import com.scriptmanager.common.entity.PinnedWorkspaceItem
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Repository
interface PinnedWorkspaceItemRepository : JpaRepository<PinnedWorkspaceItem, Int> {
    fun findAllByPinnedWorkspaceIdOrderByOrderingAsc(pinnedWorkspaceId: Int): List<PinnedWorkspaceItem>

    /** A pin is filed into at most one group, so a single row. */
    fun findByPinnedItemId(pinnedItemId: Int): PinnedWorkspaceItem?

    fun findAllByPinnedItemIdIn(pinnedItemIds: Collection<Int>): List<PinnedWorkspaceItem>

    fun findByPinnedWorkspaceIdAndPinnedItemId(
        pinnedWorkspaceId: Int,
        pinnedItemId: Int
    ): PinnedWorkspaceItem?

    /**
     * Scalar membership rows. An undo snapshot must not load [PinnedWorkspaceItem]:
     * that entity eagerly points at the pin, and the following delete then cannot
     * flush.
     */
    @Query(
        value = """
            SELECT pinned_item_id, pinned_workspace_id, ordering
            FROM rel_pinnedworkspace_pinneditem
            WHERE pinned_item_id IN (:ids)
        """,
        nativeQuery = true
    )
    fun findMembershipRows(ids: Collection<Int>): List<Array<Any>>
}
