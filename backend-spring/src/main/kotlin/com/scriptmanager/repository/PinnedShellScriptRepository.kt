package com.scriptmanager.repository

import com.scriptmanager.common.entity.PinnedShellScript
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Repository
interface PinnedShellScriptRepository : JpaRepository<PinnedShellScript, Int> {
    fun findAllByShellScriptIdIn(shellScriptIds: Collection<Int>): List<PinnedShellScript>

    /** Target pairs only — avoids materialising the entities and their to-ones. */
    @Query("select p.id as pinnedItemId, p.shellScriptId as shellScriptId from PinnedShellScript p")
    fun findAllTargets(): List<PinnedShellScriptTarget>
}
