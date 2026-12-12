package com.scriptmanager.boundedcontext.scriptmanager.queryhandler

import com.machingclee.domain.util.common.query.interfaces.QueryHandler
import com.scriptmanager.boundedcontext.scriptmanager.query.GetFolderByIdQuery
import com.scriptmanager.common.dto.ScriptsFolderResponse
import com.scriptmanager.common.dto.toResponse
import com.scriptmanager.repository.ScriptsFolderRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class GetFolderByIdQueryHandler(
    private val folderRepository: ScriptsFolderRepository
) : QueryHandler<GetFolderByIdQuery, ScriptsFolderResponse> {

    override fun handle(query: GetFolderByIdQuery): ScriptsFolderResponse {
        val folder = folderRepository.findByIdOrNull(query.folderId)
            // NoSuchElementException maps to 404 in GlobalExceptionHandler. That
            // matters for undo: undoing a "Create folder" deletes the folder a
            // panel may still be showing, and the frontend treats a 404 here as
            // "gone, fall back" instead of popping an error toast.
            ?: throw NoSuchElementException("Folder not found with id: ${query.folderId}")
        return folder.toResponse()
    }
}

