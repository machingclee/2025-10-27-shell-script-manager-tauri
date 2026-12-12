package com.scriptmanager.repository

import com.scriptmanager.common.entity.PinnedItem
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Repository
interface PinnedItemRepository : JpaRepository<PinnedItem, Int> {

    /**
     * Pins that still have a specialization row.
     *
     * A `pinned_item` whose `pinned_folder` / `pinned_shell_script` row is gone
     * cannot be materialized: the target id is a primitive, and Hibernate
     * refuses the null. One such row used to fail the whole list, so an undo
     * that had already put a pin back never showed up.
     */
    @Query(
        """
        select p from PinnedItem p
        where exists (select s.id from PinnedShellScript s where s.id = p.id)
           or exists (select f.id from PinnedFolder f where f.id = p.id)
        order by p.ordering asc, p.id asc
        """
    )
    fun findAllOrderByOrdering(): List<PinnedItem>

    /** Base columns only — never materialises the polymorphic entities. */
    @Query(
        """
        select p.id as id, p.ordering as ordering,
               p.createdAt as createdAt, p.createdAtHk as createdAtHk
        from PinnedItem p
        order by p.ordering asc, p.id asc
        """
    )
    fun findAllRows(): List<PinnedItemRow>

    /**
     * Deletes [PinnedItem] rows whose specialization row is gone. A `scripts_folder`
     * / `shell_script` delete cascades into `pinned_folder` / `pinned_shell_script`
     * (ON DELETE CASCADE) but leaves the parent `pinned_item` behind, so the pins
     * would otherwise survive as invisible rows.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
        value = """
            DELETE FROM pinned_item
            WHERE id NOT IN (SELECT pinned_item_id FROM pinned_folder)
              AND id NOT IN (SELECT pinned_item_id FROM pinned_shell_script)
        """,
        nativeQuery = true
    )
    fun deleteOrphans(): Int
}
