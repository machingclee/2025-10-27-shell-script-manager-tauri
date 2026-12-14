package com.scriptmanager.common.entity

import dev.james.processor.GenerateDTO
import jakarta.persistence.*
import org.hibernate.annotations.DynamicInsert
import org.hibernate.annotations.Generated

@Entity
@GenerateDTO
@DynamicInsert
@Table(name = "shell_script", indexes = [Index(columnList = "id")])
class ShellScript(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Int? = null,

    @Column(name = "is_editing")
    var isEditing: Boolean = false,

    @Column(name = "name", nullable = false)
    var name: String = "",

    @Column(name = "command", nullable = false)
    var command: String = "",

    @Column(name = "ordering", nullable = false)
    var ordering: Int = 0,

    @Column(name = "locked")
    var locked: Boolean? = false,

    @Column(name = "show_shell")
    var showShell: Boolean = false,

    @Column(name = "created_at")
    @Generated
    val createdAt: Double? = null,

    @Column(name = "created_at_hk")
    @Generated
    val createdAtHk: String? = null,

    @Column(name = "is_markdown")
    val isMarkdown: Boolean,

    @Column(name = "use_math_font")
    var useMathFont: Boolean = false

) {
    // Native image forces BytecodeProvider=none, which cannot mint HibernateProxy
    // subclasses for lazy to-one. Collections can stay LAZY (PersistentSet).
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinTable(
        name = "rel_scriptsfolder_shellscript",
        joinColumns = [JoinColumn(name = "shell_script_id", referencedColumnName = "id", insertable = false, updatable = false)],
        inverseJoinColumns = [JoinColumn(name = "scripts_folder_id", referencedColumnName = "id", insertable = false, updatable = false)]
    )
    var parentFolder: ScriptsFolder? = null

    // Owning side. JoinColumn insertable/updatable stay at their default, true,
    // so assignedTags.add() inserts rel_shellscript_tag. ALL also persists a new
    // assigned_tag and removes those rows when the script is deleted. The Tag
    // catalog is a separate association and is not cascaded.
    @OneToMany(fetch = FetchType.LAZY, cascade = [CascadeType.ALL])
    @JoinTable(
        name = "rel_shellscript_tag",
        joinColumns = [JoinColumn(name = "shell_script_id", referencedColumnName = "id")],
        inverseJoinColumns = [JoinColumn(name = "assigned_tag_id", referencedColumnName = "id")]
    )
    var assignedTags: MutableSet<AssignedTag> = mutableSetOf()

    /**
     * Pins that point at this script. The pin side is `@ManyToOne`, so a script
     * may be pinned several times; the pins own the FK and this is read-only.
     */
    @OneToMany(mappedBy = "shellScript", fetch = FetchType.LAZY)
    var pinnedShellScripts: MutableSet<PinnedShellScript> = mutableSetOf()
}