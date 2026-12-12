package com.scriptmanager.repository

/**
 * Projection of a `pinned_shell_script` row (its pin id and target script id) used
 * when the caller must not materialise the entity — loading it would drag its
 * eager to-one associations into the persistence context, which breaks a
 * transaction that deletes the target script.
 */
interface PinnedShellScriptTarget {
    val pinnedItemId: Int
    val shellScriptId: Int
}
