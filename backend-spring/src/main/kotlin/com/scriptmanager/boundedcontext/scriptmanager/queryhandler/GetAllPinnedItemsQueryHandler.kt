package com.scriptmanager.boundedcontext.scriptmanager.queryhandler

import com.machingclee.domain.util.common.query.interfaces.QueryHandler
import com.scriptmanager.boundedcontext.scriptmanager.query.GetAllPinnedItemsQuery
import com.scriptmanager.common.dto.PinnedItemResponse
import com.scriptmanager.repository.PinnedItemRepository
import org.springframework.stereotype.Component

@Component
class GetAllPinnedItemsQueryHandler(
    private val pinnedItemRepository: PinnedItemRepository,
    private val pinnedItemAssembler: PinnedItemAssembler
) : QueryHandler<GetAllPinnedItemsQuery, List<PinnedItemResponse>> {

    override fun handle(query: GetAllPinnedItemsQuery): List<PinnedItemResponse> {
        return pinnedItemAssembler.assemble(pinnedItemRepository.findAllOrderByOrdering())
    }
}
