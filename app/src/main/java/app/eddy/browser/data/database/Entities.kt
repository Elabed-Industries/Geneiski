package app.eddy.browser.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "history", indices = [Index("visitTime"), Index("host")])
data class HistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val host: String,
    val visitTime: Long,
)

sealed interface BookmarkItem {
    val position: Long
}

@Entity(tableName = "bookmarks", indices = [Index("folderId"), Index(value = ["url", "folderId"], unique = true)])
data class Bookmark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val folderId: Long = ROOT_FOLDER,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") override val position: Long = 0,
) : BookmarkItem {
    companion object {
        const val ROOT_FOLDER = 0L
    }
}

@Entity(tableName = "bookmark_folders")
data class BookmarkFolder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") override val position: Long = 0,
    /** The folder this one sits in; [Bookmark.ROOT_FOLDER] for the top level. */
    @ColumnInfo(defaultValue = "0") val parentId: Long = Bookmark.ROOT_FOLDER,
) : BookmarkItem

/** [id] and every folder nested inside it, at any depth. */
fun List<BookmarkFolder>.withDescendants(id: Long): Set<Long> {
    val found = mutableSetOf(id)
    var frontier = setOf(id)
    while (frontier.isNotEmpty()) {
        frontier = filter { it.parentId in frontier && found.add(it.id) }.map { it.id }.toSet()
    }
    return found
}

/** "Parent / Child" names from the top level down, for pickers. */
fun List<BookmarkFolder>.path(id: Long): String {
    val byId = associateBy { it.id }
    val names = generateSequence(byId[id]) { byId[it.parentId] }.take(size).map { it.name }.toList()
    return names.reversed().joinToString(" / ")
}

enum class DownloadStatus { QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELED }

@Entity(tableName = "downloads", indices = [Index("createdAt")])
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val fileName: String,
    val mimeType: String,
    val totalBytes: Long = -1,
    val downloadedBytes: Long = 0,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val createdAt: Long = System.currentTimeMillis(),
    val userAgent: String = "",
    val referer: String = "",
    val etag: String = "",
    val resumable: Boolean = true,
    val contentUri: String = "",
    val error: String = "",
    /** Incognito downloads are wiped when the last incognito tab closes. */
    @ColumnInfo(defaultValue = "0") val incognito: Boolean = false,
)

/** Per-host overrides. A null column means "use the global default" (or "ask" for prompts). */
@Entity(tableName = "site_settings")
data class SiteSettings(
    @PrimaryKey val host: String,
    val location: Int? = null,
    val camera: Int? = null,
    val microphone: Int? = null,
    val javascript: Int? = null,
    val popups: Int? = null,
    val thirdPartyCookies: Int? = null,
    val desktop: Int? = null,
    val contentBlocking: Int? = null,
    /** Page text size for this host as a percentage; null follows the global setting. */
    val textZoom: Int? = null,
) {
    companion object {
        const val ALLOW = 1
        const val BLOCK = 0
    }
}

/** A saved login. [password] is AES-GCM ciphertext (see PasswordVault); usernames and origins are stored as typed. */
@Entity(
    tableName = "logins",
    indices = [Index(value = ["origin", "username"], unique = true), Index("origin")],
)
data class LoginEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Scheme, host and port, e.g. https://example.com. Autofill matches this exactly. */
    val origin: String,
    val username: String,
    val password: String,
    val createdAt: Long,
    val updatedAt: Long,
    val lastUsedAt: Long = 0,
)

/** Origins where the user chose "Never save". */
@Entity(tableName = "login_blocklist")
data class LoginBlock(@PrimaryKey val origin: String)

/** A persisted Gemini Biotech Agent chat session stored locally in Room. */
@Entity(
    tableName = "ai_chat_sessions",
    indices = [Index("updatedAt")],
)
data class AiChatSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(defaultValue = "") val omicsModality: String = "",
    @ColumnInfo(defaultValue = "") val preview: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "0") val messageCount: Int = 0,
)

/** Individual user or Gemini message inside an [AiChatSessionEntity], including serialized tool steps and citations. */
@Entity(
    tableName = "ai_chat_messages",
    foreignKeys = [
        androidx.room.ForeignKey(
            entity = AiChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = androidx.room.ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId"), Index("createdAt")],
)
data class AiChatMessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val isUser: Boolean,
    val text: String,
    @ColumnInfo(defaultValue = "[]") val stepsJson: String = "[]",
    @ColumnInfo(defaultValue = "[]") val citationsJson: String = "[]",
    val error: String? = null,
    val createdAt: Long,
)

/** Weighted multi-criteria decision matrix persisted in the Room SQL database. */
@Entity(
    tableName = "decision_matrices",
    indices = [Index("updatedAt")],
)
data class DecisionMatrixEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(defaultValue = "") val description: String = "",
    @ColumnInfo(defaultValue = "[]") val criteriaJson: String = "[]",
    @ColumnInfo(defaultValue = "SCORE_DESC") val sortMode: String = "SCORE_DESC",
    @ColumnInfo(defaultValue = "") val aiSummary: String = "",
    val createdAt: Long,
    val updatedAt: Long,
)

