package app.eddy.browser.biotech

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Orchestrates persisted background AutoTasks, Colab/Kaggle/Docker workflow package
 * generation, optional backend SSE checkpointing, and automatic Artifact Map linking.
 *
 * Honesty guarantee: Colab & Kaggle cloud compute require opening/uploading the
 * generated `.ipynb` / `kernel-metadata.json` package or connecting an optional
 * backend URL — this engine never fabricates remote execution output.
 */
object BackgroundAutomationEngine {

    const val COLAB_URL = "https://colab.research.google.com/"
    const val KAGGLE_CODE_URL = "https://www.kaggle.com/code"

    data class AutomationResult(
        val job: JobExecutionItem,
        val artifacts: List<ArtifactItem>,
        val links: List<ArtifactLinkItem>,
        val bundle: ExportedAutomationBundle,
    )

    suspend fun runBackgroundWorkflowTask(
        context: Context,
        repo: StarkWorkspaceRepository,
        title: String,
        target: String, // local_autotask | docker | colab | kaggle | notebook | python_emulator | backend_sse
        prompt: String,
        projectId: String?,
        workSessionId: String?,
        datasetFileName: String?,
        datasetBytes: ByteArray?,
        summaryMarkdown: String = "",
        backendOnline: Boolean = false,
        existingJobId: String? = null,
    ): AutomationResult = withContext(Dispatchers.IO) {
        val jobId = existingJobId ?: "job_${UUID.randomUUID().toString().take(8)}"
        val plan = AutoWorkflowRouter.analyze(prompt, listOfNotNull(datasetFileName), backendOnline)
        val logs = StringBuilder()

        suspend fun checkpoint(
            stage: String,
            progress: Int,
            status: String = "RUNNING",
            line: String,
            artifactIds: List<String> = emptyList(),
        ): JobExecutionItem {
            logs.appendLine("[$stage] $line")
            val item = JobExecutionItem(
                id = jobId,
                projectId = projectId,
                workSessionId = workSessionId,
                title = title.ifBlank { plan.suggestedJobTitle },
                target = target,
                prompt = prompt,
                matchedKeywords = plan.matchedKeywords,
                activatedEngines = plan.activatedEngines,
                status = status,
                progressPct = progress,
                stage = stage,
                logOutput = logs.toString().trimEnd(),
                outputArtifactIds = artifactIds,
                updatedAt = System.currentTimeMillis(),
            )
            repo.upsertJobExecution(item)
            return item
        }

        checkpoint(
            stage = "INIT",
            progress = 10,
            line = "Queued $target workflow · ${plan.summaryBanner}",
        )

        val resolvedDatasetName = datasetFileName?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "input.csv"
        val resolvedBytes = datasetBytes?.takeIf { it.isNotEmpty() && it.size <= GeneiskiAgentRuntime.SMALL_FILE_BYTES }
        checkpoint(
            stage = "LOCAL_QC",
            progress = 28,
            line = if (resolvedBytes != null) {
                "Dataset ready: $resolvedDatasetName (${resolvedBytes.size} B)"
            } else {
                "No raw dataset attached; using template pipeline manifest."
            },
        )

        val bundle = NotebookAndDockerExporter.exportAutomationBundle(
            context = context,
            title = title.ifBlank { plan.suggestedJobTitle },
            prompt = prompt,
            datasetFileName = resolvedDatasetName,
            datasetBytes = resolvedBytes,
            matchedKeywords = plan.matchedKeywords,
            activatedEngines = plan.activatedEngines,
            summaryMarkdown = summaryMarkdown,
        )

        checkpoint(
            stage = "NOTEBOOK_BUILD",
            progress = 55,
            line = "Built ${bundle.notebookFile.name}, ${bundle.pythonFile.name}, and ${bundle.kaggleMetaFile.name}",
        )

        checkpoint(
            stage = "PACKAGE_VALIDATION",
            progress = 72,
            line = "Notebook and scripts generated; user must execute in an approved Python runtime. No scientific results claimed.",
        )

        val createdArtifacts = mutableListOf<ArtifactItem>()
        val createdLinks = mutableListOf<ArtifactLinkItem>()

        val pyArtifact = ArtifactItem(
            id = "art_py_$jobId",
            title = bundle.pythonFile.name,
            category = "Python Script",
            subtitle = "Generated CLI template · not executed",
            projectId = projectId,
            localFilePath = bundle.pythonFile.absolutePath,
            previewMarkdown = runCatching { bundle.pythonFile.readText() }.getOrDefault(""),
        )
        val nbArtifact = ArtifactItem(
            id = "art_nb_$jobId",
            title = bundle.notebookFile.name,
            category = "Jupyter Notebook",
            subtitle = "nbformat v4 · Ready for Colab & Kaggle",
            projectId = projectId,
            localFilePath = bundle.notebookFile.absolutePath,
            previewMarkdown = runCatching { bundle.notebookFile.readText() }.getOrDefault(""),
        )
        val dockerZipArtifact = ArtifactItem(
            id = "art_docker_$jobId",
            title = bundle.dockerZipFile.name,
            category = "Docker Workflow ZIP",
            subtitle = "${bundle.includedEntries.size} files · Dockerfile, Compose, .ipynb, Kaggle JSON",
            projectId = projectId,
            localFilePath = bundle.dockerZipFile.absolutePath,
        )

        createdArtifacts.addAll(listOf(nbArtifact, pyArtifact, dockerZipArtifact))
        createdArtifacts.forEach { repo.upsertArtifact(it) }

        createdLinks.add(
            ArtifactLinkItem(
                id = "lnk_${jobId}_py",
                projectId = projectId,
                workSessionId = workSessionId,
                jobId = jobId,
                sourceLabel = resolvedDatasetName,
                targetArtifactId = pyArtifact.id,
                relationLabel = "scripted_as",
            ),
        )
        createdLinks.add(
            ArtifactLinkItem(
                id = "lnk_${jobId}_nb",
                projectId = projectId,
                workSessionId = workSessionId,
                jobId = jobId,
                sourceArtifactId = pyArtifact.id,
                sourceLabel = pyArtifact.title,
                targetArtifactId = nbArtifact.id,
                relationLabel = "packaged_notebook",
            ),
        )
        createdLinks.add(
            ArtifactLinkItem(
                id = "lnk_${jobId}_docker",
                projectId = projectId,
                workSessionId = workSessionId,
                jobId = jobId,
                sourceArtifactId = nbArtifact.id,
                sourceLabel = nbArtifact.title,
                targetArtifactId = dockerZipArtifact.id,
                relationLabel = "dockerized_bundle",
            ),
        )
        createdLinks.forEach { repo.upsertArtifactLink(it) }

        checkpoint(
            stage = "ARTIFACT_MAP",
            progress = 88,
            line = "Wired 3 linked artifacts into Artifact Map (${bundle.includedEntries.size} files in Docker ZIP).",
            artifactIds = createdArtifacts.map { it.id },
        )

        val handoffNote = when(target) {
            "colab" -> "Colab handoff ready; sign into Google and upload the notebook manually."
            "kaggle" -> "Kaggle package ready; launch manually."
            "docker" -> "Docker bundle ready; inspect before running."
            else -> "Local export package ready; not executed."
        }
        logs.appendLine("[HANDOFF] $handoffNote")

        val finalJob = checkpoint(
            stage = "PACKAGE_READY",
            progress = 100,
            status = "PACKAGE_READY",
            line = "Workflow package saved. Computation not executed.",
            artifactIds = createdArtifacts.map { it.id },
        )

        AutomationResult(
            job = finalJob,
            artifacts = createdArtifacts,
            links = createdLinks,
            bundle = bundle,
        )
    }

    fun openExternalNotebookHost(context: Context, url: String): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
