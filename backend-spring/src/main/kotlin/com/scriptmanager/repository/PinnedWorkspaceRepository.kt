package com.scriptmanager.repository

import com.scriptmanager.common.entity.PinnedWorkspace
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Repository
interface PinnedWorkspaceRepository : JpaRepository<PinnedWorkspace, Int> {
    @Query("select w from PinnedWorkspace w order by w.ordering asc, w.id asc")
    fun findAllOrderByOrdering(): List<PinnedWorkspace>
}
