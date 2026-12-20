package app.eddy.browser.biotech

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.eddy.browser.ui.theme.LocalStudioColors

/**
 * n8n-style horizontal connected workflow progress line showing live step-by-step
 * execution (Inspect -> Classify -> Clean & QC -> Analyze -> Visualize -> Report).
 */
@Composable
fun WorkflowProgressLine(
    steps: List<WorkflowNodeState>,
    routeLabel: String = "",
    modifier: Modifier = Modifier,
) {
    if (steps.isEmpty()) return
    val studio = LocalStudioColors.current
    val pulseTransition = rememberInfiniteTransition(label = "wfPulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "pulseAlpha",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = studio.recessedBar,
        border = BorderStroke(1.dp, studio.hairlineBorder),
    ) {
        Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "AUTOMATED WORKFLOW",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (routeLabel.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = studio.aiPurpleSoft,
                        border = BorderStroke(1.dp, studio.aiPurpleBorder),
                    ) {
                        Text(
                            text = routeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = studio.aiPurple,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(steps, key = { idx, s -> "${s.id}_$idx" }) { index, step ->
                    val isDone = step.status == "completed"
                    val isRunning = step.status == "running"
                    val isSkipped = step.status == "skipped"
                    val isFailed = step.status == "failed"

                    val accent = when {
                        isDone -> Color(0xFF34D399)
                        isRunning -> studio.aiPurple
                        isFailed -> Color(0xFFF87171)
                        else -> studio.hairlineBorder
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = studio.elevatedCard,
                        border = BorderStroke(1.dp, accent),
                        modifier = Modifier
                            .widthIn(min = 126.dp, max = 164.dp)
                            .alpha(if (isSkipped) 0.55f else if (isRunning) pulseAlpha else 1f),
                    ) {
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(Modifier.size(8.dp).background(accent, CircleShape))
                                Text(
                                    text = "${step.stepNumber}. ${step.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = step.detail.ifBlank { step.subtitle },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }

                    if (index < steps.lastIndex) {
                        Box(
                            Modifier
                                .width(20.dp)
                                .height(2.dp)
                                .background(if (isDone) Color(0xFF34D399) else studio.hairlineBorder),
                        )
                    }
                }
            }
        }
    }
}
