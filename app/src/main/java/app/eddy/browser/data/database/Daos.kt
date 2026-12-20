package app.eddy.browser.data.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class SiteVisit(val url: String, val title: String, val host: String, val visits: Int, val lastVisit: Long)

@Dao
interface HistoryDao {
    @Insert
    suspend fun insert(entry: HistoryEntry): Long

    @Query("UPDATE history SET title = :title WHERE id = :id")
    suspend fun updateTitle(id: Long, title: String)

    @Query("SELECT * FROM history ORDER BY visitTime DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<HistoryEntry>>

    @Query(
        "SELECT * FROM history WHERE title LIKE '%' || :q || '%' OR url LIKE '%' || :q || '%' " +
            "ORDER BY visitTime DESC LIMIT :limit",
    )
    fun search(q: String, limit: Int): Flow<List<HistoryEntry>>

    @Query(
        "SELECT * FROM history WHERE title LIKE '%' || :q || '%' OR url LIKE '%' || :q || '%' " +
            "GROUP BY url ORDER BY MAX(visitTime) DESC LIMIT :limit",
    )
    suspend fun suggest(q: String, limit: Int): List<HistoryEntry>

    /** One row per host: most recent page of the site, ranked by visit count. */
    @Query(
        "SELECT url, title, host, COUNT(*) AS visits, MAX(visitTime) AS lastVisit FROM history " +
            "GROUP BY host ORDER BY visits DESC, lastVisit DESC LIMIT :limit",
    )
    fun frequentSites(limit: Int): Flow<List<SiteVisit>>

    @Query(
        "SELECT url, title, host, 1 AS visits, MAX(visitTime) AS lastVisit FROM history " +
            "GROUP BY host ORDER BY lastVisit DESC LIMIT :limit",
    )
    fun recentSites(limit: Int): Flow<List<SiteVisit>>

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM history WHERE visitTime >= :since")
    suspend fun deleteSince(since: Long)

    @Query("DELETE FROM history WHERE visitTime < :before")
    suspend fun deleteBefore(before: Long)

    @Query("DELETE FROM history")
    suspend fun clear()
}

@Dao
interface BookmarkDao {
    @Query("SELECT MAX(COALESCE((SELECT MAX(position) FROM bookmarks), 0), COALESCE((SELECT MAX(position) FROM bookmark_folders), 0))")
    suspend fun lastPosition(): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: Bookmark): Long

    // An edit that lands on a URL the target folder already holds replaces that duplicate instead of failing the unique index.
    @Update(onConflict = OnConflictStrategy.REPLACE)
    suspend fun update(bookmark: Bookmark)

    @Delete
    suspend fun delete(bookmark: Bookmark)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("SELECT * FROM bookmarks ORDER BY position, createdAt DESC, id DESC")
    fun all(): Flow<List<Bookmark>>

    @Query("SELECT * FROM bookmarks WHERE title LIKE '%' || :q || '%' OR url LIKE '%' || :q || '%' ORDER BY title LIMIT :limit")
    suspend fun suggest(q: String, limit: Int): List<Bookmark>

    @Query("SELECT COUNT(*) > 0 FROM bookmarks WHERE url = :url")
    fun isBookmarked(url: String): Flow<Boolean>

    @Insert
    suspend fun insertFolder(folder: BookmarkFolder): Long

    @Update
    suspend fun updateFolder(folder: BookmarkFolder)

    @Query("SELECT * FROM bookmark_folders ORDER BY position, name, id")
    fun folders(): Flow<List<BookmarkFolder>>

    @Query("DELETE FROM bookmark_folders WHERE id = :id")
    suspend fun deleteFolder(id: Long)

    @Query("DELETE FROM bookmarks WHERE folderId = :folderId")
    suspend fun deleteInFolder(folderId: Long)
}

@Dao
interface DownloadDao {
    @Insert
    suspend fun insert(d: DownloadEntity): Long

    @Update
    suspend fun update(d: DownloadEntity)

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun all(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun get(id: Long): DownloadEntity?

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT id FROM downloads WHERE incognito = 1")
    suspend fun incognitoIds(): List<Long>

    @Query("SELECT id FROM downloads WHERE status IN ('COMPLETED','FAILED','CANCELED')")
    suspend fun finishedIds(): List<Long>

    /** Anything left "running" after a process death is really paused. */
    @Query("UPDATE downloads SET status = 'PAUSED' WHERE status IN ('RUNNING','QUEUED')")
    suspend fun pauseInterrupted()
}

@Dao
interface SiteSettingsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(s: SiteSettings)

