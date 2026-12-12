package com.scriptmanager.repository

import com.scriptmanager.common.entity.Tag
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

@Repository
interface TagRepository : JpaRepository<Tag, Int> {
    fun findByNameIgnoreCase(name: String): Tag?

    @Query("select t from Tag t order by lower(t.name) asc")
    fun findAllOrderByName(): List<Tag>

    /**
     * Scalar projection, deliberately not `findAll().filter { ... }`.
     *
     * `DeleteTagFolderHandler` needs the member ids *before* deleting the folder.
     * Loading the `Tag` rows would leave managed entities whose eager
     * `tagFolder` association points at the folder being deleted, and the next
     * flush fails with `TransientPropertyValueException`. Ids load no entities.
     */
    @Query("select t.id from Tag t where t.tagFolderId = :tagFolderId")
    fun findIdsByTagFolderId(@Param("tagFolderId") tagFolderId: Int): List<Int>
}
