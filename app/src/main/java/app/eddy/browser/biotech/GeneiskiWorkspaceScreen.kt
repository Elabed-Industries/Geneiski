package app.eddy.browser.biotech

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun GeneiskiWorkspacePanel(ui: StarkUiState, vm: StarkAppViewModel) {
    val palette = LocalStarkPalette.current
    var section by remember { mutableStateOf("Runs") }
    var expression by remember { mutableStateOf("") }
    var exportProject by remember { mutableStateOf<ProjectItem?>(null) }
    var recipient by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgSheet)
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(palette.bgCard)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf("Runs", "Artifacts", "Python").forEach { tab ->
                val selected = section == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (selected) palette.bgSheet else Color.Transparent)
                        .then(if (selected) Modifier.border(0.6.dp, palette.borderSubtle, RoundedCornerShape(99.dp)) else Modifier)
                        .clickable { section = tab }
                        .padding(vertical = 8.dp)
                        .testTag("workspace_tab_${tab.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        tab,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) palette.textPrimary else palette.textSecondary,
                    )
                }
            }
        }

        if (section == "Runs") {
            LazyColumn(
                modifier = Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (ui.jobExecutions.isEmpty()) {
                    item(key = "runs_empty") {
                        Text(
                            "Analysis runs and local pipelines executed from Chat appear here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                } else {
                    items(ui.jobExecutions.sortedByDescending { it.updatedAt }, key = { it.id }) { job ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.bgCard,
                            border = BorderStroke(1.dp, palette.borderSubtle),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(job.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                Text("${job.status} · ${job.stage} · ${job.progressPct}%", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                                LinearProgressIndicator(
                                    progress = { job.progressPct.coerceIn(0, 100) / 100f },
                                    color = palette.accentCoral,
                                    trackColor = palette.borderSubtle,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (job.logOutput.isNotBlank()) {
                                    Text(job.logOutput.take(900), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                }
                                ui.artifactLinks.filter { it.jobId == job.id }.forEach { link ->
                                    ui.artifacts.firstOrNull { it.id == link.targetArtifactId }?.let { a ->
                                        TextButton(
                                            onClick = { vm.openArtifactViewer(a) },
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Text("Open ${a.title}", color = palette.accentBlue)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (section == "Artifacts") {
            LazyColumn(
                modifier = Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "artifacts_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("All artifacts", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        if (ui.finalizeZip.isFinalizing) {
                            Text("Creating project archive…", style = MaterialTheme.typography.bodySmall, color = palette.accentBlue)
                        }
                        if (ui.finalizeZip.resultZipName != null) {
                            OutlinedButton(
                                onClick = { vm.shareZipBundle(ui.finalizeZip.localZipPath, ui.finalizeZip.userEmail, ui.finalizeZip.projectName) },
                                shape = RoundedCornerShape(99.dp),
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Text("Share / email ${ui.finalizeZip.resultZipName}", color = palette.textPrimary)
                            }
                        }
                    }
                }
                items(ui.projects, key = { it.id }) { p ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.bgCard,
                        border = BorderStroke(0.8.dp, palette.borderSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(p.name, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary, modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = { vm.openManuscriptStudio(p); vm.generateManuscript() },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Text("Manuscript", color = palette.textPrimary)
                            }
                            TextButton(
                                onClick = { exportProject = p },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Text("ZIP", color = palette.accentCoral)
                            }
                        }
                    }
                }
                if (ui.artifacts.isEmpty()) {
                    item(key = "artifacts_empty") {
                        Text("No saved artifacts yet.", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                } else {
                    items(ui.artifacts, key = { it.id }) { artifact ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.bgCard,
                            border = BorderStroke(1.dp, palette.borderSubtle),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(artifact.title, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                Text(artifact.category, style = MaterialTheme.typography.labelSmall, color = palette.accentCoral)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { vm.openArtifactViewer(artifact) },
                                        shape = RoundedCornerShape(99.dp),
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Text("Open", color = palette.textPrimary)
                                    }
                                    OutlinedButton(
                                        onClick = { vm.shareArtifact(artifact) },
                                        shape = RoundedCornerShape(99.dp),
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Text("Share", color = palette.textPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Spacer(Modifier.height(4.dp))
                Text("Local CPython console", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Text(
                    "Enter a numeric Python expression (e.g. sqrt(9) + 2**3). Arbitrary imports and shell commands are blocked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
                OutlinedTextField(
                    value = expression,
                    onValueChange = { expression = it },
                    label = { Text("Python expression") },
                    modifier = Modifier.fillMaxWidth().testTag("workspace_python_input"),
                )
                Button(
                    enabled = expression.isNotBlank() && !ui.isRunningTerminal,
                    onClick = {
                        vm.runTerminalCommand("python -c $expression")
                        expression = ""
                    },
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("workspace_python_run_button"),
                ) {
                    Text("Run locally")
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(ui.terminalEntries, key = { it.id }) { e ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("> ${e.command}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                            Text(e.stdout.ifBlank { e.stderr }, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            Text("Exit ${e.exitCode} · ${e.mode}", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                            HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }

    exportProject?.let { p ->
        AlertDialog(
            onDismissRequest = { exportProject = null },
            containerColor = palette.bgSheet,
            title = { Text("Export ${p.name}", color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Package this project's files and run reports locally. Share or email the generated ZIP yourself.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    OutlinedTextField(
                        value = recipient,
                        onValueChange = { recipient = it },
                        label = { Text("Email recipient (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.openFinalizeZip(p)
                        vm.updateFinalizeEmail(recipient)
                        vm.toggleFinalizeSatisfied(true)
                        vm.executeFinalizeZip()
                        exportProject = null
                    },
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                ) {
                    Text("Create ZIP")
                }
            },
            dismissButton = {
                TextButton(onClick = { exportProject = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            },
        )
    }
}
