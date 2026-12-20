package app.eddy.browser.biotech

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArtifactMapSection(
    jobs: List<JobExecutionItem>,
    links: List<ArtifactLinkItem>,
    artifacts: List<ArtifactItem>,
    onOpenArtifact: (ArtifactItem) -> Unit,
    onRunQuickBundle: (target: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStarkPalette.current
    val artById = remember(artifacts) { artifacts.associateBy { it.id } }
    val linksByJob = remember(links) { links.groupBy { it.jobId ?: "unlinked" } }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.bgCard,
            border = BorderStroke(1.dp, palette.borderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.AccountTree, null, tint = palette.accentCoral, modifier = Modifier.size(20.dp))
                    Text("Artifact Map & Lineage", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                }
                Text(
                    "${links.size} lineage link(s) across ${jobs.size} workflow job(s) · Tap any output node to inspect.",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AutomationActionPill("Docker Bundle", Icons.Outlined.FolderZip, "artifact_map_docker_btn") { onRunQuickBundle("docker") }
                    AutomationActionPill("Colab .ipynb", Icons.Outlined.Code, "artifact_map_colab_btn") { onRunQuickBundle("colab") }
                    AutomationActionPill("Kaggle Kernel", Icons.Outlined.AutoAwesome, "artifact_map_kaggle_btn") { onRunQuickBundle("kaggle") }
                }
            }
        }

        if (jobs.isEmpty() && links.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.bgCard,
                border = BorderStroke(1.dp, palette.borderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "Run a prompt in Work or launch an AutoTask in Terminal to populate your Artifact Map.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textMuted,
                    modifier = Modifier.padding(18.dp),
                )
            }
        } else {
            val orderedGroups = buildList {
                jobs.forEach { add(it.id to it) }
                if (linksByJob.containsKey("unlinked")) add("unlinked" to null)
            }
            orderedGroups.forEach { (jobKey, job) ->
                val jobLinks = linksByJob[jobKey].orEmpty()
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.bgCard,
                    border = BorderStroke(1.dp, palette.borderSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    job?.title ?: "Linked Workspace Artifacts",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (job != null) {
                                    Text(
                                        "${formatTargetLabel(job.target)} · ${job.activatedEngines.size} hidden engine(s) · ${job.status}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.accentGreen,
                                    )
                                }
                            }
                            if (job != null) {
                                Surface(shape = RoundedCornerShape(99.dp), color = palette.bgElevated) {
                                    Text(
                                        "${job.progressPct}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (job.status == "COMPLETED") palette.accentGreen else palette.accentCoral,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        if (job != null && job.matchedKeywords.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                job.matchedKeywords.take(6).forEach { kw ->
                                    Surface(shape = RoundedCornerShape(99.dp), color = palette.bgSheet, border = BorderStroke(1.dp, palette.borderSubtle)) {
                                        Text(
                                            "#$kw",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textSecondary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (jobLinks.isEmpty() && job != null) {
                            val outputs = job.outputArtifactIds.mapNotNull { artById[it] }
                            if (outputs.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    outputs.forEach { art ->
                                        ArtifactNodeChip(art.title, art.category) { onOpenArtifact(art) }
                                    }
                                }
                            }
                        } else {
                            jobLinks.forEach { link ->
                                val srcArt = link.sourceArtifactId?.let { artById[it] }
                                val dstArt = artById[link.targetArtifactId]
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(palette.bgSheet)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        srcArt?.title ?: link.sourceLabel.ifBlank { "Input" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (srcArt != null) palette.accentBlue else palette.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .then(if (srcArt != null) Modifier.minimumInteractiveComponentSize().clickable { onOpenArtifact(srcArt) } else Modifier),
                                    )
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = palette.textMuted, modifier = Modifier.size(14.dp))
                                    Surface(shape = RoundedCornerShape(8.dp), color = palette.bgElevated) {
                                        Text(
                                            link.relationLabel.replace('_', ' '),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textSecondary,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = palette.accentCoral, modifier = Modifier.size(14.dp))
                                    Text(
                                        dstArt?.title ?: link.targetArtifactId,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (dstArt != null) palette.accentCoral else palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .then(if (dstArt != null) Modifier.minimumInteractiveComponentSize().clickable { onOpenArtifact(dstArt) } else Modifier),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackgroundJobsPanel(
    jobs: List<JobExecutionItem>,
    artifacts: List<ArtifactItem>,
    isRunningAutomation: Boolean,
    onLaunchTarget: (target: String) -> Unit,
    onRetryJob: (JobExecutionItem) -> Unit,
    onDeleteJob: (String) -> Unit,
    onOpenArtifact: (ArtifactItem) -> Unit,
    onShareArtifact: (ArtifactItem) -> Unit,
    onOpenExternalHost: (url: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalStarkPalette.current
    val artById = remember(artifacts) { artifacts.associateBy { it.id } }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.bgCard,
            border = BorderStroke(1.dp, palette.borderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Background AutoTasks & Runners", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Text(
                    "Build runnable .ipynb, Python scripts, and Docker workflow bundles offline, then hand off directly to Google Colab or Kaggle (honest export — cloud execution runs inside Colab/Kaggle once uploaded).",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AutomationActionPill(
                        label = if (isRunningAutomation) "Running..." else "Local AutoTask",
                        icon = Icons.Rounded.PlayArrow,
                        tag = "launch_local_autotask_btn",
                    ) { if (!isRunningAutomation) onLaunchTarget("local_autotask") }
                    AutomationActionPill("Docker Image ZIP", Icons.Outlined.FolderZip, "launch_docker_btn") {
                        if (!isRunningAutomation) onLaunchTarget("docker")
                    }
                    AutomationActionPill("Colab Notebook", Icons.Outlined.Code, "launch_colab_btn") {
                        if (!isRunningAutomation) onLaunchTarget("colab")
                    }
                    AutomationActionPill("Kaggle Kernel", Icons.Outlined.AutoAwesome, "launch_kaggle_btn") {
                        if (!isRunningAutomation) onLaunchTarget("kaggle")
                    }
                }
            }
        }

        jobs.forEach { job ->
            var showLog by remember(job.id) { mutableStateOf(false) }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.bgCard,
                border = BorderStroke(1.dp, if (job.status == "RUNNING") palette.accentCoral else palette.borderSubtle),
                modifier = Modifier.fillMaxWidth().testTag("job_card_${job.id}"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val dotColor = when (job.status) {
                            "COMPLETED" -> palette.accentGreen
                            "FAILED" -> palette.accentCoral
                            "RUNNING" -> palette.accentBlue
                            else -> palette.textMuted
                        }
                        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(dotColor))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(job.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${formatTargetLabel(job.target)} · Stage: ${job.stage}", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                        IconButton(onClick = { onRetryJob(job) }) {
                            Icon(Icons.Rounded.Refresh, "Re-run job", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onDeleteJob(job.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, "Delete job", tint = palette.textMuted, modifier = Modifier.size(18.dp))
                        }
                    }

                    LinearProgressIndicator(
                        progress = { (job.progressPct / 100f).coerceIn(0f, 1f) },
                        color = if (job.status == "COMPLETED") palette.accentGreen else palette.accentCoral,
                        trackColor = palette.bgSheet,
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                    )

                    val outputs = job.outputArtifactIds.mapNotNull { artById[it] }
                    if (outputs.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            outputs.forEach { art ->
                                Surface(
                                    onClick = { onOpenArtifact(art) },
                                    shape = RoundedCornerShape(99.dp),
                                    color = palette.bgSheet,
                                    border = BorderStroke(1.dp, palette.borderSubtle),
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(art.title.take(24), style = MaterialTheme.typography.labelSmall, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Icon(
                                            Icons.Rounded.Share,
                                            "Share ${art.title}",
                                            tint = palette.accentCoral,
                                            modifier = Modifier.size(14.dp).clickable { onShareArtifact(art) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            onClick = { showLog = !showLog },
                            shape = RoundedCornerShape(99.dp),
                            color = palette.bgElevated,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Outlined.Terminal, null, tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                                Text(if (showLog) "Hide Log" else "View Log", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                            }
                        }
                        if (job.target == "colab") {
                            Surface(
                                onClick = { onOpenExternalHost(BackgroundAutomationEngine.COLAB_URL) },
                                shape = RoundedCornerShape(99.dp),
                                color = palette.ctaPillBg,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = palette.ctaPillText, modifier = Modifier.size(14.dp))
                                    Text("Open Colab", style = MaterialTheme.typography.labelSmall, color = palette.ctaPillText)
                                }
                            }
                        }
                        if (job.target == "kaggle") {
                            Surface(
                                onClick = { onOpenExternalHost(BackgroundAutomationEngine.KAGGLE_CODE_URL) },
                                shape = RoundedCornerShape(99.dp),
                                color = palette.ctaPillBg,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = palette.ctaPillText, modifier = Modifier.size(14.dp))
                                    Text("Open Kaggle", style = MaterialTheme.typography.labelSmall, color = palette.ctaPillText)
                                }
                            }
                        }
                    }

                    if (showLog && job.logOutput.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.bgOuter)
                                .padding(10.dp),
                        ) {
                            Text(
                                job.logOutput,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AutomationActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    onClick: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(99.dp),
        color = palette.bgSheet,
        border = BorderStroke(1.dp, palette.borderSubtle),
        modifier = Modifier.minimumInteractiveComponentSize().testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, null, tint = palette.accentCoral, modifier = Modifier.size(15.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
        }
    }
}

@Composable
private fun ArtifactNodeChip(
    title: String,
    category: String,
    onClick: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = palette.bgSheet,
        border = BorderStroke(1.dp, palette.borderSubtle),
        modifier = Modifier.minimumInteractiveComponentSize(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(category, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = palette.textMuted)
        }
    }
}

private fun formatTargetLabel(target: String): String = when (target) {
    "colab" -> "Google Colab"
    "kaggle" -> "Kaggle Kernel"
    "docker" -> "Docker Workflow"
    "python_emulator" -> "Python Emulator"
    "backend_sse" -> "Backend SSE"
    "notebook" -> "Jupyter .ipynb"
    else -> "Local AutoTask"
}
