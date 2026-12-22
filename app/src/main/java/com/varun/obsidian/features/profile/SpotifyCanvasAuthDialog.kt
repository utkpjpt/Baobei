package com.varun.obsidian.features.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.varun.obsidian.core.components.ObsidianDialog
import com.varun.obsidian.core.components.ObsidianSwitch
import com.varun.obsidian.core.data.local.UserPreferencesManager

@Composable
fun SpotifyCanvasAuthDialog(
    userPreferencesManager: UserPreferencesManager,
    onDismiss: () -> Unit
) {
    var tokenInput by remember { mutableStateOf(userPreferencesManager.spotifySpdcToken) }
    var autoHideInput by remember { mutableStateOf(userPreferencesManager.spotifyCanvasAutoHide) }
    var copiedToken by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    ObsidianDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.Black,
        borderColor = Color.White.copy(alpha = 0.10f),
        title = "Spotify Cover Art & Canvas",
        confirmText = "Save",
        dismissText = "Cancel",
        scrollableContent = true,
        onConfirm = {
            userPreferencesManager.spotifySpdcToken = tokenInput.trim()
            userPreferencesManager.spotifyCanvasAutoHide = autoHideInput
            onDismiss()
        },
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                // Setup Instructions Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF141417))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "1. Sign in at open.spotify.com in a web browser.\n2. Open Developer Tools, then Application > Cookies.\n3. Copy the value of the sp_dc cookie.\n4. Paste it into the box below.",
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                        color = Color(0xFF8E95A5)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // sp_dc cookie input
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    placeholder = { Text("Paste sp_dc cookie here", color = Color(0xFF6B7280)) },
                    label = { Text("sp_dc token", color = Color(0xFF9CA3AF)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color.White.copy(alpha = 0.5f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                        cursorColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (tokenInput.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A1A20))
                            .clickable {
                                clipboard.setText(AnnotatedString(tokenInput.trim()))
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                copiedToken = true
                                scope.launch {
                                    delay(1800)
                                    copiedToken = false
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (copiedToken) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = "Copy Token ID",
                            tint = if (copiedToken) Color(0xFF2ECC71) else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (copiedToken) "Token ID Copied" else "Copy Token ID",
                            color = if (copiedToken) Color(0xFF2ECC71) else Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 5-Second Inactivity Auto-Hide Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF141417))
                        .clickable { autoHideInput = !autoHideInput }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Auto-hide controls after 5 seconds",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    ObsidianSwitch(
                        checked = autoHideInput,
                        onCheckedChange = { autoHideInput = it },
                        activeColor = Color.White
                    )
                }

                if (userPreferencesManager.spotifySpdcToken.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(
                        onClick = {
                            userPreferencesManager.spotifySpdcToken = ""
                            tokenInput = ""
                            onDismiss()
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(
                            text = "Disconnect / Clear Token",
                            color = Color(0xFFFF5252),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    )
}
