package com.scriptmanager.common.config

import com.scriptmanager.boundedcontext.history.command.ApplyHistoryCommand
import com.scriptmanager.boundedcontext.history.command.PushHistoryStepCommand
import com.scriptmanager.boundedcontext.history.event.HistoryAppliedEvent
import com.scriptmanager.boundedcontext.history.event.HistoryUndoRedoReadyEvent
import com.scriptmanager.boundedcontext.history.service.HistoryDirection
import com.scriptmanager.boundedcontext.history.service.HistoryStatus
import com.scriptmanager.boundedcontext.scriptmanager.command.appstate.UpdateAppStateCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.eventlog.CleanOldLogsCommand
import com.scriptmanager.boundedcontext.scriptmanager.command.folder.*
import com.scriptmanager.boundedcontext.scriptmanager.command.historyreplay.*
import com.scriptmanager.boundedcontext.scriptmanager.command.pinned.*
import com.scriptmanager.boundedcontext.scriptmanager.command.script.*
import com.scriptmanager.boundedcontext.scriptmanager.command.tag.*
import com.scriptmanager.boundedcontext.scriptmanager.command.workspace.*
import com.scriptmanager.boundedcontext.scriptmanager.event.*
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.AssignedTagSnapshot
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.FolderSnapshot
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.FolderTreeSnapshot
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.PinnedItemSnapshot
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.ScriptSnapshot
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.TagFolderSnapshot
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.TagSnapshot
import com.scriptmanager.boundedcontext.scriptmanager.snapshot.WorkspaceSnapshot
import com.scriptmanager.common.dto.CreatePinnedWorkspaceRequest
import com.scriptmanager.common.dto.MovePinnedItemRequest
import com.scriptmanager.common.dto.PinFolderRequest
import com.scriptmanager.common.dto.PinScriptRequest
import com.scriptmanager.common.dto.PinnedFolderInfo
import com.scriptmanager.common.dto.PinnedItemResponse
import com.scriptmanager.common.dto.PinnedItemWorkspaceRef
import com.scriptmanager.common.dto.PinnedWorkspaceBrief
import com.scriptmanager.common.dto.ScriptPinInfo
import com.scriptmanager.common.dto.PinnedScriptInfo
import com.scriptmanager.common.dto.ReorderPinnedItemsRequest
import com.scriptmanager.common.dto.ReorderPinnedWorkspacesRequest
import com.scriptmanager.common.dto.SetPinnedItemWorkspaceRequest
import com.scriptmanager.common.dto.UpdatePinnedWorkspaceRequest
import com.scriptmanager.common.dto.ScriptAssignedTagResponse
import com.scriptmanager.common.dto.ShellScriptResponse
import com.scriptmanager.common.entity.*
import org.springframework.aot.hint.MemberCategory
import org.springframework.aot.hint.RuntimeHints
import org.springframework.aot.hint.RuntimeHintsRegistrar
import org.springframework.aot.hint.TypeReference
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.ImportRuntimeHints

/**
 * Registers runtime hints for GraalVM Native Image.
 * This ensures all Command, Event, and DTO classes can be properly
 * serialized/deserialized by Jackson in native images.
 */
