package com.scriptmanager.boundedcontext.scriptmanager.queryhandler

import com.machingclee.domain.util.common.query.interfaces.QueryHandler
import com.scriptmanager.boundedcontext.scriptmanager.query.GetScriptByIdQuery
import com.scriptmanager.common.dto.ShellScriptResponse
import com.scriptmanager.common.dto.toResponse
import com.scriptmanager.common.exception.ScriptManagerException
import com.scriptmanager.repository.ShellScriptRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component

@Component
class GetScriptByIdQueryHandler(
    private val scriptRepository: ShellScriptRepository
) : QueryHandler<GetScriptByIdQuery, ShellScriptResponse> {

    override fun handle(query: GetScriptByIdQuery): ShellScriptResponse {
        val script = scriptRepository.findByIdOrNull(query.scriptId)
            ?: throw ScriptManagerException("Script not found")
        return script.toResponse()
    }
}
