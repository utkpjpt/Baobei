@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.automix_creative_fx
import com.metrolist.shared.generated.resources.automix_creative_fx_desc
import com.metrolist.shared.generated.resources.automix_delay_filtered
import com.metrolist.shared.generated.resources.automix_delay_pingpong
import com.metrolist.shared.generated.resources.automix_delay_slapback
import com.metrolist.shared.generated.resources.automix_delay_stereo
import com.metrolist.shared.generated.resources.automix_delay_style
import com.metrolist.shared.generated.resources.automix_delay_tape
import com.metrolist.shared.generated.resources.automix_dj
import com.metrolist.shared.generated.resources.automix_dj_desc
import com.metrolist.shared.generated.resources.automix_reverb_hall
import com.metrolist.shared.generated.resources.automix_reverb_plate
import com.metrolist.shared.generated.resources.automix_reverb_room
import com.metrolist.shared.generated.resources.automix_reverb_style
import com.metrolist.shared.generated.resources.automix_style_auto
import com.metrolist.shared.generated.resources.crossfade
import com.metrolist.shared.generated.resources.crossfade_duration
import com.metrolist.shared.generated.resources.flac_lossless_streaming
import com.metrolist.shared.generated.resources.flac_lossless_streaming_desc
import com.metrolist.shared.generated.resources.force_120hz
import com.metrolist.shared.generated.resources.force_120hz_desc
import com.metrolist.shared.generated.resources.liquid_glass_blur
import com.metrolist.shared.generated.resources.mix_and_glass_title
import com.metrolist.shared.generated.resources.seconds
import com.metrolist.shared.generated.resources.tidal_streaming_toggle
import com.metrolist.shared.generated.resources.tidal_streaming_toggle_desc
import com.metrolist.shared.generated.resources.track_transition_fade_desc
import com.metrolist.shared.playback.automix.AutoMixStateHolder
import com.metrolist.shared.settings.Settings
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * Shared instant toggle & tuning card for Crossfade, Auto-Mix, Creative Tuning,
 * DJ reverb/delay styles, and Liquid Glass blur intensity.
 */
@Composable
fun MixTuningCard(
    modifier: Modifier = Modifier,
    showAutoMixOptions: Boolean = true,
    showSliders: Boolean = true,
    showEffectChips: Boolean = false,
) {
    val settings = Settings.shared
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val container =
        if (MaterialTheme.colorScheme.surfaceContainerHigh.luminance() < 0.02f) {
            Color(0xFF1D1D23)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    Card(
        modifier = modifier.fillMaxWidth().liquidGlassOverlay(RoundedCornerShape(28.dp), isDark = isDark),
        shape = RoundedCornerShape(28.dp),
        border =
            if (isDark) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f))
            } else {
                null
            },
        colors =
            CardDefaults.cardColors(
                containerColor = container,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
    ) {
        MixTuningControlsColumn(
            modifier = Modifier.padding(20.dp),
            showAutoMixOptions = showAutoMixOptions,
            showSliders = showSliders,
            showEffectChips = showEffectChips,
        )
    }
}

