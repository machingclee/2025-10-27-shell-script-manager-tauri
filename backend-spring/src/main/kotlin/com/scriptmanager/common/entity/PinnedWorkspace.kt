package com.scriptmanager.common.entity

import dev.james.processor.GenerateDTO
import jakarta.persistence.*
import org.hibernate.annotations.DynamicInsert
import org.hibernate.annotations.Generated

/**
 * A user-created group of pinned items — the pinned-area analogue of a
 * workspace. Each pin has at most one [PinnedWorkspaceItem] membership.
 *
 * Not to be confused with [PinnedFolder], which is the folder specialization of
 * a pin whose *target* is a scripts_folder.
 */
@Entity
@GenerateDTO
@DynamicInsert
@Table(name = "pinned_workspace", indexes = [Index(columnList = "id")])
class PinnedWorkspace(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Int? = null,

    @Column(name = "name", nullable = false)
    var name: String = "",

    @Column(name = "ordering", nullable = false)
    var ordering: Int = 0,

    @Column(name = "created_at")
    @Generated
    val createdAt: Double? = null,

    @Column(name = "created_at_hk")
    @Generated
    val createdAtHk: String? = null,
) {
    /** Aggregate members: one join row per pinned item filed into this group. */
    @OneToMany(
        mappedBy = "workspace",
        fetch = FetchType.LAZY,
        cascade = [CascadeType.REMOVE]
    )
    var workspaceItems: MutableSet<PinnedWorkspaceItem> = mutableSetOf()
}
