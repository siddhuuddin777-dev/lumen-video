package com.lumen.video.ui.stream

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lumen.video.data.db.StreamSourceEntity
import com.lumen.video.sources.SourceType
import com.lumen.video.theme.LumenColors
import com.lumen.video.ui.components.SpecBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourcesManagerSheet(
    sources: List<StreamSourceEntity>,
    onAddSource: (name: String, type: SourceType, url: String, username: String, password: String) -> Unit,
    onToggleSource: (String, Boolean) -> Unit,
    onDeleteSource: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedType by remember { mutableStateOf(SourceType.MANIFEST_ADDON) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LumenColors.Surface1,
        contentColor = LumenColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Manage Sources", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Add direct HLS/M3U8 streams, WebDAV / Open Directory indexes, or JSON add-on manifest URLs.",
                style = MaterialTheme.typography.bodySmall,
                color = LumenColors.TextSecondary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SourceType.entries.forEach { t ->
                    val selected = selectedType == t
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) LumenColors.TextPrimary else LumenColors.Surface2)
                            .clickable { selectedType = t }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = when (t) {
                                SourceType.DIRECT_M3U8 -> "HLS / URL"
                                SourceType.WEBDAV -> "WebDAV"
                                SourceType.MANIFEST_ADDON -> "Manifest"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) LumenColors.Black else LumenColors.TextSecondary
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Display name") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LumenColors.TextPrimary,
                    unfocusedBorderColor = LumenColors.BorderSubtle
                ),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                placeholder = {
                    Text(
                        when (selectedType) {
                            SourceType.DIRECT_M3U8 -> "https://example.com/playlist.m3u8"
                            SourceType.WEBDAV -> "https://nas.local/videos/"
                            SourceType.MANIFEST_ADDON -> "https://addon.example.com/manifest.json"
                        }
                    )
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LumenColors.TextPrimary,
                    unfocusedBorderColor = LumenColors.BorderSubtle
                ),
                modifier = Modifier.fillMaxWidth()
            )
            if (selectedType == SourceType.WEBDAV) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        placeholder = { Text("User (optional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        placeholder = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Button(
                onClick = {
                    if (url.isNotBlank()) {
                        onAddSource(name, selectedType, url, username, password)
                        name = ""
                        url = ""
                        username = ""
                        password = ""
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LumenColors.AccentRed,
                    contentColor = LumenColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Add Source")
            }

            if (sources.isNotEmpty()) {
                HorizontalDivider(color = LumenColors.BorderSubtle)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    sources.forEach { source ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(LumenColors.Void)
                                .border(0.5.dp, LumenColors.BorderSubtle, RoundedCornerShape(12.dp))
                                .padding(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(source.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    SpecBadge(source.type.substringBefore('_'))
                                }
                                Text(
                                    source.baseUrl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LumenColors.TextTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = source.enabled,
                                onCheckedChange = { onToggleSource(source.id, it) }
                            )
                            IconButton(onClick = { onDeleteSource(source.id) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = LumenColors.TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
