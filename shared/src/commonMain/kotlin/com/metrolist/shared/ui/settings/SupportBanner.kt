/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:Suppress("FunctionName", "ktlint:standard:no-wildcard-imports")

package com.metrolist.shared.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.*
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.icons.MetrolistIcons
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private const val BAOBEI_UPI_ID = "utkarshprp23-2@oksbi"
private const val BAOBEI_UPI_URI = "upi://pay?pa=utkarshprp23-2@oksbi&pn=Baobei&cu=INR"
private const val SUPPORT_GOAL_USD = 10f

@Composable
fun SupportBanner(
    modifier: Modifier = Modifier,
    onOpenUrl: ((String) -> Unit)? = null,
    onCopyText: ((label: String, text: String) -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    var showUpiDialog by remember { mutableStateOf(false) }
    var raisedUsd by remember { mutableStateOf(Settings.shared.supportGoalRaisedUsd.coerceIn(0f, SUPPORT_GOAL_USD)) }
    val targetFraction = (raisedUsd / SUPPORT_GOAL_USD).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "supportGoalProgress",
    )

    val cardShape = RoundedCornerShape(22.dp)
    val accentGradient =
        Brush.horizontalGradient(
            listOf(
                colorScheme.primary,
                colorScheme.tertiary,
            ),
        )

    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(cardShape)
                .border(1.dp, colorScheme.primary.copy(alpha = 0.24f), cardShape)
                .clickable { showUpiDialog = true },
        shape = cardShape,
        color = colorScheme.primaryContainer.copy(alpha = 0.36f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MetrolistIcons.Filled.Favorite,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(Res.string.support_banner_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(Res.string.support_banner_tagline),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }

                Button(
                    onClick = { showUpiDialog = true },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(Res.string.support_banner_button))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.support_banner_goal, formatUsd(raisedUsd)),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface,
                    )
                    Text(
                        text = "${((targetFraction * 100f).roundToInt())}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(colorScheme.surfaceContainerHighest),
                ) {
                    if (animatedProgress > 0.01f) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(animatedProgress.coerceAtLeast(0.03f))
                                    .clip(CircleShape)
                                    .background(accentGradient),
                        )
                    }
                }
            }
        }
    }

    if (showUpiDialog) {
        val upiLabel = stringResource(Res.string.support_upi_id_label)
        val noAppText = stringResource(Res.string.support_upi_no_app)
        val copiedText = stringResource(Res.string.support_upi_copied)
        var statusMessage by remember { mutableStateOf<String?>(null) }

        fun copyUpi(message: String) {
            if (onCopyText != null) {
                onCopyText(upiLabel, BAOBEI_UPI_ID)
            } else {
                clipboard.setText(AnnotatedString(BAOBEI_UPI_ID))
            }
            statusMessage = message
        }

        AlertDialog(
            onDismissRequest = { showUpiDialog = false },
            icon = {
                Icon(
                    imageVector = MetrolistIcons.Filled.Favorite,
                    contentDescription = null,
                    tint = colorScheme.primary,
                )
            },
            title = { Text(stringResource(Res.string.support_upi_sheet_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(Res.string.support_upi_sheet_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colorScheme.surfaceContainerHigh,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                .clickable { copyUpi(copiedText) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = upiLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = BAOBEI_UPI_ID,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurface,
                                )
                            }
                            IconButton(onClick = { copyUpi(copiedText) }) {
                                Icon(
                                    imageVector = MetrolistIcons.Outlined.ContentCopy,
                                    contentDescription = stringResource(Res.string.support_upi_copy),
                                    tint = colorScheme.primary,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { copyUpi(copiedText) },
                            modifier = Modifier.weight(1f),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Icon(
                                imageVector = MetrolistIcons.Outlined.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.support_upi_copy))
                        }

                        FilledTonalButton(
                            onClick = {
                                val launched =
                                    runCatching {
                                        if (onOpenUrl != null) {
                                            onOpenUrl(BAOBEI_UPI_URI)
                                        } else {
                                            uriHandler.openUri(BAOBEI_UPI_URI)
                                        }
                                    }.isSuccess
                                if (!launched) {
                                    copyUpi(noAppText)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(stringResource(Res.string.support_upi_pay_now))
                        }
                    }

                    AnimatedVisibility(visible = statusMessage != null) {
                        statusMessage?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelMedium,
                                color = colorScheme.primary,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showUpiDialog = false },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(Res.string.close))
                }
            },
        )
    }
}

private fun formatUsd(amount: Float): String {
    val cents = (amount * 100f).roundToInt().coerceAtLeast(0)
    val whole = cents / 100
    val rem = cents % 100
    return if (rem == 0) {
        whole.toString()
    } else {
        "$whole.${rem.toString().padStart(2, '0')}"
    }
}
