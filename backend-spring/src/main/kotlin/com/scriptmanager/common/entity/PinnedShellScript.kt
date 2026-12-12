package com.scriptmanager.common.entity

import dev.james.processor.GenerateDTO
import jakarta.persistence.*
import org.hibernate.annotations.DynamicInsert

/**
 * Specialization of [PinnedItem] for a pinned shell_script (markdown included).
 * Joined inheritance through `pinned_shell_script.pinned_item_id` (UNIQUE, 1:1).
 */
@Entity
@GenerateDTO
@DynamicInsert
@Table(name = "pinned_shell_script", indexes = [Index(columnList = "id")])
@PrimaryKeyJoinColumn(name = "pinned_item_id")
@DiscriminatorValue("SHELL_SCRIPT")
class PinnedShellScript(
    @Column(name = "shell_script_id", nullable = false)
    val shellScriptId: Int,

    ordering: Int = 0,
) : PinnedItem(ordering = ordering) {

    /** Computed, not a field: the JPA no-arg constructor must not leave it null. */
    @get:Transient
    override val itemType: PinnedItemType
        get() = PinnedItemType.SHELL_SCRIPT

    /** The script (or markdown) this pin points at. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "shell_script_id", insertable = false, updatable = false)
    var shellScript: ShellScript? = null
}
