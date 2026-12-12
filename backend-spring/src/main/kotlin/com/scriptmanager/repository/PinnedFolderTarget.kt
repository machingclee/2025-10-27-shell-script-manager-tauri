package com.scriptmanager.repository

/**
 * Projection of a `pinned_folder` row (its pin id and target folder id) used when
 * the caller must not materialise the entity — loading it would drag its eager
 * to-one associations into the persistence context, which breaks a transaction
 * that deletes the target folder.
 */
interface PinnedFolderTarget {
    val pinnedItemId: Int
    val scriptsFolderId: Int
}
