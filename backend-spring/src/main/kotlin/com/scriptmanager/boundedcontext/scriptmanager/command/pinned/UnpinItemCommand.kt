package com.scriptmanager.boundedcontext.scriptmanager.command.pinned

import com.machingclee.domain.util.common.interfaces.Command

/** Removes one pin and re-indexes the remaining pins so orderings stay contiguous. */
data class UnpinItemCommand(
    val pinnedItemId: Int
) : Command<Unit>
