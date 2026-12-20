package app.eddy.browser.biotech

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.eddy.browser.R
import app.eddy.browser.ui.theme.LocalStudioColors
import app.eddy.browser.ui.theme.MonoFontFamily
import app.eddy.browser.ui.theme.StudioCard
import app.eddy.browser.ui.theme.TintedIconTile
import app.eddy.browser.util.str
import java.util.Locale

/**
 * Editorial Claude-inspired Reasoning & Streamed Response component:
 * - Minimal inline expandable Thinking Process row (`Thinking · 1.2s ›` / `Thought for 2.4s ›`)
 *   with expandable AI-purple left rail and live thought token count.
 * - Compact inline tool execution trace rows.
 * - Spacious editorial prose with live streaming caret (`▍`), live token badge, model tag,
 *   and an inline Artifact Card for long scientific reports (tapping opens the Full-Screen Reader).
 */
@Composable
fun ReasoningResponseCard(
    reasoningText: String,
    responseText: String,
    isThinking: Boolean,
    isStreaming: Boolean,
    thinkingDurationMs: Long,
    streamedTokenCount: Int,
    modelLabel: String,
    steps: List<AgentToolStep>,
    error: String?,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
    artifactTitle: String = "",
    onOpenArtifact: (() -> Unit)? = null,
) {
    val studio = LocalStudioColors.current
    val hasReasoning = reasoningText.isNotBlank() || isThinking
    var reasoningExpanded by remember { mutableStateOf(isThinking) }
    var userToggled by remember { mutableStateOf(false) }

    LaunchedEffect(isThinking, isStreaming, responseText.isNotEmpty()) {
        if (!userToggled) {
            reasoningExpanded = isThinking || (isStreaming && responseText.isEmpty())
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "aiStreamPulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Reverse),
        label = "caretAlpha",
    )

    Column(
        modifier = modifier.fillMaxWidth().testTag("reasoning_response_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 1. Minimal Inline Expandable Thinking Process Row (Claude Screenshot 4 aesthetic)
        if (hasReasoning) {
            ThinkingProcessInlineRow(
                reasoningText = reasoningText,
                isThinking = isThinking,
                thinkingDurationMs = thinkingDurationMs,
                expanded = reasoningExpanded,
                pulseAlpha = pulseAlpha,
                onToggle = {
                    userToggled = true
                    reasoningExpanded = !reasoningExpanded
                },
            )
        }

        // 2. Inline Tool Execution Steps (excluding hidden internal routing steps)
        val visibleSteps = steps.filterNot { it.isHidden }
        if (visibleSteps.isNotEmpty()) {
            ReasoningStepsInlineList(steps = visibleSteps)
        }

        // 3. Editorial Response Prose & Streaming Token Telemetry
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Subtle model & live token pill header
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = studio.aiPurple,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = modelLabel.ifBlank { str(R.string.biotech_agent_title) },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (streamedTokenCount > 0 || isStreaming) {
                    Surface(
                        shape = CircleShape,
                        color = studio.elevatedPill,
                        border = BorderStroke(1.dp, studio.hairlineBorder),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (isStreaming) {
                                Box(
                                    Modifier
                                        .size(6.dp)
                                        .alpha(pulseAlpha)
                                        .clip(CircleShape)
                                        .background(studio.aiPurple),
                                )
                            }
                            Text(
                                text = if (streamedTokenCount > 0) "$streamedTokenCount tok" else "streaming",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = if (isStreaming) studio.aiPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            when {
                error != null -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = str(R.string.error),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                responseText.isBlank() && (isStreaming || isThinking) -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = studio.aiPurple,
                        )
                        Text(
                            text = if (isThinking) str(R.string.reasoning_thinking_status) else str(R.string.reasoning_streaming_status),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                else -> {
                    SelectionContainer {
                        val rendered = buildAnnotatedString {
                            append(responseText)
                            if (isStreaming) {
                                withStyle(
                                    SpanStyle(
                                        color = studio.aiPurple.copy(alpha = pulseAlpha),
                                        fontWeight = FontWeight.Bold,
                                    ),
                                ) {
                                    append(" ▍")
                                }
                            }
                        }
                        Text(
                            text = rendered,
                            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("streamed_response_tokens"),
                        )
                    }

                    // Claude Screenshot 4 Inline Document / Artifact Card for substantial completed answers
                    if (!isStreaming && responseText.length >= 220 && onOpenArtifact != null) {
                        val resolvedTitle = artifactTitle.ifBlank {
                            responseText.lineSequence()
                                .firstOrNull { it.isNotBlank() }
                                ?.trimStart('#', '*', '-', ' ')
                                ?.take(52)
                                ?: "Biotech Research Report"
                        }
                        StudioCard(
                            onClick = onOpenArtifact,
                            containerColor = studio.elevatedCard,
                            borderColor = studio.hairlineBorder,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth().testTag("inline_artifact_card"),
                        ) {
                            Row(
                                Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                TintedIconTile(
                                    icon = Icons.Rounded.Description,
                                    tint = Color(0xFF3B82F6),
                                    size = 42.dp,
                                    iconSize = 21.dp,
                                    cornerRadius = 12.dp,
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = resolvedTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = str(R.string.studio_artifact_badge),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.IosShare,
                                    contentDescription = str(R.string.studio_open_artifact),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    if (!isStreaming && responseText.isNotBlank()) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End,
                        ) {
                            IconButton(
                                onClick = onCopy,
                                modifier = Modifier.testTag("copy_streamed_response"),
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = str(R.string.copy, str(R.string.message)),
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThinkingProcessInlineRow(
    reasoningText: String,
    isThinking: Boolean,
    thinkingDurationMs: Long,
    expanded: Boolean,
    pulseAlpha: Float,
    onToggle: () -> Unit,
) {
    val studio = LocalStudioColors.current
    val durationLabel = formatThinkingDuration(thinkingDurationMs)
    val thoughtTokens = remember(reasoningText) { AiChatRepository.estimateTokens(reasoningText) }

    Column(
        modifier = Modifier.fillMaxWidth().testTag("thinking_process_panel"),
    ) {
        // Clean inline collapsible row matching Claude Screenshot 4
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onToggle)
                .padding(horizontal = 4.dp, vertical = 6.dp)
                .testTag("thinking_process_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isThinking) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = studio.aiPurple,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = null,
                    tint = studio.aiPurple,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = if (isThinking) {
                    str(R.string.reasoning_thinking_live, durationLabel)
                } else {
                    str(R.string.reasoning_thought_for, durationLabel)
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (isThinking) studio.aiPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (thoughtTokens > 0) {
                Text(
                    text = "· ${thoughtTokens}t",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = studio.aiPurple.copy(alpha = 0.85f),
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = if (expanded) str(R.string.reasoning_collapse) else str(R.string.reasoning_expand),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = studio.aiPurpleSoft,
                border = BorderStroke(1.dp, studio.aiPurpleBorder),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier
                            .width(2.5.dp)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(studio.aiPurple.copy(alpha = 0.7f)),
                    )
                    SelectionContainer(Modifier.weight(1f)) {
                        val content = buildAnnotatedString {
                            append(reasoningText.ifBlank { str(R.string.reasoning_initializing) })
                            if (isThinking) {
                                withStyle(SpanStyle(color = studio.aiPurple.copy(alpha = pulseAlpha))) {
                                    append(" ▍")
                                }
                            }
                        }
                        Text(
                            text = content,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = MonoFontFamily,
                                lineHeight = 18.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
                            modifier = Modifier.testTag("thinking_process_text"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReasoningStepsInlineList(steps: List<AgentToolStep>) {
    val studio = LocalStudioColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = studio.elevatedCard,
        border = BorderStroke(1.dp, studio.hairlineBorder),
        modifier = Modifier.fillMaxWidth().testTag("reasoning_steps_panel"),
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            steps.forEach { step ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (step.status) {
                        ToolStepStatus.RUNNING -> CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = studio.aiPurple,
                        )
                        ToolStepStatus.DONE -> Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = str(R.string.done),
                            modifier = Modifier.size(16.dp),
                            tint = studio.aiPurple,
                        )
                        ToolStepStatus.FAILED -> Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = str(R.string.error),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = step.displayTitle,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (step.argumentSummary.isNotBlank()) {
                                Text(
                                    text = step.argumentSummary,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = studio.aiPurple,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (step.resultSummary.isNotBlank()) {
                            Text(
                                text = step.resultSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun formatThinkingDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "0.1s"
    val seconds = durationMs / 1000.0
    return if (seconds < 60.0) {
        String.format(Locale.US, "%.1fs", seconds.coerceAtLeast(0.1))
    } else {
        val mins = (seconds / 60.0).toInt()
        val remSec = (seconds % 60.0).toInt()
        "${mins}m ${remSec}s"
    }
}
