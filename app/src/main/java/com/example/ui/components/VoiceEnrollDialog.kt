package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.ui.EnrollmentUiState
import com.example.ui.theme.CyanCore
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusEmerald

@Composable
fun VoiceEnrollDialog(
    state: EnrollmentUiState,
    slotIndex: Int,
    onNameChange: (String) -> Unit,
    onRecordSample: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RecordVoiceOver,
                            contentDescription = null,
                            tint = CyanCore,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(22.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "Enroll Voice Profile",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "SLOT $slotIndex OF 3 • 100% ON-DEVICE",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanCore,
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = state.nameDraft,
                    onValueChange = onNameChange,
                    label = { Text("Person's name (e.g. Nikhil)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    enabled = !state.isRecording,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanCore,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("enroll_voice_name_input"),
                )

                Spacer(Modifier.height(14.dp))

                // Sample counter pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SampleBadge(label = "Sample 1", done = state.sampleCount >= 1, modifier = Modifier.weight(1f))
                    SampleBadge(label = "Sample 2 (Optional)", done = state.sampleCount >= 2, modifier = Modifier.weight(1f))
                }

                Spacer(Modifier.height(12.dp))

                // Live recording meter / progress
                if (state.isRecording) {
                    LinearProgressIndicator(
                        progress = { state.recordingProgress },
                        color = CyanCore,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    // Real-time audio amplitude bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(state.liveAmplitude.coerceIn(0.05f, 1f))
                                .height(10.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(CyanCore),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }

                state.statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.isRecording) CyanCore else StatusEmerald,
                    )
                    Spacer(Modifier.height(6.dp))
                }

                state.errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusCoral,
                    )
                    Spacer(Modifier.height(6.dp))
                }

                Spacer(Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onRecordSample,
                    enabled = !state.isRecording && state.sampleCount < 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("enroll_record_sample_btn"),
                ) {
                    Icon(
                        imageVector = if (state.isRecording) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            state.isRecording -> "Recording sample…"
                            state.sampleCount == 0 -> "Record Sample 1 (3s)"
                            state.sampleCount == 1 -> "Record Sample 2 (3s)"
                            else -> "Max samples captured"
                        }
                    )
                }

                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onSave,
                    enabled = state.canSave,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("enroll_save_voice_btn"),
                ) {
                    Text("Save Voice Profile")
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("enroll_cancel_btn"),
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
private fun SampleBadge(
    label: String,
    done: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = if (done) StatusEmerald.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            1.dp,
            if (done) StatusEmerald.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
        ) {
            if (done) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = StatusEmerald,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (done) StatusEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
