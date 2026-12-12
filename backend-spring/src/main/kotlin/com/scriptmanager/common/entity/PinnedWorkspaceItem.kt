package com.scriptmanager.common.entity

import jakarta.persistence.*
import org.hibernate.annotations.DynamicInsert
import org.hibernate.annotations.Generated

/**
 * Join row of the `rel_pinnedworkspace_pinneditem` aggregate relation. It is a
 * *membership*: `pinned_item_id` is UNIQUE, so a pin is filed into at most one
 * [PinnedWorkspace] and [ordering] is that single position.
 */
@Entity
@DynamicInsert
@Table(name = "rel_pinnedworkspace_pinneditem", indexes = [Index(columnList = "id")])
class PinnedWorkspaceItem(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Int? = null,

    @Column(name = "pinned_workspace_id", nullable = false)
    var pinnedWorkspaceId: Int,

    @Column(name = "pinned_item_id", nullable = false)
    var pinnedItemId: Int,

    @Column(name = "ordering", nullable = false)
    var ordering: Int = 0,

    @Column(name = "created_at")
    @Generated
    val createdAt: Double? = null,

    @Column(name = "created_at_hk")
    @Generated
    val createdAtHk: String? = null,
) {
    // Native image: no runtime HibernateProxy (BytecodeProvider=none), so to-one
    // associations stay EAGER and read-only — the scalar FK columns above are the
    // write path.
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "pinned_workspace_id", insertable = false, updatable = false)
    var workspace: PinnedWorkspace? = null

    /** The pin this membership belongs to (unique, so 1:1). */
    @OneToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "pinned_item_id", insertable = false, updatable = false)
    var pinnedItem: PinnedItem? = null
}
