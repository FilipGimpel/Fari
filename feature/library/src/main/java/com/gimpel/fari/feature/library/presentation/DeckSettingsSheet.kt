package com.gimpel.fari.feature.library.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.rememberModalBottomSheetState
import com.gimpel.fari.core.designsystem.FariDimensions
import com.gimpel.fari.core.domain.model.CardOrder
import com.gimpel.fari.core.domain.model.DeckPlaybackSettings
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.RepetitionMode
import com.gimpel.fari.core.domain.model.SideOrder
import com.gimpel.fari.core.domain.model.SupportedSpeechLanguages
import kotlin.math.roundToLong

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun DeckSettingsSheet(
    deck: DeckSummary,
    onSettingsChange: (DeckPlaybackSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    var settings by remember(deck.id) { mutableStateOf(deck.settings) }
    var moreOptionsExpanded by remember(deck.id) { mutableStateOf(false) }
    LaunchedEffect(deck.settings) { settings = deck.settings }

    fun updateSettings(updated: DeckPlaybackSettings) {
        settings = updated
        onSettingsChange(updated)
    }

    val frontName = SupportedSpeechLanguages.nameOf(deck.frontLanguageCode) ?: "Front"
    val backName = SupportedSpeechLanguages.nameOf(deck.backLanguageCode) ?: "Back"
    val firstSide = if (settings.sideOrder == SideOrder.FRONT_THEN_BACK) frontName else backName
    val secondSide = if (settings.sideOrder == SideOrder.FRONT_THEN_BACK) backName else frontName

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = FariDimensions.space20)
                .padding(bottom = FariDimensions.space24),
            verticalArrangement = Arrangement.spacedBy(FariDimensions.space12),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Deck settings", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
                    Text(deck.name, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                TextButton(onClick = onDismiss) { Text("Done") }
            }

            Text("Card order", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(FariDimensions.space8)) {
                FilterChip(
                    selected = settings.cardOrder == CardOrder.SORTED,
                    onClick = { updateSettings(settings.copy(cardOrder = CardOrder.SORTED)) },
                    label = { Text("Sorted") },
                )
                FilterChip(
                    selected = settings.cardOrder == CardOrder.SHUFFLED,
                    onClick = { updateSettings(settings.copy(cardOrder = CardOrder.SHUFFLED)) },
                    label = { Text("Shuffle") },
                )
            }

            Text("Side order", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
            Column(verticalArrangement = Arrangement.spacedBy(FariDimensions.space4)) {
                FilterChip(
                    selected = settings.sideOrder == SideOrder.FRONT_THEN_BACK,
                    onClick = { updateSettings(settings.copy(sideOrder = SideOrder.FRONT_THEN_BACK)) },
                    label = { Text("$frontName → $backName") },
                )
                FilterChip(
                    selected = settings.sideOrder == SideOrder.BACK_THEN_FRONT,
                    onClick = { updateSettings(settings.copy(sideOrder = SideOrder.BACK_THEN_FRONT)) },
                    label = { Text("$backName → $frontName") },
                )
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Auto play whole deck", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
                    Text("Play each side, then move through the deck.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = settings.autoPlay,
                    onCheckedChange = { updateSettings(settings.copy(autoPlay = it)) },
                )
            }
            if (settings.autoPlay) {
                PauseSlider(
                    label = "Pause between sides",
                    valueMillis = settings.sidePauseMillis,
                    onPreview = { settings = settings.copy(sidePauseMillis = it) },
                    onCommit = { onSettingsChange(settings) },
                )
                PauseSlider(
                    label = "Pause between cards",
                    valueMillis = settings.cardPauseMillis,
                    onPreview = { settings = settings.copy(cardPauseMillis = it) },
                    onCommit = { onSettingsChange(settings) },
                )
            }

            TextButton(
                onClick = { moreOptionsExpanded = !moreOptionsExpanded },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (moreOptionsExpanded) "Fewer options" else "More options", modifier = Modifier.weight(1f))
                Icon(
                    imageVector = if (moreOptionsExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                )
            }
            if (moreOptionsExpanded) {
                Text("Filter by tag", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                if (shouldShowNoTagFilters(deck.tagCounts, settings.includedTags)) {
                    Text("This deck has no tags.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(FariDimensions.space4)) {
                        visibleTagFilters(deck.tagCounts, settings.includedTags).forEach { (tag, count) ->
                            val included = tag in settings.includedTags
                            FilterChip(
                                selected = included,
                                onClick = {
                                    val tags = if (included) settings.includedTags - tag else settings.includedTags + tag
                                    updateSettings(settings.copy(includedTags = tags))
                                },
                                label = { Text("#$tag · $count") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                        }
                    }
                }

                Text("Repeat the first side", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(FariDimensions.space4)) {
                    RepetitionMode.entries.forEach { mode ->
                        val label = when (mode) {
                            RepetitionMode.NONE -> "No repetition"
                            RepetitionMode.FIRST_SIDE_CONSECUTIVE -> "Repeat before the other side"
                            RepetitionMode.FIRST_SIDE_AFTER_OTHER -> "Repeat after the other side"
                        }
                        FilterChip(
                            selected = settings.repetitionMode == mode,
                            onClick = { updateSettings(settings.copy(repetitionMode = mode)) },
                            label = { Text(label) },
                        )
                    }
                }
                Text(
                    repetitionPreview(firstSide, secondSide, settings.repetitionMode),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun PauseSlider(
    label: String,
    valueMillis: Long,
    onPreview: (Long) -> Unit,
    onCommit: () -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            Text(formatPause(valueMillis), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = valueMillis.coerceIn(0L, 10_000L) / 1_000f,
            onValueChange = { onPreview((it * 1_000f).roundToLong().coerceIn(0L, 10_000L)) },
            onValueChangeFinished = onCommit,
            valueRange = 0f..10f,
            steps = 19,
        )
    }
}

private fun formatPause(valueMillis: Long): String =
    if (valueMillis % 1_000L == 0L) "${valueMillis / 1_000L} s" else "${valueMillis / 1_000f} s"

private fun repetitionPreview(firstSide: String, secondSide: String, mode: RepetitionMode): String = when (mode) {
    RepetitionMode.NONE -> "$firstSide → $secondSide"
    RepetitionMode.FIRST_SIDE_CONSECUTIVE -> "$firstSide → $firstSide → $secondSide"
    RepetitionMode.FIRST_SIDE_AFTER_OTHER -> "$firstSide → $secondSide → $firstSide"
}

internal fun visibleTagFilters(tagCounts: Map<String, Int>, selectedTags: Set<String>): Map<String, Int> =
    tagCounts + selectedTags.associateWith { tag -> tagCounts[tag] ?: 0 }

internal fun shouldShowNoTagFilters(tagCounts: Map<String, Int>, selectedTags: Set<String>): Boolean =
    tagCounts.isEmpty() && selectedTags.isEmpty()