/** Candidate option scored and ranked within a [DecisionMatrixEntity]. */
@Entity(
    tableName = "decision_candidates",
    foreignKeys = [
        androidx.room.ForeignKey(
            entity = DecisionMatrixEntity::class,
            parentColumns = ["id"],
            childColumns = ["matrixId"],
            onDelete = androidx.room.ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("matrixId"), Index("weightedScore")],
)
data class DecisionCandidateEntity(
    @PrimaryKey val id: String,
    val matrixId: String,
    val name: String,
    @ColumnInfo(defaultValue = "") val notes: String = "",
    @ColumnInfo(defaultValue = "{}") val scoresJson: String = "{}",
    @ColumnInfo(defaultValue = "0.0") val weightedScore: Double = 0.0,
    @ColumnInfo(defaultValue = "") val aiVerdict: String = "",
    val createdAt: Long,
    val updatedAt: Long,
)

/** Log of local documents/files analyzed by Gemini and stored in the Room SQL database. */
@Entity(
    tableName = "analyzed_documents",
    indices = [Index("createdAt")],
)
data class AnalyzedDocumentEntity(
    @PrimaryKey val id: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val summary: String,
    val sessionId: String,
    val createdAt: Long,
)

@Entity(
    tableName = "stark_projects",
    indices = [Index("updatedAt")],
)
data class StarkProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val domain: String,
    val description: String,
    val pinned: Boolean = false,
    val updatedLabel: String = "Today",
    val workCount: Int = 0,
    val artifactCount: Int = 0,
    val lastZipName: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "stark_work_sessions",
    indices = [Index("updatedAt"), Index("projectId")],
)
data class StarkWorkSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val projectId: String? = null,
    val pinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "stark_work_messages",
    foreignKeys = [
        androidx.room.ForeignKey(
            entity = StarkWorkSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = androidx.room.ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId"), Index("createdAt")],
)
data class StarkWorkMessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val role: String,
    val content: String,
    val routeLabel: String = "",
    val modelUsed: String = "",
    val cleaningSummary: String? = null,
    val workflowStepsJson: String = "[]",
    val chartsJson: String = "[]",
    val attachedFilesJson: String = "[]",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "stark_artifacts",
    indices = [Index("createdAt"), Index("projectId")],
)
data class StarkArtifactEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val subtitle: String,
    val projectId: String? = null,
    val downloadUrl: String? = null,
    val localFilePath: String? = null,
    val previewMarkdown: String = "",
    val chartJson: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "stark_terminal_entries",
    indices = [Index("createdAt")],
)
data class StarkTerminalEntryEntity(
    @PrimaryKey val id: String,
    val command: String,
    val stdout: String,
    val stderr: String = "",
    val exitCode: Int = 0,
    val mode: String = "local",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "stark_job_executions",
    indices = [Index("updatedAt"), Index("projectId"), Index("status")],
)
data class StarkJobExecutionEntity(
    @PrimaryKey val id: String,
    val projectId: String? = null,
    val workSessionId: String? = null,
    val title: String,
    val target: String, // local_autotask | colab | kaggle | docker | python_emulator | backend_sse
    val prompt: String = "",
    @ColumnInfo(defaultValue = "[]") val matchedKeywordsJson: String = "[]",
    @ColumnInfo(defaultValue = "[]") val activatedEnginesJson: String = "[]",
    val status: String = "QUEUED", // QUEUED | RUNNING | COMPLETED | FAILED
    @ColumnInfo(defaultValue = "0") val progressPct: Int = 0,
    @ColumnInfo(defaultValue = "INIT") val stage: String = "INIT",
    @ColumnInfo(defaultValue = "") val logOutput: String = "",
    @ColumnInfo(defaultValue = "[]") val outputArtifactIdsJson: String = "[]",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "stark_artifact_links",
    indices = [Index("createdAt"), Index("projectId"), Index("jobId"), Index("targetArtifactId")],
)
data class StarkArtifactLinkEntity(
    @PrimaryKey val id: String,
    val projectId: String? = null,
    val workSessionId: String? = null,
    val jobId: String? = null,
    val sourceArtifactId: String? = null,
    @ColumnInfo(defaultValue = "") val sourceLabel: String = "",
    val targetArtifactId: String,
    val relationLabel: String = "generated",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "stark_rag_chunks",
    indices = [Index("docId"), Index("sourceType"), Index("createdAt")],
)
data class StarkRagChunkEntity(
    @PrimaryKey val id: String,
    val docId: String,
    val docTitle: String,
    val sourceType: String, // artifact | sample_dataset | work_memory | custom_doc
    val chunkIndex: Int,
    val content: String,
    @ColumnInfo(defaultValue = "[]") val keywordsJson: String = "[]",
    @ColumnInfo(defaultValue = "{}") val termFreqJson: String = "{}",
    @ColumnInfo(defaultValue = "") val vectorBase64: String = "",
    @ColumnInfo(defaultValue = "128") val vectorDims: Int = 128,
    @ColumnInfo(defaultValue = "0") val tokenCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "stark_rag_cache",
    indices = [Index("normalizedQuery"), Index("lastHitAt")],
)
data class StarkRagCacheEntity(
    @PrimaryKey val queryHash: String,
    val normalizedQuery: String,
    val originalQuery: String,
    val answerMarkdown: String,
    @ColumnInfo(defaultValue = "[]") val sourceChunkIdsJson: String = "[]",
    @ColumnInfo(defaultValue = "0") val hitCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val tokensSavedEstimate: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val lastHitAt: Long = System.currentTimeMillis(),
)
