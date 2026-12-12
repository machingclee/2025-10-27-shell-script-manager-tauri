package com.scriptmanager.common.entity

import jakarta.persistence.*
import org.hibernate.annotations.DynamicInsert

/**
 * Specialization of [PinnedItem] for a pinned scripts_folder. Joined inheritance:
 * `pinned_folder.pinned_item_id` is the PK join to `pinned_item.id` (UNIQUE, so
 * 1:1 — a pin has exactly one specialization).
 */
@Entity
@DynamicInsert
@Table(name = "pinned_folder", indexes = [Index(columnList = "id")])
@PrimaryKeyJoinColumn(name = "pinned_item_id")
@DiscriminatorValue("FOLDER")
class PinnedFolder(
    @Column(name = "scripts_folder_id", nullable = false)
    val scriptsFolderId: Int,

    ordering: Int = 0,
) : PinnedItem(ordering = ordering) {

    /** Computed, not a field: the JPA no-arg constructor must not leave it null. */
    @get:Transient
    override val itemType: PinnedItemType
        get() = PinnedItemType.FOLDER

    /** The folder this pin points at. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "scripts_folder_id", insertable = false, updatable = false)
    var scriptsFolder: ScriptsFolder? = null
}
