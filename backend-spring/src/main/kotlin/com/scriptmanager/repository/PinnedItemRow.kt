package com.scriptmanager.repository

/**
 * Projection of the `pinned_item` base row (no subclass columns). Used where the
 * caller must not materialise the polymorphic entity — e.g. a delete transaction,
 * where loading a [com.scriptmanager.common.entity.PinnedFolder] would drag the
 * target folder into the persistence context.
 */
interface PinnedItemRow {
    val id: Int
    val ordering: Int
    val createdAt: Double?
    val createdAtHk: String?
}
