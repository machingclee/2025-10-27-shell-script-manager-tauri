package com.scriptmanager.boundedcontext.scriptmanager.query

import com.machingclee.domain.util.common.query.interfaces.Query
import com.scriptmanager.common.dto.PinnedItemResponse

/** Every pin, in stored order. */
data class GetAllPinnedItemsQuery(
    val dummy: Boolean = true
) : Query<List<PinnedItemResponse>>
