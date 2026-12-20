package app.eddy.browser.biotech

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Minimal grouped-card Settings screen mirroring reference screenshot 5.
 * Zero demo entries, zero extended prose, crisp monochrome badges.
 */
@Composable
fun PreferencesScreen(
    prefs: StarkUserPreferences,
    themeMode: StarkThemeMode,
    backendCheckState: ConnectivityCheckResult?,
    isCheckingBackend: Boolean,
    prefsFeedback: String?,
    onSetThemeMode: (StarkThemeMode) -> Unit,
    onSaveBackendUrl: (backendUrl: String) -> Unit,
    onSaveCredentials: (apiKey: String, bearerToken: String, userEmail: String) -> Unit,
    onClearCredentials: () -> Unit,
    onTogglePref: (StarkPrefToggle, Boolean) -> Unit,
    onTestBackend: () -> Unit,
    onResetDefaults: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalStarkPalette.current
    BackHandler(onBack = onClose)

    var backendUrlDraft by remember(prefs.backendUrl) { mutableStateOf(prefs.backendUrl) }
    var apiKeyDraft by remember(prefs.backendApiKey) { mutableStateOf(prefs.backendApiKey) }
    var bearerDraft by remember(prefs.bearerToken) { mutableStateOf(prefs.bearerToken) }
    var emailDraft by remember(prefs.userEmail) { mutableStateOf(prefs.userEmail) }
    var showApiKey by remember { mutableStateOf(false) }
    var showBearer by remember { mutableStateOf(false) }
    var expandBackend by remember { mutableStateOf(false) }
    var expandCreds by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(prefsFeedback) {
        if (!prefsFeedback.isNullOrBlank()) localError = null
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgSheet)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Centered header with right close icon (mirrors reference screenshot 5)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            Text(
                "Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.CenterEnd).testTag("prefs_back_button"),
            ) {
                Icon(Icons.Rounded.Close, "Close", tint = palette.textPrimary, modifier = Modifier.size(24.dp))
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 640.dp)
                .align(Alignment.CenterHorizontally)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!prefsFeedback.isNullOrBlank() || !localError.isNullOrBlank()) {
                item {
                    val isErr = !localError.isNullOrBlank()
                    val msg = localError ?: prefsFeedback.orEmpty()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.bgCard)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            msg,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isErr) palette.accentCoral else palette.accentGreen,
                        )
                    }
                }
            }

            // Group 1: Appearance
            item {
                GroupedCardContainer {
                    GroupedRowHeader(
                        icon = Icons.Rounded.Palette,
                        title = "Theme",
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    StarkThemeMode.LIGHT to "Light",
                                    StarkThemeMode.DARK to "Dark",
                                ).forEach { (mode, label) ->
                                    val selected = themeMode == mode
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(if (selected) palette.ctaPillBg else palette.bgSheet)
                                            .border(0.8.dp, if (selected) palette.ctaPillBg else palette.borderSubtle, RoundedCornerShape(99.dp))
                                            .clickable { onSetThemeMode(mode) }
                                            .padding(horizontal = 14.dp, vertical = 6.dp)
                                            .testTag("theme_chip_${mode.id}"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) palette.ctaPillText else palette.textPrimary,
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
            }

            // Group 2: Backend & Credentials (expandable clean rows)
            item {
                GroupedCardContainer {
                    GroupedRowHeader(
                        icon = Icons.Rounded.Link,
                        title = "Backend",
                        onClick = { expandBackend = !expandBackend },
                        trailing = {
                            Icon(
                                if (expandBackend) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = palette.textMuted,
                            )
                        },
                    )
                    AnimatedVisibility(visible = expandBackend) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = backendUrlDraft,
                                onValueChange = { backendUrlDraft = it },
                                label = { Text("Server URL") },
                                singleLine = true,
                                colors = fieldColors,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                                modifier = Modifier.fillMaxWidth().testTag("pref_backend_url_input"),
                            )
                            if (backendCheckState != null) {
                                Text(
                                    backendCheckState.message,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (backendCheckState.reachable) palette.accentGreen else palette.accentCoral,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (!StarkUrlValidator.isValidHttpUrl(backendUrlDraft)) {
                                            localError = "Invalid URL"
                                        } else {
                                            localError = null
                                            onSaveBackendUrl(backendUrlDraft)
                                        }
                                    },
                                    shape = RoundedCornerShape(99.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("pref_save_endpoints_button"),
                                ) {
                                    Text("Save")
                                }
                                OutlinedButton(
                                    onClick = onTestBackend,
                                    enabled = !isCheckingBackend,
                                    shape = RoundedCornerShape(99.dp),
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("pref_test_backend_button"),
                                ) {
                                    if (isCheckingBackend) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.textPrimary)
                                    } else {
                                        Text("Ping", color = palette.textPrimary)
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))

                    GroupedRowHeader(
                        icon = Icons.Rounded.Key,
                        title = "Credentials",
                        onClick = { expandCreds = !expandCreds },
                        trailing = {
                            Icon(
                                if (expandCreds) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = palette.textMuted,
                            )
                        },
                    )
                    AnimatedVisibility(visible = expandCreds) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = apiKeyDraft,
                                onValueChange = { apiKeyDraft = it },
                                label = { Text("API Key") },
                                singleLine = true,
                                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showApiKey = !showApiKey }) {
                                        Icon(
                                            if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = "Toggle visibility",
                                            tint = palette.textMuted,
                                        )
                                    }
                                },
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth().testTag("pref_api_key_input"),
                            )
                            OutlinedTextField(
                                value = bearerDraft,
                                onValueChange = { bearerDraft = it },
                                label = { Text("Bearer Token") },
                                singleLine = true,
                                visualTransformation = if (showBearer) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showBearer = !showBearer }) {
                                        Icon(
                                            if (showBearer) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = "Toggle visibility",
                                            tint = palette.textMuted,
                                        )
                                    }
                                },
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth().testTag("pref_bearer_input"),
                            )
                            OutlinedTextField(
                                value = emailDraft,
                                onValueChange = { emailDraft = it },
                                label = { Text("Email") },
                                singleLine = true,
                                colors = fieldColors,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier.fillMaxWidth().testTag("pref_email_input"),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = { onSaveCredentials(apiKeyDraft, bearerDraft, emailDraft) },
                                    shape = RoundedCornerShape(99.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.ctaPillBg, contentColor = palette.ctaPillText),
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("pref_save_credentials_button"),
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save")
                                }
                                IconButton(
                                    onClick = {
                                        apiKeyDraft = ""
                                        bearerDraft = ""
                                        emailDraft = ""
                                        onClearCredentials()
                                    },
                                    modifier = Modifier.testTag("pref_clear_credentials_button"),
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, "Clear", tint = palette.accentCoral)
                                }
                            }
                        }
                    }
                }
            }

            // Group 3: Options toggles
            item {
                GroupedCardContainer {
                    GroupedRowHeader(
                        icon = Icons.Rounded.Tune,
                        title = "Streaming",
                        trailing = {
                            Switch(
                                checked = prefs.enableGeneAiStreaming,
                                onCheckedChange = { onTogglePref(StarkPrefToggle.ENABLE_GENE_AI_STREAMING, it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = palette.ctaPillBg),
                                modifier = Modifier.testTag("pref_toggle_streaming"),
                            )
                        },
                    )
                    HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 16.dp))
                    GroupedRowHeader(
                        icon = Icons.Rounded.Tune,
                        title = "Local Only",
                        trailing = {
                            Switch(
                                checked = prefs.ragOnlyMode,
                                onCheckedChange = { onTogglePref(StarkPrefToggle.RAG_ONLY_MODE, it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = palette.ctaPillBg),
                                modifier = Modifier.testTag("pref_toggle_local_only"),
                            )
                        },
                    )
                }
            }
        }

        // Bottom pill action row (mirrors reference screenshot 5)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            OutlinedButton(
                onClick = onResetDefaults,
                shape = RoundedCornerShape(99.dp),
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("pref_reset_defaults_button"),
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Reset Defaults", color = palette.textPrimary)
            }
        }
    }
}

@Composable
private fun GroupedCardContainer(content: @Composable () -> Unit) {
    val palette = LocalStarkPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.bgCard),
    ) {
        content()
    }
}

@Composable
private fun GroupedRowHeader(
    icon: ImageVector,
    title: String,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    val palette = LocalStarkPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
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
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}
