package com.scriptmanager.common.entity

import dev.james.processor.GenerateDTO
import jakarta.persistence.*
import org.hibernate.annotations.Cascade
import org.hibernate.annotations.CascadeType
import org.hibernate.annotations.DynamicInsert
import org.hibernate.annotations.Generated

enum class SystemLevel {
    SYSTEM, USER
}

@Entity
@GenerateDTO
@DynamicInsert
@Table(name = "scripts_folder", indexes = [Index(columnList = "id")])
class ScriptsFolder(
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

    @Enumerated(EnumType.STRING)
    @Column(name = "system_level", nullable = false)
    var systemLevel: SystemLevel = SystemLevel.USER
) {


    @OneToMany(fetch = FetchType.LAZY)
    @Cascade(CascadeType.ALL)
    @JoinTable(
        name = "rel_scriptsfolder_shellscript",
        joinColumns = [JoinColumn(name = "scripts_folder_id", referencedColumnName = "id")],
        inverseJoinColumns = [JoinColumn(name = "shell_script_id", referencedColumnName = "id")]
    )
    var shellScripts: MutableSet<ShellScript> = mutableSetOf()


    @OneToMany(fetch = FetchType.LAZY)
    @Cascade(CascadeType.ALL)
    @JoinTable(
        name = "rel_folder_folder",
        joinColumns = [JoinColumn(name = "parent_folder_id", referencedColumnName = "id")],
        inverseJoinColumns = [JoinColumn(name = "child_folder_id", referencedColumnName = "id")]
    )
    var subfolders: MutableSet<ScriptsFolder> = mutableSetOf()

    // Native image: no runtime HibernateProxy (BytecodeProvider=none).
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinTable(
        name = "rel_folder_folder",
        joinColumns = [JoinColumn(name = "child_folder_id", referencedColumnName = "id", insertable = false, updatable = false)],
        inverseJoinColumns = [JoinColumn(name = "parent_folder_id", referencedColumnName = "id", insertable = false, updatable = false)]
    )
    var parentFolder: ScriptsFolder? = null

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinTable(
        name = "rel_workspace_folder",
        joinColumns = [JoinColumn(name = "folder_id", referencedColumnName = "id", insertable = false, updatable = false)],
        inverseJoinColumns = [JoinColumn(name = "workspace_id", referencedColumnName = "id", insertable = false, updatable = false)]
    )
    var parentWorkspace: Workspace? = null


    fun removeAndReorderScripts(script: ShellScript) {
        shellScripts.removeIf { it.id == script.id }
        shellScripts.sortedBy { it.ordering }.forEachIndexed { idx, s ->
            s.ordering = idx
        }
    }

    fun addAndReorderScript(script: ShellScript) {
        script.ordering = -1
        shellScripts.add(script)
        shellScripts.sortedBy { it.ordering }.forEachIndexed { idx, s ->
            s.ordering = idx
        }
    }

    /**
     * Inserts [copy] immediately before [source].
     * Scripts from [source] onward move up by one. [copy] takes [source]'s
     * original ordering, so copy.ordering = source.ordering - 1 afterward.
     */
    fun addDuplicateBefore(source: ShellScript, copy: ShellScript) {
        val managedSource = shellScripts.find { it.id == source.id }
            ?: throw IllegalArgumentException("Script is not in this folder")
        val originalOrdering = managedSource.ordering
        shellScripts
            .filter { it.ordering >= originalOrdering }
            .forEach { it.ordering += 1 }
        copy.ordering = originalOrdering
        shellScripts.add(copy)
    }

    fun addAndReorderFolders(newSubfolder: ScriptsFolder) {
        newSubfolder.ordering = -1
        subfolders.add(newSubfolder)
        subfolders.sortedBy { it.ordering }.forEachIndexed { idx, f ->
            f.ordering = idx
        }
    }

    fun removeAndReorderFolders(folder: ScriptsFolder) {
        subfolders.remove(folder)
        subfolders.sortedBy { it.ordering }.forEachIndexed { idx, f ->
            f.ordering = idx
        }
    }

    /**
     * Pins that point at this folder. The pin side is `@ManyToOne`, so a folder
     * may be pinned several times; the pins own the FK and this is read-only.
     */
    @OneToMany(mappedBy = "scriptsFolder", fetch = FetchType.LAZY)
    var pinnedFolders: MutableSet<PinnedFolder> = mutableSetOf()

    fun getAllSubfolders(): Set<ScriptsFolder> {
        val allSubfolders = mutableSetOf<ScriptsFolder>()
        fun collectSubfolders(folder: ScriptsFolder) {
            folder.subfolders.forEach { subfolder ->
                allSubfolders.add(subfolder)
                collectSubfolders(subfolder)
            }
        }
        collectSubfolders(this)
        return allSubfolders
    }

    data class ScriptWithFolder(
        val script: ShellScript,
        val folder: ScriptsFolder
    )

    fun getAllShellScripts(): Set<ScriptWithFolder> {
        val allScripts = mutableSetOf<ScriptWithFolder>()
        fun collectScripts(folder: ScriptsFolder) {
            folder.shellScripts.forEach { script ->
                allScripts.add(ScriptWithFolder(script, folder))
            }
            folder.subfolders.forEach { subfolder ->
                collectScripts(subfolder)
            }
        }
        collectScripts(this)
        return allScripts
    }
}