    @Query("SELECT * FROM site_settings WHERE host = :host")
    suspend fun get(host: String): SiteSettings?

    @Query("SELECT * FROM site_settings ORDER BY host")
    fun all(): Flow<List<SiteSettings>>

    @Query("DELETE FROM site_settings WHERE host = :host")
    suspend fun delete(host: String)

    @Query("DELETE FROM site_settings")
    suspend fun clear()
}

@Dao
interface LoginDao {
    @Query("SELECT * FROM logins ORDER BY origin, username")
    fun all(): Flow<List<LoginEntity>>

    @Query("SELECT * FROM logins ORDER BY origin, username")
    suspend fun snapshot(): List<LoginEntity>

    @Query("SELECT * FROM logins WHERE origin = :origin ORDER BY lastUsedAt DESC, username")
    suspend fun forOrigin(origin: String): List<LoginEntity>

    @Query("SELECT * FROM logins WHERE origin = :origin AND username = :username LIMIT 1")
    suspend fun find(origin: String, username: String): LoginEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(login: LoginEntity): Long

    @Query("UPDATE logins SET lastUsedAt = :time WHERE id = :id")
    suspend fun touch(id: Long, time: Long)

    @Query("SELECT * FROM logins WHERE id = :id")
    suspend fun get(id: Long): LoginEntity?

    @Query("DELETE FROM logins WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM logins")
    suspend fun clear()