class NativeHintsRegistrar : RuntimeHintsRegistrar {
    override fun registerHints(hints: RuntimeHints, classLoader: ClassLoader?) {
        // Register all Event classes
        registerForReflection(
            hints,
            AppStateUpdatedEvent::class.java,
            FolderCreatedEvent::class.java,
            FolderUpdatedEvent::class.java,
            FolderDeletedEvent::class.java,
            FoldersReorderedEvent::class.java,
            SubfolderAddedEvent::class.java,
            ScriptCreatedEvent::class.java,
            ScriptUpdatedEvent::class.java,
            ScriptDeletedEvent::class.java,
            ScriptsReorderedEvent::class.java,
            ScriptMovedToFolderEvent::class.java,
            TagAssignedToScriptEvent::class.java,
            TagUnassignedFromScriptEvent::class.java,
            ScriptDuplicatedEvent::class.java,
            WorkspaceCreatedEvent::class.java,
            WorkspaceUpdatedEvent::class.java,
            WorkspaceStatusUpdatedEvent::class.java,
            WorkspaceDeletedEvent::class.java,
            WorkspacesReorderedEvent::class.java,
            FolderAddedToWorkspaceEvent::class.java,
            FolderRemovedFromWorkspaceEvent::class.java,
            WorkspaceFoldersReorderedEvent::class.java,
            FolderCreatedInWorkspaceEvent::class.java,
            ScriptHistoryCreatedEvent::class.java,
            ScriptExecutedEvent::class.java,
            MarkdownCreatedEvent::class.java,
            MarkdownUpdatedEvent::class.java,
            TagCreatedEvent::class.java,
            LogsCleanedEvent::class.java,
            TagUpdatedEvent::class.java,
            TagDeletedEvent::class.java,
            TagFolderCreatedEvent::class.java,
            TagFolderUpdatedEvent::class.java,
            TagFolderDeletedEvent::class.java,
            TagFoldersReorderedEvent::class.java,
            FolderPinnedEvent::class.java,
            ShellScriptPinnedEvent::class.java,
            PinnedItemUnpinnedEvent::class.java,
            PinnedItemsReorderedEvent::class.java,
            PinnedWorkspaceCreatedEvent::class.java,
            PinnedWorkspaceUpdatedEvent::class.java,
            PinnedWorkspaceDeletedEvent::class.java,
            PinnedWorkspacesReorderedEvent::class.java,
            PinnedItemWorkspaceChangedEvent::class.java,
            PinnedItemMovedEvent::class.java,
            HistoryUndoRedoReadyEvent::class.java,
            HistoryAppliedEvent::class.java
        )

        // Register all Command classes. Jackson (domain-util audit) uses a
        // vanilla ObjectMapper with FAIL_ON_EMPTY_BEANS=false — a type whose
        // getters are not registered serializes to `{}` with no error.
        registerForReflection(
            hints,
            CreateFolderCommand::class.java,
            CreateFolderInWorkspaceCommand::class.java,
            CreateScriptCommand::class.java,
            CreateMarkdownCommand::class.java,
            CreateScriptHistoryCommand::class.java,
            CreateWorkspaceCommand::class.java,
            UpdateFolderCommand::class.java,
            UpdateScriptCommand::class.java,
            UpdateMarkdownCommand::class.java,
            UpdateWorkspaceCommand::class.java,
            UpdateWorkspaceStatusCommand::class.java,
            UpdateAppStateCommand::class.java,
            DeleteFolderCommand::class.java,
            DeleteScriptCommand::class.java,
            DeleteWorkspaceCommand::class.java,
            ReorderFoldersCommand::class.java,
            ReorderScriptsCommand::class.java,
            ReorderWorkspacesCommand::class.java,
            ReorderWorkspaceFoldersCommand::class.java,
            MoveFolderToWorkspaceCommand::class.java,
            AddSubfolderCommand::class.java,
            RemoveFolderFromWorkspaceCommand::class.java,
            MoveScriptToFolderCommand::class.java,
            AssignTagToScriptCommand::class.java,
            UnassignTagFromScriptCommand::class.java,
            DuplicateScriptCommand::class.java,
            CreateTagCommand::class.java,
            CleanOldLogsCommand::class.java,
            UpdateTagCommand::class.java,
            DeleteTagCommand::class.java,
            CreateTagFolderCommand::class.java,
            UpdateTagFolderCommand::class.java,
            DeleteTagFolderCommand::class.java,
            ReorderTagFoldersCommand::class.java,
            PinFolderCommand::class.java,
            PinShellScriptCommand::class.java,
            UnpinItemCommand::class.java,
            ReorderPinnedItemsCommand::class.java,
            CreatePinnedWorkspaceCommand::class.java,
            UpdatePinnedWorkspaceCommand::class.java,
            DeletePinnedWorkspaceCommand::class.java,
            ReorderPinnedWorkspacesCommand::class.java,
            SetPinnedItemWorkspaceCommand::class.java,
            MovePinnedItemCommand::class.java,
            // Undo / redo: the bus audits every command it sends, including these,
            // so the replay commands need reflection metadata of their own. The
            // snapshots they carry are read by `JsonIgnore`-free getters on the
            // event only as strings, but the commands themselves still serialise.
            ApplyHistoryCommand::class.java,
            PushHistoryStepCommand::class.java,
            RestoreScriptCommand::class.java,
            RestoreFolderTreeCommand::class.java,
            RestoreWorkspaceCommand::class.java,
            RestoreTagCommand::class.java,
            RestoreTagFolderCommand::class.java,
            RestorePinnedItemCommand::class.java,
            RestoreScriptLocationCommand::class.java,
            RestoreFolderWorkspaceCommand::class.java
        )

        // Register Entity/DTO classes
        registerForReflection(
            hints,
            ApplicationState::class.java,
            Event::class.java,
            EventDTO::class.java,
            HistoricalShellScriptDTO::class.java,
            ScriptsFolderDTO::class.java,
            ShellScriptDTO::class.java,
            // GET /scripts/{id} returns this shape (it embeds assignedTags), just
            // like the folder listing the script card is rendered from.
            ShellScriptResponse::class.java,
            WorkspaceDTO::class.java,
            TagDTO::class.java,
            AssignedTagDTO::class.java,
            TagFolderDTO::class.java,
            ScriptAssignedTagResponse::class.java,
            PinnedItem::class.java,
            PinnedFolder::class.java,
            PinnedShellScript::class.java,
            PinnedItemType::class.java,
            PinnedItemDTO::class.java,
            PinnedShellScriptDTO::class.java,
            PinnedItemResponse::class.java,
            PinnedFolderInfo::class.java,
            PinnedScriptInfo::class.java,
            PinFolderRequest::class.java,
            PinScriptRequest::class.java,
            ReorderPinnedItemsRequest::class.java,
            // Undo / redo responses and the snapshot payloads the replay
            // commands carry through the audit log.
            HistoryStatus::class.java,
            HistoryDirection::class.java,
            AssignedTagSnapshot::class.java,
            ScriptSnapshot::class.java,
            FolderSnapshot::class.java,
            FolderTreeSnapshot::class.java,
            WorkspaceSnapshot::class.java,
            TagSnapshot::class.java,
            TagFolderSnapshot::class.java,
            PinnedItemSnapshot::class.java,
            PinnedWorkspace::class.java,
            PinnedWorkspaceItem::class.java,
            PinnedWorkspaceDTO::class.java,
            PinnedItemWorkspaceRef::class.java,
            SetPinnedItemWorkspaceRequest::class.java,
            CreatePinnedWorkspaceRequest::class.java,
            UpdatePinnedWorkspaceRequest::class.java,
            ReorderPinnedWorkspacesRequest::class.java,
            MovePinnedItemRequest::class.java,
            ScriptPinInfo::class.java,
            PinnedWorkspaceBrief::class.java
        )
    }

