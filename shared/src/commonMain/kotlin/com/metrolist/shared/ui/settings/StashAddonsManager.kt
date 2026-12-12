/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:Suppress("FunctionName", "ktlint:standard:no-wildcard-imports")

package com.metrolist.shared.ui.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.*
import com.metrolist.shared.streaming.AddonRegistry
import com.metrolist.shared.streaming.StashAddonClient
import com.metrolist.shared.streaming.StashAddonEntry
import com.metrolist.shared.ui.icons.MetrolistIcons
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun StashAddonsManager(
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var addons by remember { mutableStateOf(AddonRegistry.loadAddons()) }
    var urlInput by remember { mutableStateOf("") }
    var isAdding by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colorScheme.secondaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(Res.string.stash_addons_priority_note),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(12.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = {
                    urlInput = it
                    errorMessage = null
                },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text(stringResource(Res.string.stash_addons_add_url)) },
                placeholder = { Text(stringResource(Res.string.stash_addons_url_hint)) },
                enabled = !isAdding,
            )

            Button(
                onClick = {
                    val trimmed = urlInput.trim()
                    if (trimmed.isBlank()) return@Button
                    isAdding = true
                    errorMessage = null
                    scope.launch {
                        StashAddonClient
                            .fetchManifest(trimmed)
                            .onSuccess { entry ->
                                addons = AddonRegistry.upsertAddon(entry)
                                urlInput = ""
                                onChanged()
                            }.onFailure { err ->
                                errorMessage = err.message ?: "Failed to load manifest.json"
                            }
                        isAdding = false
                    }
                },
                enabled = !isAdding && urlInput.isNotBlank(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Icon(
                    imageVector = MetrolistIcons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(stringResource(Res.string.add))
            }
        }

        errorMessage?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.error,
            )
        }

        if (addons.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(Res.string.stash_addons_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp),
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                addons.forEachIndexed { index, entry ->
                    AddonEntryRow(
                        entry = entry,
                        canMoveUp = index > 0,
                        canMoveDown = index < addons.lastIndex,
                        onToggle = { enabled ->
                            addons = AddonRegistry.setAddonEnabled(entry.baseUrl, enabled)
                            onChanged()
                        },
                        onMoveUp = {
                            addons = AddonRegistry.moveAddon(entry.baseUrl, -1)
                            onChanged()
                        },
                        onMoveDown = {
                            addons = AddonRegistry.moveAddon(entry.baseUrl, 1)
                            onChanged()
                        },
                        onRemove = {
                            addons = AddonRegistry.removeAddon(entry.baseUrl)
                            onChanged()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AddonEntryRow(
    entry: StashAddonEntry,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainer,
        modifier =
            Modifier
                .fillMaxWidth()
                .border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = MetrolistIcons.Outlined.Extension,
                    contentDescription = null,
                    tint = if (entry.enabled) colorScheme.primary else colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${entry.name} v${entry.version}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = entry.baseUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = entry.enabled,
                    onCheckedChange = onToggle,
                )
            }
            if (entry.description.isNotBlank() || entry.capabilities.isNotEmpty()) {
                val capText =
                    buildString {
                        if (entry.capabilities.isNotEmpty()) {
                            append(entry.capabilities.joinToString(" • "))
                        }
                        if (entry.description.isNotBlank()) {
                            if (isNotEmpty()) append(" — ")
                            append(entry.description)
                        }
                    }
                Text(
                    text = capText,
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                    Icon(MetrolistIcons.Outlined.KeyboardArrowUp, contentDescription = null)
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                    Icon(MetrolistIcons.Outlined.KeyboardArrowDown, contentDescription = null)
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = MetrolistIcons.Outlined.Delete,
                        contentDescription = stringResource(Res.string.delete),
                        tint = colorScheme.error,
                    )
                }
            }
        }
    }
}
