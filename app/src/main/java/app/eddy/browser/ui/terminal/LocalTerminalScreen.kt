package app.eddy.browser.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.eddy.browser.biotech.TermuxLocalExecutor
import kotlinx.coroutines.launch

/**
 * Local Execution Terminal + AI Assistant Screen (Termux + NanoClaw inspired).
 */
@Composable
fun LocalTerminalScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val termuxReady = remember { TermuxLocalExecutor.isTermuxInstalled(context) }

    var commandInput by remember { mutableStateOf("") }
    var aiGoalInput by remember { mutableStateOf("") }
    var logs by remember {
        mutableStateOf(
            listOf(
                TermuxLocalExecutor.ExecResult(
                    command = "stark-status",
                    stdout = "STARK BioGen Local Terminal ready (${if (termuxReady) "Termux Detected" else "Embedded Android Shell"}).\nType any shell command or ask the AI Assistant below.",
                    stderr = "",
                    exitCode = 0,
                    mode = if (termuxReady) "termux" else "local",
                )
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF09090B))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = ">_ Local Terminal + AI",
                color = Color(0xFFF4F4F6),
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
            Surface(
                color = Color(0xFF16161A),
                shape = RoundedCornerShape(99.dp)
            ) {
                Text(
                    text = if (termuxReady) "● Termux + Local" else "● Local Sandbox",
                    color = Color(0xFF34D399),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF111114), RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(logs) { item ->
                Column {
                    Text(
                        text = "$ ${item.command}",
                        color = Color(0xFF38BDF8),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (item.stdout.isNotBlank()) {
                        Text(
                            text = item.stdout,
                            color = Color(0xFFE4E4E7),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                    if (item.stderr.isNotBlank()) {
                        Text(
                            text = item.stderr,
                            color = Color(0xFFF87171),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // AI Assistant quick command generator
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = aiGoalInput,
                onValueChange = { aiGoalInput = it },
                placeholder = { Text("Ask AI Assistant (e.g. list files, check env)...", fontSize = 12.sp) },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Button(onClick = {
                val g = aiGoalInput.trim().lowercase()
                commandInput = when {
                    "list" in g || "file" in g -> "ls -la"
                    "env" in g || "sys" in g -> "uname -a && pwd"
                    else -> "ls -la && pwd"
                }
                aiGoalInput = ""
            }) {
                Text("✦ AI")
            }
        }

        Spacer(Modifier.height(8.dp))

        // Direct local command execution row
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                placeholder = { Text("stark@local:~$ command...", fontSize = 12.sp) },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Button(onClick = {
                val cmd = commandInput.trim()
                if (cmd.isNotEmpty()) {
                    commandInput = ""
                    scope.launch {
                        val res = TermuxLocalExecutor.executeLocalShell(context, cmd)
                        logs = logs + res
                    }
                }
            }) {
                Text("Run")
            }
        }
    }
}
