package app.eddy.browser.biotech

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ExternalConnectionsSettingsRows(
    onStatusNotice: (message: String, isError: Boolean) -> Unit,
) {
    val palette = LocalStarkPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val connections = remember { GeneiskiConnections(context) }

    var expandModel by remember { mutableStateOf(false) }
    var expandGoogle by remember { mutableStateOf(false) }
    var expandGalaxy by remember { mutableStateOf(false) }

    // External LLM state
    var endpoint by remember { mutableStateOf(connections.endpoint) }
    var model by remember { mutableStateOf(connections.model) }
    var token by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var allow by remember { mutableStateOf(connections.enabled) }

    // Google / Colab state
    var googleEmail by remember { mutableStateOf(connections.googleEmail.orEmpty()) }

    // Galaxy state
    var galaxyUrl by remember { mutableStateOf(connections.galaxyUrl) }
    var galaxyKey by remember { mutableStateOf("") }
    var showGalaxyKey by remember { mutableStateOf(false) }
    var galaxyStatus by remember { mutableStateOf("Not verified in this session") }
    var workflowId by remember { mutableStateOf("") }
    var historyId by remember { mutableStateOf("") }
    var inputs by remember { mutableStateOf("{}") }
    var invokeId by remember { mutableStateOf("") }
    var confirmSubmit by remember { mutableStateOf(false) }
    var galaxyReply by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        try {
            val account = GoogleSignIn.getSignedInAccountFromIntent(result.data).getResult(ApiException::class.java)
            val idToken = account.idToken ?: error("Google ID token missing")
            FirebaseAuth.getInstance().signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        googleEmail = connections.googleEmail.orEmpty()
                        onStatusNotice("Google account authenticated.", false)
                    } else {
                        onStatusNotice("Google authentication failed. Check Firebase configuration.", true)
                    }
                    busy = false
                }
        } catch (_: Exception) {
            onStatusNotice("Sign-in cancelled or not configured", true)
            busy = false
        }
    }

    fun runAsync(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onStatusNotice(e.message?.take(220) ?: "Request failed", true)
            } finally {
                busy = false
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.textPrimary,
        unfocusedBorderColor = palette.borderSubtle,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary,
        cursorColor = palette.textPrimary,
        focusedContainerColor = palette.bgSheet,
        unfocusedContainerColor = palette.bgSheet,
    )

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Card A: External Language Model
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(palette.bgCard),
        ) {
            ConnectionRowHeader(
                icon = Icons.Outlined.Psychology,
                title = "External Model",
                subtitle = if (allow && model.isNotBlank()) model else "Optional OpenAI-compatible endpoint",
                statusBadge = if (allow) "Active" else "Off",
                statusActive = allow,
                expanded = expandModel,
                onClick = { expandModel = !expandModel },
                testTag = "pref_expand_external_model",
            )
            AnimatedVisibility(visible = expandModel) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        "Only bounded analysis summaries are sent when enabled. Local computation continues to work offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    var usageSummary by remember { mutableStateOf(connections.usageSummary()) }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = {
                                endpoint = LlmResponseValidators.MISTRAL_DEFAULT_ENDPOINT
                                model = LlmResponseValidators.MISTRAL_DEFAULT_MODEL
                                onStatusNotice("Filled Mistral 5 Nano preset. Add your API key and save.", false)
                            },
                            shape = RoundedCornerShape(99.dp),
                            border = BorderStroke(1.dp, palette.accentCoral.copy(alpha = 0.5f)),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pref_mistral_preset_button"),
                        ) {
                            Text("Use Mistral 5 Nano preset", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                        }
                    }
                    OutlinedTextField(
                        value = endpoint,
                        onValueChange = { endpoint = it },
                        label = { Text("HTTPS chat-completions URL") },
                        singleLine = true,
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth().testTag("pref_llm_endpoint_input"),
                    )
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("Model ID") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("pref_llm_model_input"),
                    )
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("API key (leave blank to retain saved key)") },
                        singleLine = true,
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle key visibility",
                                    tint = palette.textMuted,
                                )
                            }
                        },
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("pref_llm_token_input"),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable { allow = !allow },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allow report synthesis over network", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, modifier = Modifier.weight(1f))
                        Switch(
                            checked = allow,
                            onCheckedChange = { allow = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = palette.ctaPillBg),
                            modifier = Modifier.testTag("pref_llm_enable_switch"),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                try {
                                    connections.saveLlm(endpoint, model, token, allow)
                                    token = ""
                                    onStatusNotice("External model settings saved.", false)
                                } catch (e: Exception) {
                                    onStatusNotice(e.message.orEmpty().ifBlank { "Invalid model settings" }, true)
                                }
                            },
                            shape = RoundedCornerShape(99.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("pref_save_llm_button"),
                        ) {
                            Text("Save provider")
                        }
                        OutlinedButton(
                            onClick = {
                                connections.clearLlm()
                                allow = false
                                token = ""
                                onStatusNotice("External model disconnected.", false)
                            },
                            shape = RoundedCornerShape(99.dp),
                            border = BorderStroke(1.dp, palette.borderSubtle),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pref_clear_llm_button"),
                        ) {
                            Text("Disconnect", color = palette.textPrimary)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.bgSheet)
                            .border(0.8.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Usage & Cost (local log)",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                "${usageSummary.requests} calls · ${usageSummary.inputTokens} in / ${usageSummary.outputTokens} out · est. $${String.format(java.util.Locale.US, "%.4f", usageSummary.estimatedUsd)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textMuted,
                            )
                        }
                        TextButton(
                            onClick = {
                                connections.clearUsage()
                                usageSummary = connections.usageSummary()
                                onStatusNotice("Usage log cleared.", false)
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pref_clear_usage_button"),
                        ) {
                            Text("Clear", color = palette.accentCoral)
                        }
                    }
                }
            }
        }

        // Card B: Accounts & Research Services (Google/Colab & Galaxy)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(palette.bgCard),
        ) {
            ConnectionRowHeader(
                icon = Icons.Outlined.Cloud,
                title = "Google / Colab",
                subtitle = if (googleEmail.isBlank()) "Sign in for Colab handoff" else googleEmail,
                statusBadge = if (googleEmail.isBlank()) "Signed out" else "Connected",
                statusActive = googleEmail.isNotBlank(),
                expanded = expandGoogle,
                onClick = { expandGoogle = !expandGoogle },
                testTag = "pref_expand_google_colab",
            )
            AnimatedVisibility(visible = expandGoogle) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        if (googleEmail.isBlank()) "Sign in with Google to link notebook exports to Google Colab."
                        else "Authenticated as $googleEmail",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !busy,
                            onClick = {
                                try {
                                    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
                                    require(resId != 0) { "Google OAuth client ID missing" }
                                    val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                                        .requestEmail()
                                        .requestIdToken(context.getString(resId))
                                        .build()
                                    busy = true
                                    launcher.launch(GoogleSignIn.getClient(context, options).signInIntent)
                                } catch (e: Exception) {
                                    busy = false
                                    onStatusNotice(e.message.orEmpty().ifBlank { "Google Sign-In failed" }, true)
                                }
                            },
                            shape = RoundedCornerShape(99.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("pref_google_signin_button"),
                        ) {
                            Text("Sign in")
                        }
                        OutlinedButton(
                            enabled = googleEmail.isNotBlank(),
                            onClick = {
                                runCatching {
                                    FirebaseAuth.getInstance().signOut()
                                    GoogleSignIn.getClient(context, GoogleSignInOptions.DEFAULT_SIGN_IN).signOut()
                                }
                                googleEmail = ""
                                onStatusNotice("Google signed out.", false)
                            },
                            shape = RoundedCornerShape(99.dp),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pref_google_signout_button"),
                        ) {
                            Text("Sign out", color = palette.textPrimary)
                        }
                    }
                    OutlinedButton(
                        enabled = googleEmail.isNotBlank(),
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://colab.research.google.com/"))) },
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("pref_open_colab_button"),
                    ) {
                        Text("Open Google Colab", color = palette.textPrimary)
                    }
                }
            }

            HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))

            ConnectionRowHeader(
                icon = Icons.Outlined.Hub,
                title = "Galaxy",
                subtitle = galaxyStatus,
                statusBadge = if (galaxyStatus.startsWith("Verified:")) "Verified" else "Optional",
                statusActive = galaxyStatus.startsWith("Verified:"),
                expanded = expandGalaxy,
                onClick = { expandGalaxy = !expandGalaxy },
                testTag = "pref_expand_galaxy",
            )
            AnimatedVisibility(visible = expandGalaxy) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        "Verify a registered Galaxy API key to list and invoke workflows on your Galaxy instance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                    OutlinedTextField(
                        value = galaxyUrl,
                        onValueChange = { galaxyUrl = it },
                        label = { Text("Galaxy instance URL") },
                        singleLine = true,
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth().testTag("pref_galaxy_url_input"),
                    )
                    OutlinedTextField(
                        value = galaxyKey,
                        onValueChange = { galaxyKey = it },
                        label = { Text("Galaxy API key") },
                        singleLine = true,
                        visualTransformation = if (showGalaxyKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showGalaxyKey = !showGalaxyKey }) {
                                Icon(
                                    if (showGalaxyKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle key visibility",
                                    tint = palette.textMuted,
                                )
                            }
                        },
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("pref_galaxy_key_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !busy,
                            onClick = {
                                runAsync {
                                    galaxyStatus = "Verified: " + connections.verifyGalaxy(galaxyUrl, galaxyKey)
                                    galaxyKey = ""
                                    onStatusNotice("Galaxy account verified.", false)
                                }
                            },
                            shape = RoundedCornerShape(99.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("pref_galaxy_verify_button"),
                        ) {
                            Text("Verify")
                        }
                        OutlinedButton(
                            enabled = !busy,
                            onClick = {
                                runAsync {
                                    val workflows = connections.listGalaxyWorkflows()
                                    galaxyReply = (0 until minOf(workflows.length(), 30))
                                        .mapNotNull { workflows.optJSONObject(it) }
                                        .joinToString("\n") { "${it.optString("name")} · ${it.optString("id")}" }
                                        .ifBlank { "No workflows returned." }
                                }
                            },
                            shape = RoundedCornerShape(99.dp),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("pref_galaxy_list_button"),
                        ) {
                            Text("Workflows", color = palette.textPrimary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://usegalaxy.org/"))) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text("Open usegalaxy.org", color = palette.accentBlue)
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = {
                                connections.disconnectGalaxy()
                                galaxyStatus = "Disconnected"
                                galaxyReply = ""
                                onStatusNotice("Galaxy disconnected.", false)
                            },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text("Disconnect", color = palette.accentCoral)
                        }
                    }

                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f))

                    OutlinedTextField(
                        value = workflowId,
                        onValueChange = { workflowId = it },
                        label = { Text("Workflow ID") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = historyId,
                        onValueChange = { historyId = it },
                        label = { Text("Existing history ID") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = inputs,
                        onValueChange = { inputs = it },
                        label = { Text("Input map (Galaxy dataset IDs, JSON)") },
                        colors = fieldColors,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable { confirmSubmit = !confirmSubmit },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = confirmSubmit, onCheckedChange = { confirmSubmit = it })
                        Text("Approve submission to this Galaxy account", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = confirmSubmit && !busy,
                            onClick = {
                                runAsync {
                                    val r = connections.invokeGalaxy(workflowId, historyId, inputs)
                                    confirmSubmit = false
                                    invokeId = r.optString("id")
                                    galaxyReply = r.toString(2)
                                    onStatusNotice("Invocation submitted; refresh status below.", false)
                                }
                            },
                            shape = RoundedCornerShape(99.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                        ) {
                            Text("Submit workflow")
                        }
                        OutlinedButton(
                            enabled = !busy && invokeId.isNotBlank(),
                            onClick = {
                                runAsync { galaxyReply = connections.galaxyInvocation(invokeId).toString(2) }
                            },
                            shape = RoundedCornerShape(99.dp),
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text("Refresh", color = palette.textPrimary)
                        }
                    }
                    OutlinedTextField(
                        value = invokeId,
                        onValueChange = { invokeId = it },
                        label = { Text("Invocation ID") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (busy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.accentCoral)
                    }
                    if (galaxyReply.isNotBlank()) {
                        Text(
                            galaxyReply.take(5000),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.bgSheet)
                                .border(0.8.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionRowHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
    statusBadge: String,
    statusActive: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val palette = LocalStarkPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.borderSubtle.copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = palette.textMuted, maxLines = 1)
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(palette.bgSheet)
                .border(0.8.dp, if (statusActive) palette.accentGreen else palette.borderSubtle, RoundedCornerShape(99.dp))
                .padding(horizontal = 9.dp, vertical = 3.dp),
        ) {
            Text(
                statusBadge,
                style = MaterialTheme.typography.labelSmall,
                color = if (statusActive) palette.accentGreen else palette.textSecondary,
            )
        }
        Icon(
            if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowRight,
            contentDescription = if (expanded) "Collapse $title" else "Expand $title",
            tint = palette.textMuted,
        )
    }
}