    @Query("SELECT COUNT(*) > 0 FROM login_blocklist WHERE origin = :origin")
    suspend fun isBlocked(origin: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun block(entry: LoginBlock)

    @Query("DELETE FROM login_blocklist")
    suspend fun clearBlocklist()
}

@Dao
interface AiChatDao {
    @Query("SELECT * FROM ai_chat_sessions ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<AiChatSessionEntity>>

    @Query("SELECT * FROM ai_chat_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSession(sessionId: String): AiChatSessionEntity?

    @Query("SELECT * FROM ai_chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    fun observeMessages(sessionId: String): Flow<List<AiChatMessageEntity>>

    @Query("SELECT * FROM ai_chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    suspend fun getMessages(sessionId: String): List<AiChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: AiChatSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: AiChatMessageEntity)

    @Query("DELETE FROM ai_chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query("DELETE FROM ai_chat_sessions")
    suspend fun clearAllSessions()
}

@Dao
interface DecisionDao {
    @Query("SELECT * FROM decision_matrices ORDER BY updatedAt DESC")
    fun observeMatrices(): Flow<List<DecisionMatrixEntity>>

    @Query("SELECT * FROM decision_matrices WHERE id = :matrixId LIMIT 1")
    suspend fun getMatrix(matrixId: String): DecisionMatrixEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMatrix(matrix: DecisionMatrixEntity)

    @Query("DELETE FROM decision_matrices WHERE id = :matrixId")
    suspend fun deleteMatrix(matrixId: String)

    @Query("SELECT * FROM decision_candidates WHERE matrixId = :matrixId ORDER BY weightedScore DESC, updatedAt DESC")
    fun observeCandidates(matrixId: String): Flow<List<DecisionCandidateEntity>>

    @Query("SELECT * FROM decision_candidates WHERE matrixId = :matrixId ORDER BY weightedScore DESC, updatedAt DESC")
    suspend fun getCandidates(matrixId: String): List<DecisionCandidateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCandidate(candidate: DecisionCandidateEntity)

    @Query("DELETE FROM decision_candidates WHERE id = :candidateId")
    suspend fun deleteCandidate(candidateId: String)
}

@Dao
interface AnalyzedDocumentDao {
    @Query("SELECT * FROM analyzed_documents ORDER BY createdAt DESC LIMIT 50")
    fun observeRecent(): Flow<List<AnalyzedDocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(doc: AnalyzedDocumentEntity)

    @Query("DELETE FROM analyzed_documents WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface StarkWorkspaceDao {
    @Query("SELECT * FROM stark_projects ORDER BY pinned DESC, updatedAt DESC")
    fun observeProjects(): Flow<List<StarkProjectEntity>>

    @Query("SELECT COUNT(*) FROM stark_projects")
    suspend fun countProjects(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: StarkProjectEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProjects(projects: List<StarkProjectEntity>)

    @Query("DELETE FROM stark_projects WHERE id = :id")
    suspend fun deleteProject(id: String)

    @Query("SELECT * FROM stark_work_sessions ORDER BY pinned DESC, updatedAt DESC")
    fun observeWorkSessions(): Flow<List<StarkWorkSessionEntity>>

    @Query("SELECT COUNT(*) FROM stark_work_sessions")
    suspend fun countWorkSessions(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkSession(session: StarkWorkSessionEntity)

    @Query("DELETE FROM stark_work_sessions WHERE id = :id")
    suspend fun deleteWorkSession(id: String)

    @Query("SELECT * FROM stark_work_messages ORDER BY createdAt ASC")
    fun observeAllWorkMessages(): Flow<List<StarkWorkMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkMessage(message: StarkWorkMessageEntity)

    @Query("SELECT * FROM stark_artifacts ORDER BY createdAt DESC")
    fun observeArtifacts(): Flow<List<StarkArtifactEntity>>

    @Query("SELECT COUNT(*) FROM stark_artifacts")
    suspend fun countArtifacts(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtifact(artifact: StarkArtifactEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtifacts(artifacts: List<StarkArtifactEntity>)

    @Query("DELETE FROM stark_artifacts WHERE id = :id")
    suspend fun deleteArtifact(id: String)

    @Query("SELECT * FROM stark_terminal_entries ORDER BY createdAt ASC")
    fun observeTerminalEntries(): Flow<List<StarkTerminalEntryEntity>>

    @Query("SELECT COUNT(*) FROM stark_terminal_entries")
    suspend fun countTerminalEntries(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTerminalEntry(entry: StarkTerminalEntryEntity)

    @Query("DELETE FROM stark_terminal_entries")
    suspend fun clearTerminalEntries()

    @Query("SELECT * FROM stark_job_executions ORDER BY updatedAt DESC")
    fun observeJobExecutions(): Flow<List<StarkJobExecutionEntity>>

    @Query("SELECT COUNT(*) FROM stark_job_executions")
    suspend fun countJobExecutions(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJobExecution(job: StarkJobExecutionEntity)

    @Query("DELETE FROM stark_job_executions WHERE id = :id")
    suspend fun deleteJobExecution(id: String)

    @Query("SELECT * FROM stark_artifact_links ORDER BY createdAt DESC")
    fun observeArtifactLinks(): Flow<List<StarkArtifactLinkEntity>>

    @Query("SELECT COUNT(*) FROM stark_artifact_links")
    suspend fun countArtifactLinks(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtifactLink(link: StarkArtifactLinkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtifactLinks(links: List<StarkArtifactLinkEntity>)

    @Query("DELETE FROM stark_artifact_links WHERE targetArtifactId = :artifactId OR sourceArtifactId = :artifactId")
    suspend fun deleteArtifactLinksForArtifact(artifactId: String)

    @Query("SELECT * FROM stark_rag_chunks ORDER BY createdAt DESC")
    fun observeRagChunks(): Flow<List<StarkRagChunkEntity>>

    @Query("SELECT * FROM stark_rag_chunks ORDER BY createdAt DESC")
    suspend fun getAllRagChunks(): List<StarkRagChunkEntity>

    @Query("SELECT COUNT(*) FROM stark_rag_chunks")
    suspend fun countRagChunks(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRagChunks(chunks: List<StarkRagChunkEntity>)

    @Query("DELETE FROM stark_rag_chunks WHERE docId = :docId")
    suspend fun deleteRagChunksForDoc(docId: String)

    @Query("DELETE FROM stark_rag_chunks")
    suspend fun clearRagChunks()

    @Query("SELECT * FROM stark_rag_cache ORDER BY lastHitAt DESC")
    fun observeRagCache(): Flow<List<StarkRagCacheEntity>>

    @Query("SELECT * FROM stark_rag_cache ORDER BY lastHitAt DESC")
    suspend fun getAllRagCache(): List<StarkRagCacheEntity>

    @Query("SELECT * FROM stark_rag_cache WHERE queryHash = :hash LIMIT 1")
    suspend fun getRagCache(hash: String): StarkRagCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRagCache(entry: StarkRagCacheEntity)

    @Query("DELETE FROM stark_rag_cache")
    suspend fun clearRagCache()
}