    private fun registerForReflection(hints: RuntimeHints, vararg classes: Class<*>) {
        classes.forEach { clazz ->
            hints.reflection().registerType(
                clazz,
                MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                MemberCategory.INVOKE_DECLARED_METHODS,
                MemberCategory.DECLARED_FIELDS
            )
        }
    }
}

/**
 * Hibernate 7.2 generates a `*_$logger` class per `@MessageLogger` interface.
 * JBoss Logging loads those via `Class.forName`, which native-image drops unless
 * they are registered. GraalVM reachability metadata 0.11.1 only covers
 * hibernate-core 7.1, and Spring Boot 4.0.2+ no longer ships Hibernate72RuntimeHints.
 */
class Hibernate72LoggerHints : RuntimeHintsRegistrar {
    override fun registerHints(hints: RuntimeHints, classLoader: ClassLoader?) {
        HIBERNATE_72_LOGGERS.forEach { name ->
            hints.reflection().registerType(
                TypeReference.of(name),
                MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                MemberCategory.INVOKE_PUBLIC_METHODS
            )
        }
        hints.resources().registerPattern("org/hibernate/**/*.i18n.properties")

        // kotlin-reflect / Spring Data KotlinBeanInfoFactory call Parameter.getName()
        hints.reflection().registerType(
            TypeReference.of("java.lang.reflect.Parameter"),
            MemberCategory.INVOKE_DECLARED_METHODS,
            MemberCategory.INVOKE_PUBLIC_METHODS,
            MemberCategory.INVOKE_DECLARED_CONSTRUCTORS
        )
        hints.reflection().registerType(
            TypeReference.of("java.lang.reflect.Method"),
            MemberCategory.INVOKE_DECLARED_METHODS,
            MemberCategory.INVOKE_PUBLIC_METHODS
        )
        hints.reflection().registerType(
            TypeReference.of("java.lang.reflect.Constructor"),
            MemberCategory.INVOKE_DECLARED_METHODS,
            MemberCategory.INVOKE_PUBLIC_METHODS
        )
        hints.reflection().registerType(
            TypeReference.of("java.lang.reflect.Executable"),
            MemberCategory.INVOKE_DECLARED_METHODS,
            MemberCategory.INVOKE_PUBLIC_METHODS
        )

        // Jackson kotlin module introspects emptyList()/emptySet() as these classes.
        listOf(
            "kotlin.collections.EmptyList",
            "kotlin.collections.EmptySet",
            "kotlin.collections.EmptyMap",
            "kotlin.collections.EmptyIterator",
        ).forEach { name ->
            hints.reflection().registerType(
                TypeReference.of(name),
                MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                MemberCategory.INVOKE_PUBLIC_METHODS,
                MemberCategory.INVOKE_DECLARED_METHODS,
                MemberCategory.DECLARED_FIELDS
            )
        }

        // springdoc MethodParameterPojoExtractor and kotlin-reflect call
        // RecordComponent.getAccessor() while building /v3/api-docs.
        hints.reflection().registerType(
            TypeReference.of("java.lang.reflect.RecordComponent"),
            MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
            MemberCategory.INVOKE_PUBLIC_METHODS,
            MemberCategory.INVOKE_DECLARED_METHODS,
            MemberCategory.DECLARED_FIELDS
        )
        hints.reflection().registerType(
            TypeReference.of("java.lang.Class"),
            MemberCategory.INVOKE_DECLARED_METHODS,
            MemberCategory.INVOKE_PUBLIC_METHODS
        )
        listOf(
            "java.beans.Introspector",
            "java.beans.BeanInfo",
            "java.beans.PropertyDescriptor",
        ).forEach { name ->
            hints.reflection().registerType(
                TypeReference.of(name),
                MemberCategory.INVOKE_PUBLIC_METHODS,
                MemberCategory.INVOKE_DECLARED_CONSTRUCTORS
            )
        }

        // GraalVM requires every record accessor on types that call
        // Class.getRecordComponents(). domain-util /docs/commands returns
        // FlowResponseDTO, a Java record with nested record DTOs.
        DOMAIN_UTIL_RECORDS.forEach { name ->
            hints.reflection().registerType(
                TypeReference.of(name),
                MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                MemberCategory.INVOKE_PUBLIC_METHODS,
                MemberCategory.INVOKE_DECLARED_METHODS,
                MemberCategory.DECLARED_FIELDS
            )
        }
    }

