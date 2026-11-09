package com.myvault.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myvault.app.data.dictation.DictationEngineType
import com.myvault.app.data.dictation.DictationMode
import com.myvault.app.data.dictation.DictationStatus
import com.myvault.app.data.dictation.DictationUiState
import com.myvault.app.ui.theme.VaultShapes
import com.myvault.app.ui.theme.VaultThemeTokens

@Composable
fun DictationStatusBar(
    state: DictationUiState,
    onStopClick: () -> Unit,
    onCancelClick: () -> Unit,
    onEngineSelect: (DictationEngineType) -> Unit,
    onDismissError: () -> Unit,
    onRestoreOriginal: () -> Unit = {},
    onDismissRestorable: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = VaultThemeTokens.colors
    val errorColor = Color(0xFFE53935)
    var engineMenuOpen by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = state.isActive || state.status == DictationStatus.Error || state.hasRestorableOriginal,
        enter = fadeIn(tween(140)) + slideInVertically(tween(140)) { it / 2 },
        exit = fadeOut(tween(120)) + slideOutVertically(tween(120)) { it / 2 },
        modifier = modifier.testTag("DictationStatusBar"),
    ) {
        val borderColor: Color = when {
            state.isRecording -> colors.accent.copy(alpha = 0.5f)
            state.hasRestorableOriginal -> colors.accent.copy(alpha = 0.4f)
            state.status == DictationStatus.Error -> errorColor.copy(alpha = 0.5f)
            else -> colors.border
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            color = colors.elevated,
            shape = VaultShapes.sm,
            border = BorderStroke(1.dp, borderColor),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Top Action Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Restorable Original state
                    if (state.hasRestorableOriginal) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f, fill = false),
                        ) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = "Structured",
                                modifier = Modifier.size(15.dp),
                                tint = colors.accent,
                            )
                            Text(
                                text = "Note structured",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.accent,
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                onClick = onRestoreOriginal,
                                shape = RoundedCornerShape(6.dp),
                                color = colors.inset,
                                border = BorderStroke(0.5.dp, colors.border),
                                modifier = Modifier.testTag("DictationRestoreOriginalButton"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Undo,
                                        contentDescription = "Restore Original",
                                        modifier = Modifier.size(12.dp),
                                        tint = colors.textSecondary,
                                    )
                                    Text(
                                        text = "Restore Original",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        color = colors.text,
                                    )
                                }
                            }

                            Surface(
                                onClick = onDismissRestorable,
                                shape = RoundedCornerShape(6.dp),
                                color = colors.accentSoft,
                                border = BorderStroke(0.5.dp, colors.accentBorder),
                                modifier = Modifier.testTag("DictationKeepStructuredButton"),
                            ) {
                                Text(
                                    text = "Keep",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = colors.accent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    } else {
                        // Left: Indicator + Timer / Status
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f, fill = false),
                        ) {
                            when (state.status) {
                                DictationStatus.Listening -> {
                                    RecordingPulseDot()
                                    val minutes = state.elapsedSeconds / 60
                                    val seconds = state.elapsedSeconds % 60
                                    val timeStr = "%02d:%02d".format(minutes, seconds)
                                    Text(
                                        text = timeStr,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = colors.text,
                                    )
                                    if (state.isLiveMode) {
                                        Surface(
                                            shape = RoundedCornerShape(3.dp),
                                            color = colors.accentSoft,
                                            border = BorderStroke(0.5.dp, colors.accentBorder),
                                        ) {
                                            Text(
                                                text = "LIVE",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                color = colors.accent,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                            )
                                        }
                                    } else {
                                        AudioWaveformBars(amplitude = state.audioAmplitude)
                                    }
                                }
                                DictationStatus.Transcribing, DictationStatus.Processing -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.accent,
                                    )
                                    Text(
                                        text = if (state.isLiveMode) "Completing live transcript..." else "Transcribing speech...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                    )
                                }
                                DictationStatus.Structuring -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.accent,
                                    )
                                    Text(
                                        text = "Structuring note...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.accent,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                DictationStatus.Completed -> {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = "Completed",
                                        modifier = Modifier.size(16.dp),
                                        tint = colors.accent,
                                    )
                                    Text(
                                        text = "Inserted",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.accent,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                DictationStatus.Error -> {
                                    Icon(
                                        Icons.Rounded.ErrorOutline,
                                        contentDescription = "Error",
                                        modifier = Modifier.size(16.dp),
                                        tint = errorColor,
                                    )
                                    Text(
                                        text = state.errorMessage ?: "Dictation failed",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = errorColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                }
                                else -> {
                                    Text(
                                        text = "Starting microphone...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted,
                                    )
                                }
                            }
                        }

                        // Center: Engine Badge
                        Box {
                            Surface(
                                onClick = {
                                    if (!state.isRecording && !state.isProcessing) {
                                        engineMenuOpen = true
                                    }
                                },
                                shape = RoundedCornerShape(6.dp),
                                color = colors.inset,
                                border = BorderStroke(0.5.dp, colors.border),
                                modifier = Modifier.padding(horizontal = 4.dp),
                            ) {
                                Text(
                                    text = if (state.isLiveMode) "Live Mode" else state.engine.shortName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }

                            DropdownMenu(
                                expanded = engineMenuOpen,
                                onDismissRequest = { engineMenuOpen = false },
                            ) {
                                DictationEngineType.entries.forEach { engineType ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = engineType.displayName,
                                                fontWeight = if (engineType == state.engine) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            engineMenuOpen = false
                                            onEngineSelect(engineType)
                                        },
                                    )
                                }
                            }
                        }

                        // Right: Action buttons (Done / Cancel / Dismiss)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (state.isRecording) {
                                // Stop & Insert button
                                Surface(
                                    onClick = onStopClick,
                                    shape = RoundedCornerShape(6.dp),
                                    color = colors.accentSoft,
                                    border = BorderStroke(1.dp, colors.accentBorder),
                                    modifier = Modifier.testTag("DictationStopButton"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = "Done",
                                            modifier = Modifier.size(13.dp),
                                            tint = colors.accent,
                                        )
                                        Text(
                                            text = "Done",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = colors.accent,
                                        )
                                    }
                                }

                                // Cancel button
                                Surface(
                                    onClick = onCancelClick,
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.Transparent,
                                    modifier = Modifier.size(28.dp).testTag("DictationCancelButton"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Cancel",
                                            modifier = Modifier.size(14.dp),
                                            tint = colors.textMuted,
                                        )
                                    }
                                }
                            } else if (state.status == DictationStatus.Error) {
                                Surface(
                                    onClick = onDismissError,
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.Transparent,
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Dismiss error",
                                            modifier = Modifier.size(14.dp),
                                            tint = colors.textMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Live mode streaming text box (visible only during active Live recording)
                if (state.isLiveMode && state.isRecording) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.inset)
                            .border(BorderStroke(0.5.dp, colors.border.copy(alpha = 0.5f)), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        val hasText = state.liveFinalizedText.isNotBlank() || state.liveProvisionalText.isNotBlank()
                        if (!hasText) {
                            Text(
                                text = "Listening... words will appear here as you speak",
                                style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                                color = colors.textMuted,
                            )
                        } else {
                            Text(
                                text = buildAnnotatedString {
                                    if (state.liveFinalizedText.isNotBlank()) {
                                        append(state.liveFinalizedText)
                                        if (state.liveProvisionalText.isNotBlank()) {
                                            append(" ")
                                        }
                                    }
                                    if (state.liveProvisionalText.isNotBlank()) {
                                        withStyle(SpanStyle(color = colors.accent, fontStyle = FontStyle.Italic)) {
                                            append(state.liveProvisionalText)
                                        }
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = colors.text,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingPulseDot(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dotAlpha",
    )

    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(Color(0xFFE53935).copy(alpha = alpha)),
    )
}

@Composable
private fun AudioWaveformBars(
    amplitude: Float,
    modifier: Modifier = Modifier,
) {
    val colors = VaultThemeTokens.colors
    val clamped = amplitude.coerceIn(0f, 1f)

    Row(
        modifier = modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val bar1Height = (4 + clamped * 10).dp
        val bar2Height = (3 + clamped * 11).dp
        val bar3Height = (5 + clamped * 8).dp
        val bar4Height = (3 + clamped * 9).dp

        WaveformBar(bar1Height, colors.accent)
        WaveformBar(bar2Height, colors.accent)
        WaveformBar(bar3Height, colors.accent)
        WaveformBar(bar4Height, colors.accent)
    }
}

@Composable
private fun WaveformBar(
    height: androidx.compose.ui.unit.Dp,
    color: Color,
) {
    Box(
        modifier = Modifier
            .size(width = 2.dp, height = height)
            .clip(RoundedCornerShape(1.dp))
            .background(color),
    )
}