@Composable
fun MixTuningControlsColumn(
    modifier: Modifier = Modifier,
    showAutoMixOptions: Boolean = true,
    showSliders: Boolean = true,
    showEffectChips: Boolean = true,
) {
    val settings = Settings.shared
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        val inactiveTrack =
            if (isDark) {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
            }
        Text(
            text = stringResource(Res.string.mix_and_glass_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )

        MixToggleRow(
            title = stringResource(Res.string.crossfade),
            description = stringResource(Res.string.track_transition_fade_desc),
            checked = settings.crossfadeEnabled,
            onCheckedChange = { enabled ->
                settings.crossfadeEnabled = enabled
                AutoMixStateHolder.setEnabled(enabled && settings.autoDjMixingEnabled)
            },
        )

        if (showAutoMixOptions) {
            MixToggleRow(
                title = stringResource(Res.string.automix_dj),
                description = stringResource(Res.string.automix_dj_desc),
                checked = settings.autoDjMixingEnabled,
                onCheckedChange = { enabled ->
                    settings.autoDjMixingEnabled = enabled
                    if (enabled && !settings.crossfadeEnabled) {
                        settings.crossfadeEnabled = true
                    }
                    AutoMixStateHolder.setEnabled(settings.crossfadeEnabled && enabled)
                },
            )

            MixToggleRow(
                title = stringResource(Res.string.automix_creative_fx),
                description = stringResource(Res.string.automix_creative_fx_desc),
                checked = settings.creativeTransitionsEnabled,
                onCheckedChange = { enabled ->
                    settings.creativeTransitionsEnabled = enabled
                    if (enabled) {
                        if (!settings.crossfadeEnabled) settings.crossfadeEnabled = true
                        if (!settings.autoDjMixingEnabled) settings.autoDjMixingEnabled = true
                        AutoMixStateHolder.setEnabled(true)
                    }
                },
            )
        }

        if (showSliders) {
            if (settings.crossfadeEnabled) {
                val secondsCount = settings.crossfadeDuration.roundToInt().coerceIn(1, 15)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.crossfade_duration),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = pluralStringResource(Res.plurals.seconds, secondsCount, secondsCount),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = settings.crossfadeDuration.coerceIn(1f, 15f),
                        onValueChange = { settings.crossfadeDuration = it.roundToInt().coerceIn(1, 15).toFloat() },
                        valueRange = 1f..15f,
                        steps = 13,
                        colors =
                            SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = inactiveTrack,
                            ),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.liquid_glass_blur),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = settings.liquidGlassBlur.roundToInt().toString(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = settings.liquidGlassBlur.coerceIn(0f, 80f),
                    onValueChange = { settings.liquidGlassBlur = it.roundToInt().coerceIn(0, 80).toFloat() },
                    valueRange = 0f..80f,
                    steps = 79,
                    colors =
                        SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = inactiveTrack,
                        ),
                )
            }
        }

        MixToggleRow(
            title = stringResource(Res.string.force_120hz),
            description = stringResource(Res.string.force_120hz_desc),
            checked = settings.force120Hz,
            onCheckedChange = { settings.force120Hz = it },
        )

        MixToggleRow(
            title = stringResource(Res.string.flac_lossless_streaming),
            description = stringResource(Res.string.flac_lossless_streaming_desc),
            checked = settings.flacLosslessStreaming,
            onCheckedChange = { enabled ->
                settings.flacLosslessStreaming = enabled
            },
        )

        MixToggleRow(
            title = stringResource(Res.string.tidal_streaming_toggle),
            description = stringResource(Res.string.tidal_streaming_toggle_desc),
            checked = settings.tidalStreamingEnabled,
            onCheckedChange = { enabled ->
                settings.tidalStreamingEnabled = enabled
            },
        )

        if (showAutoMixOptions && showEffectChips && settings.creativeTransitionsEnabled) {
            val reverbStyles =
                listOf(
                    "AUTO" to stringResource(Res.string.automix_style_auto),
                    "ROOM" to stringResource(Res.string.automix_reverb_room),
                    "PLATE" to stringResource(Res.string.automix_reverb_plate),
                    "HALL" to stringResource(Res.string.automix_reverb_hall),
                )
            Text(
                text = stringResource(Res.string.automix_reverb_style),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val chipColors =
                FilterChipDefaults.filterChipColors(
                    containerColor = if (isDark) Color(0xFF282830) else MaterialTheme.colorScheme.surfaceContainer,
                    labelColor = MaterialTheme.colorScheme.onSurface,
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                reverbStyles.forEach { (id, label) ->
                    FilterChip(
                        selected = settings.djReverbType == id,
                        onClick = { settings.djReverbType = id },
                        label = { Text(label) },
                        colors = chipColors,
                    )
                }
            }

            val delayStyles =
                listOf(
                    "AUTO" to stringResource(Res.string.automix_style_auto),
                    "STEREO" to stringResource(Res.string.automix_delay_stereo),
                    "PING_PONG" to stringResource(Res.string.automix_delay_pingpong),
                    "TAPE" to stringResource(Res.string.automix_delay_tape),
                    "FILTERED" to stringResource(Res.string.automix_delay_filtered),
                    "SLAPBACK" to stringResource(Res.string.automix_delay_slapback),
                )
            Text(
                text = stringResource(Res.string.automix_delay_style),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                delayStyles.forEach { (id, label) ->
                    FilterChip(
                        selected = settings.djDelayType == id,
                        onClick = { settings.djDelayType = id },
                        label = { Text(label) },
                        colors = chipColors,
                    )
                }
            }
        }
    }
}

@Composable
private fun MixToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { onCheckedChange(!checked) }
                .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ExpressiveSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