    companion object {
        val DOMAIN_UTIL_RECORDS = listOf(
            "com.machingclee.domain.util.common.dto.FlowResponseDTO",
            "com.machingclee.domain.util.common.dto.CommandEventFlowDTO",
            "com.machingclee.domain.util.common.dto.CommandPayloadDTO",
            "com.machingclee.domain.util.common.dto.EventPayloadDTO",
            "com.machingclee.domain.util.common.dto.QueryFlowDTO",
            "com.machingclee.domain.util.common.dto.QueryPayloadDTO",
            "com.machingclee.domain.util.common.dto.PolicyDetailDTO",
            "com.machingclee.domain.util.common.dto.PolicyFlowEntryDTO",
            "com.machingclee.domain.util.common.dto.FactoryMethodDTO",
            "com.machingclee.domain.util.common.dto.EntityNodeDTO",
            "com.machingclee.domain.util.common.dto.EntityRelationDTO",
            "com.machingclee.domain.util.common.dto.EntityMethodDTO",
            "com.machingclee.domain.util.common.dto.ServiceNodeDTO",
            "com.machingclee.domain.util.common.dto.ServiceMethodDTO",
            "com.machingclee.domain.util.common.dto.InvolvedEntityDTO",
            "com.machingclee.domain.util.common.bytecodescanner.AuthRoleAnnotationConfig",
            "com.machingclee.domain.util.common.ExecutionContext",
            "com.machingclee.domain.util.controller.DocController\$APIResponseDTO",
            "com.machingclee.domain.util.common.bytecodescanner.ControllerQueryScanner\$EndpointInfo",
            "com.machingclee.domain.util.common.bytecodescanner.ControllerCommandScanner\$EndpointInfo",
            "com.machingclee.domain.util.common.bytecodescanner.helper.CascadeEntityResolver\$InvolvedEntity",
            "com.machingclee.domain.util.common.bytecodescanner.EntityTypeScanner\$CalleeRef",
            "com.machingclee.domain.util.common.factory.EntityGraphService\$RelationMeta",
            "com.machingclee.domain.util.common.factory.EntityGraphService\$JoinColumnMeta",
        )
        val HIBERNATE_72_LOGGERS = listOf(
            "org.hibernate.action.internal.ActionLogging_\$logger",
            "org.hibernate.boot.BootLogging_\$logger",
            "org.hibernate.boot.archive.scan.internal.ScannerLogger_\$logger",
            "org.hibernate.boot.beanvalidation.BeanValidationLogger_\$logger",
            "org.hibernate.boot.jaxb.JaxbLogger_\$logger",
            "org.hibernate.bytecode.enhance.internal.BytecodeEnhancementLogging_\$logger",
            "org.hibernate.bytecode.enhance.spi.interceptor.BytecodeInterceptorLogging_\$logger",
            "org.hibernate.cache.spi.SecondLevelCacheLogger_\$logger",
            "org.hibernate.collection.internal.CollectionLogger_\$logger",
            "org.hibernate.context.internal.CurrentSessionLogging_\$logger",
            "org.hibernate.dialect.DialectLogging_\$logger",
            "org.hibernate.engine.internal.NaturalIdLogging_\$logger",
            "org.hibernate.engine.internal.PersistenceContextLogging_\$logger",
            "org.hibernate.engine.internal.SessionMetricsLogger_\$logger",
            "org.hibernate.engine.internal.VersionLogger_\$logger",
            "org.hibernate.engine.jdbc.JdbcLogging_\$logger",
            "org.hibernate.engine.jdbc.batch.JdbcBatchLogging_\$logger",
            "org.hibernate.engine.jdbc.connections.internal.ConnectionProviderLogging_\$logger",
            "org.hibernate.engine.jdbc.env.internal.LobCreationLogging_\$logger",
            "org.hibernate.engine.jdbc.spi.SQLExceptionLogging_\$logger",
            "org.hibernate.event.internal.EntityCopyLogging_\$logger",
            "org.hibernate.event.internal.EventListenerLogging_\$logger",
            "org.hibernate.id.UUIDLogger_\$logger",
            "org.hibernate.id.enhanced.OptimizerLogger_\$logger",
            "org.hibernate.id.enhanced.SequenceGeneratorLogger_\$logger",
            "org.hibernate.id.enhanced.TableGeneratorLogger_\$logger",
            "org.hibernate.internal.CoreMessageLogger_\$logger",
            "org.hibernate.internal.SessionFactoryLogging_\$logger",
            "org.hibernate.internal.SessionFactoryRegistryMessageLogger_\$logger",
            "org.hibernate.internal.SessionLogging_\$logger",
            "org.hibernate.internal.log.ConnectionAccessLogger_\$logger",
            "org.hibernate.internal.log.ConnectionInfoLogger_\$logger",
            "org.hibernate.internal.log.DeprecationLogger_\$logger",
            "org.hibernate.internal.log.IncubationLogger_\$logger",
            "org.hibernate.internal.log.StatisticsLogger_\$logger",
            "org.hibernate.internal.log.UrlMessageBundle_\$logger",
            "org.hibernate.jpa.internal.JpaLogger_\$logger",
            "org.hibernate.loader.ast.internal.MultiKeyLoadLogging_\$logger",
            "org.hibernate.metamodel.mapping.MappingModelCreationLogging_\$logger",
            "org.hibernate.query.QueryLogging_\$logger",
            "org.hibernate.query.hql.HqlLogging_\$logger",
            "org.hibernate.resource.beans.internal.BeansMessageLogger_\$logger",
            "org.hibernate.resource.jdbc.internal.LogicalConnectionLogging_\$logger",
            "org.hibernate.resource.jdbc.internal.ResourceRegistryLogger_\$logger",
            "org.hibernate.resource.transaction.backend.jta.internal.JtaLogging_\$logger",
            "org.hibernate.resource.transaction.internal.SynchronizationLogging_\$logger",
            "org.hibernate.service.internal.ServiceLogger_\$logger",
            "org.hibernate.sql.ast.tree.SqlAstTreeLogger_\$logger",
            "org.hibernate.sql.exec.SqlExecLogger_\$logger",
            "org.hibernate.sql.model.ModelMutationLogging_\$logger",
            "org.hibernate.sql.results.LoadingLogger_\$logger",
            "org.hibernate.sql.results.ResultsLogger_\$logger",
            "org.hibernate.sql.results.graph.embeddable.EmbeddableLoadingLogger_\$logger"
        )
    }
}

