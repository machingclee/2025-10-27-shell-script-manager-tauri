package com.scriptmanager.repository

import com.scriptmanager.common.entity.PinnedFolder
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Repository
interface PinnedFolderRepository : JpaRepository<PinnedFolder, Int> {
    /** Target pairs only — avoids materialising the entities and their to-ones. */
    @Query("select p.id as pinnedItemId, p.scriptsFolderId as scriptsFolderId from PinnedFolder p")
    fun findAllTargets(): List<PinnedFolderTarget>
}
