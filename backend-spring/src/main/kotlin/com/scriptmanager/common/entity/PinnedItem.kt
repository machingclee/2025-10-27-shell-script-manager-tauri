package com.scriptmanager.common.entity

import dev.james.processor.GenerateDTO
import jakarta.persistence.*
import org.hibernate.annotations.DynamicInsert
import org.hibernate.annotations.Generated

/**
 * Polymorphic root of a pin: `pinned_item` holds the shared columns and
 * `item_type` is the discriminator, while [PinnedFolder] / [PinnedShellScript]
 * specialize it through joined inheritance (`pinned_folder.pinned_item_id` /
 * `pinned_shell_script.pinned_item_id`).
 *
 * A pin is therefore exactly one specialization, and at most one group member
 * (`PinnedWorkspaceItem`, whose own `pinnedItem` is `@OneToOne`) — every relation
 * around it is single-valued. The subtype/membership associations are owned by
 * the specialization and join rows, not by this base class.
 */
@Entity
@GenerateDTO
@DynamicInsert
@Table(name = "pinned_item", indexes = [Index(columnList = "id")])
@Inheritance(strategy = InheritanceType.JOINED)
@DiscriminatorColumn(name = "item_type", discriminatorType = DiscriminatorType.STRING)
abstract class PinnedItem(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Int? = null,

    @Column(name = "ordering", nullable = false)
    var ordering: Int = 0,

    @Column(name = "created_at")
    @Generated
    val createdAt: Double? = null,

    @Column(name = "created_at_hk")
    @Generated
    val createdAtHk: String? = null,
) {
    /** Fixed per subclass; the column itself is the JPA discriminator. */
    @get:Transient
    abstract val itemType: PinnedItemType

}