/**
 * H2 mixed mode (`AUTO_SERVER=TRUE`) starts a TCP server from
 * `Database.startServer` → `Server.createTcpServer`. Native-image cannot
 * prove that runtime JDBC flag is true, so these types would otherwise be
 * tree-shaken and the shipped binary would still lock the file exclusively.
 */
class H2AutoServerHints : RuntimeHintsRegistrar {
    override fun registerHints(hints: RuntimeHints, classLoader: ClassLoader?) {
        H2_AUTO_SERVER_TYPES.forEach { name ->
            hints.reflection().registerType(
                TypeReference.of(name),
                MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                MemberCategory.INVOKE_DECLARED_METHODS,
                MemberCategory.INVOKE_PUBLIC_METHODS,
                MemberCategory.DECLARED_FIELDS
            )
        }
    }

    companion object {
        private val H2_AUTO_SERVER_TYPES = listOf(
            "org.h2.tools.Server",
            "org.h2.server.Service",
            "org.h2.server.ShutdownHandler",
            "org.h2.server.TcpServer",
            "org.h2.server.TcpServerThread",
            "org.h2.server.TcpServerThread\$CachedInputStream",
            "org.h2.engine.SessionRemote",
            "org.h2.util.NetUtils",
            "org.h2.value.Transfer"
        )
    }
}

@Configuration
@ImportRuntimeHints(
    NativeHintsRegistrar::class,
    Hibernate72LoggerHints::class,
    H2AutoServerHints::class
)
class NativeConfiguration

