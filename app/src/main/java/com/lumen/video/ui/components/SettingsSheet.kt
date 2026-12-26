package com.lumen.video.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lumen.video.data.prefs.UserSettings
import com.lumen.video.theme.LumenColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: UserSettings,
    onDismiss: () -> Unit,
    onSaveTmdbKey: (String) -> Unit,
    onHindiPriorityChange: (Boolean) -> Unit,
    onFilter4kChange: (Boolean) -> Unit,
    onNightDialogueChange: (Boolean) -> Unit,
    onAutoPauseBtChange: (Boolean) -> Unit,
    onBackgroundAudioChange: (Boolean) -> Unit,
    onAutoPlayNextChange: (Boolean) -> Unit,
    onDefaultDecoderChange: (String) -> Unit,
    onSubtitleSizeChange: (Float) -> Unit,
    onSubtitleOffsetChange: (Float) -> Unit,
    onSubtitleOutlineChange: (Boolean) -> Unit,
    onOpenSources: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tmdbKeyDraft by remember(settings.tmdbApiKey) { mutableStateOf(settings.tmdbApiKey) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LumenColors.Surface1,
        contentColor = LumenColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium)

            SectionTitle("Audio · GOBOULT Z60")
            ToggleRow(
                title = "Night Dialogue Boost",
                subtitle = "Soft dynamic-range compressor for quiet speech",
                checked = settings.nightDialogueBoost,
                onCheckedChange = onNightDialogueChange
            )
            ToggleRow(
                title = "Auto-pause on Bluetooth disconnect",
                subtitle = "Pauses instantly when earbuds disconnect or case closes",
                checked = settings.autoPauseBluetoothDisconnect,
                onCheckedChange = onAutoPauseBtChange
            )
            ToggleRow(
                title = "Background Audio",
                subtitle = "Keep audio playing with screen off or app minimized",
                checked = settings.backgroundAudioEnabled,
                onCheckedChange = onBackgroundAudioChange
            )

            HorizontalDivider(color = LumenColors.BorderSubtle)
            SectionTitle("Playback & Decoder")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Default Decoder", style = MaterialTheme.typography.titleSmall)
                    Text("HW-first with automatic SW fallback", style = MaterialTheme.typography.bodySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("AUTO" to "HW Auto", "SW" to "SW").forEach { (code, label) ->
                        val selected = settings.defaultDecoderMode == code ||
                            (code == "AUTO" && settings.defaultDecoderMode == "HW")
                        OutlinedButton(
                            onClick = { onDefaultDecoderChange(code) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (selected) LumenColors.TextPrimary else LumenColors.Surface2,
                                contentColor = if (selected) LumenColors.Black else LumenColors.TextPrimary
                            )
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            ToggleRow(
                title = "Auto-play Next Episode",
                subtitle = "Shows countdown chip when an episode ends",
                checked = settings.autoPlayNextEpisode,
                onCheckedChange = onAutoPlayNextChange
            )

            HorizontalDivider(color = LumenColors.BorderSubtle)
            SectionTitle("Subtitles")
            Column {
                Text("Size: ${settings.subtitleFontSizeSp.toInt()} sp", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = settings.subtitleFontSizeSp,
                    onValueChange = onSubtitleSizeChange,
                    valueRange = 12f..32f
                )
                Text("Vertical Position: ${settings.subtitleBottomOffsetDp.toInt()} dp", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = settings.subtitleBottomOffsetDp,
                    onValueChange = onSubtitleOffsetChange,
                    valueRange = 16f..140f
                )
            }
            ToggleRow(
                title = "AMOLED Edge Outline",
                subtitle = "Crisp black border outline for zero-box readability",
                checked = settings.subtitleEdgeOutline,
                onCheckedChange = onSubtitleOutlineChange
            )

            HorizontalDivider(color = LumenColors.BorderSubtle)
            SectionTitle("Stream Hub & Sources")
            ToggleRow(
                title = "Hindi-Dubbed Priority",
                subtitle = "Surfaces Hindi-dubbed audio & streams first",
                checked = settings.hindiDubbedPriority,
                onCheckedChange = onHindiPriorityChange
            )
            ToggleRow(
                title = "Smart Resolution Filter",
                subtitle = "Hide huge 4K streams when on mobile data",
                checked = settings.filter4kOnMobileData,
                onCheckedChange = onFilter4kChange
            )

            Text("TMDB API Key (Free v3 key)", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = tmdbKeyDraft,
                onValueChange = { tmdbKeyDraft = it },
                placeholder = { Text("Paste TMDB v3 API key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LumenColors.TextPrimary,
                    unfocusedBorderColor = LumenColors.BorderSubtle,
                    focusedTextColor = LumenColors.TextPrimary,
                    unfocusedTextColor = LumenColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onSaveTmdbKey(tmdbKeyDraft) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LumenColors.TextPrimary,
                        contentColor = LumenColors.Black
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save Key")
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenSources()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Manage Sources", color = LumenColors.TextPrimary)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = LumenColors.AccentRed,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = LumenColors.TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LumenColors.TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LumenColors.Black,
                checkedTrackColor = LumenColors.TextPrimary,
                uncheckedThumbColor = LumenColors.TextSecondary,
                uncheckedTrackColor = LumenColors.Surface3
            )
        )
    }
}
