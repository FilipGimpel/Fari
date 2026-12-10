package com.gimpel.fari.feature.deckimport.presentation

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gimpel.fari.core.designsystem.FariColors
import com.gimpel.fari.core.designsystem.FariDimensions
import com.gimpel.fari.core.designsystem.FariTheme
import com.gimpel.fari.core.domain.model.DeckImportSelection
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportNote
import com.gimpel.fari.feature.deckimport.domain.AvailableLanguage
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun DeckImportRoute(onNavigateBack: () -> Unit, onImportCompleted: () -> Unit) {
    val viewModel: ImportViewModel = koinViewModel()
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            viewModel.onAction(ImportAction.PickerCancelled)
        } else {
            viewModel.onAction(ImportAction.FileSelected(uri.toString()))
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                ImportEffect.OpenFilePicker -> documentPicker.launch(arrayOf("text/plain", "application/octet-stream"))
                ImportEffect.NavigateBack -> onNavigateBack()
                ImportEffect.ImportCompleted -> onImportCompleted()
            }
        }
    }
    LaunchedEffect(viewModel) { viewModel.onScreenStarted() }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DeckImportScreen(state = state, onAction = viewModel::onAction)
}

@Composable
fun DeckImportScreen(
    state: ImportUiState,
    onAction: (ImportAction) -> Unit,
) {
    val filteredCount = state.selectedCount
    val skippedCount = state.skippedCount

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Decks & Rules", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = { onAction(ImportAction.RequestCancel) }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Cancel import", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding()
                    .padding(horizontal = FariDimensions.space16, vertical = FariDimensions.space12),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(FariDimensions.space12)
            ) {
                Button(
                    onClick = { onAction(ImportAction.ConfirmImport) },
                    enabled = filteredCount > 0 && !state.isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(FariDimensions.importButtonHeight),
                    shape = CircleShape,
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(Modifier.size(FariDimensions.iconSmall), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = FariDimensions.space2)
                    } else {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(FariDimensions.iconSmall))
                        Spacer(Modifier.width(FariDimensions.space8))
                        Text("Import $filteredCount filtered sentences", style = MaterialTheme.typography.labelLarge)
                        if (skippedCount > 0) {
                            Spacer(Modifier.width(FariDimensions.space8))
                            Text(
                                "$skippedCount skipped",
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = .18f))
                                    .padding(
                                        horizontal = FariDimensions.space9,
                                        vertical = FariDimensions.space5
                                    ), style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
                TextButton(
                    enabled = !state.isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(FariDimensions.importButtonHeight),
                    onClick = { onAction(ImportAction.RequestCancel) },
                ) { Text("Cancel and pick another file", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium) }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FariDimensions.space16, vertical = FariDimensions.space12),
            verticalArrangement = Arrangement.spacedBy(FariDimensions.space10),
        ) {
            Row(Modifier
                .fillMaxWidth()
                .padding(horizontal = FariDimensions.space2, vertical = FariDimensions.space2), verticalAlignment = Alignment.CenterVertically) {
                Text("${state.enabledDeckCount} of ${state.decks.size} decks selected", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { }, modifier = Modifier.height(FariDimensions.compactButtonHeight)) {
                    Spacer(Modifier.width(FariDimensions.space4))
                    Text("Select all", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                }
            }
            state.decks.forEach { selection ->
                DeckChoiceCard(
                    selection = selection,
                    availableLanguages = state.availableLanguages,
                    onEnabledChange = { enabled -> onAction(ImportAction.SetDeckEnabled(selection.deck.name, enabled)) },
                    onCustomize = { onAction(ImportAction.EditTagRules(selection.deck.name)) },
                    onLanguageClick = { side -> onAction(ImportAction.EditLanguage(selection.deck.name, side)) },
                )
            }
        }
    }

    state.editingTagRulesFor?.let { deckName ->
        val selection = state.decks.firstOrNull { it.deck.name == deckName }
        if (selection != null) {
            TagSelectionSheet(
                selection = selection,
                onTagExcluded = { tag, excluded -> onAction(ImportAction.SetTagExcluded(deckName, tag, excluded)) },
                onDismiss = { onAction(ImportAction.EditTagRules(null)) },
            )
        }
    }

    state.editingLanguageFor?.let { target ->
        val selection = state.decks.firstOrNull { it.deck.name == target.deckName }
        if (selection != null) {
            val selectedLanguageCode = when (target.side) {
                LanguageSide.FRONT -> selection.frontLanguageCode
                LanguageSide.BACK -> selection.backLanguageCode
            }
            LanguageSelectionSheet(
                deckName = target.deckName,
                side = target.side,
                selectedLanguageCode = selectedLanguageCode,
                availableLanguages = state.availableLanguages,
                onSelect = { languageCode -> onAction(ImportAction.SetDeckLanguage(target.deckName, target.side, languageCode)) },
                onDismiss = { onAction(ImportAction.DismissLanguageSheet) },
            )
        }
    }

    if (state.showCancelConfirmation) {
        AlertDialog(
            onDismissRequest = { onAction(ImportAction.DismissCancel) },
            title = { Text("Cancel this import?", color = MaterialTheme.colorScheme.primary) },
            text = { Text("Your deck choices will be discarded. Nothing has been saved yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = { onAction(ImportAction.ConfirmCancel) }) {
                    Text("Pick another file", color = MaterialTheme.colorScheme.secondary)
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(ImportAction.DismissCancel) }) { Text("Keep importing", color = MaterialTheme.colorScheme.primary) }
            },
        )
    }

    state.errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { onAction(ImportAction.DismissError) },
            title = { Text("Import problem", color = MaterialTheme.colorScheme.primary) },
            text = { Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = { TextButton(onClick = { onAction(ImportAction.DismissError) }) { Text("OK", color = MaterialTheme.colorScheme.primary) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagSelectionSheet(
    selection: DeckImportSelection,
    onTagExcluded: (tag: String, excluded: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = FariDimensions.space16)
                .padding(bottom = FariDimensions.space16),
            verticalArrangement = Arrangement.spacedBy(FariDimensions.space12),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Tags in ${selection.deck.name}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
                    Text("Tap a tag to include or exclude its cards.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                TextButton(onClick = onDismiss) { Text("Done", color = MaterialTheme.colorScheme.primary) }
            }
            if (selection.deck.tagCounts.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(FariDimensions.space8)) {
                    TextButton(
                        onClick = { selection.deck.tagCounts.keys.forEach { tag -> onTagExcluded(tag, false) } },
                        enabled = selection.deck.tagCounts.keys.any { it in selection.excludedTags },
                    ) { Text("Select all") }
                    TextButton(
                        onClick = { selection.deck.tagCounts.keys.forEach { tag -> onTagExcluded(tag, true) } },
                        enabled = selection.deck.tagCounts.keys.any { it !in selection.excludedTags },
                    ) { Text("Deselect all") }
                }
            }
            if (selection.deck.tagCounts.isEmpty()) {
                Text("This deck has no tags.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = FariDimensions.space16))
            } else {
                Column(Modifier
                    .fillMaxWidth()
                    .heightIn(max = FariDimensions.tagSheetMaxHeight)
                    .verticalScroll(rememberScrollState())) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(FariDimensions.space8),
                        verticalArrangement = Arrangement.spacedBy(FariDimensions.space8),
                    ) {
                        selection.deck.tagCounts.forEach { (tag, count) ->
                            val selected = tag !in selection.excludedTags
                            FilterChip(
                                selected = selected,
                                onClick = { onTagExcluded(tag, selected) },
                                label = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FariDimensions.space8)) {
                                        Text("#$tag")
                                        Text("· $count", color = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = .72f) else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                                leadingIcon = {
                                    Text(if (selected) "✓" else "+", style = MaterialTheme.typography.titleSmall)
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    labelColor = MaterialTheme.colorScheme.onSurface,
                                    iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguageSelectionSheet(
    deckName: String,
    side: LanguageSide,
    selectedLanguageCode: String?,
    availableLanguages: List<AvailableLanguage>,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = FariDimensions.space16)
                .padding(bottom = FariDimensions.space16),
            verticalArrangement = Arrangement.spacedBy(FariDimensions.space8),
        ) {
            Text("${side.name.lowercase().replaceFirstChar(Char::uppercase)} language", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
            Text(deckName, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Column(Modifier
                .fillMaxWidth()
                .heightIn(max = FariDimensions.tagSheetMaxHeight)
                .verticalScroll(rememberScrollState())) {
                FilterChip(
                    selected = selectedLanguageCode == null,
                    onClick = { onSelect(null) },
                    label = { Text("Auto-detect") },
                    leadingIcon = { if (selectedLanguageCode == null) Text("✓") else Text("✦") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
                availableLanguages.forEach { language ->
                    val selected = selectedLanguageCode == language.code
                    FilterChip(
                        selected = selected,
                        onClick = { onSelect(language.code) },
                        label = { Text("${language.flag}  ${language.name}") },
                        leadingIcon = { if (selected) Text("✓") else Spacer(Modifier.size(FariDimensions.iconSmall)) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    )
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text("Done", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun DeckChoiceCard(
    selection: DeckImportSelection,
    availableLanguages: List<AvailableLanguage>,
    onEnabledChange: (Boolean) -> Unit,
    onCustomize: () -> Unit,
    onLanguageClick: (LanguageSide) -> Unit,
) {
    val deck = selection.deck
    val enabled = selection.enabled
    val importedCount = selection.selectedNotes.size
    val frontLanguage = selection.frontLanguageCode
        ?.let { code -> availableLanguages.firstOrNull { it.code == code } }
    val backLanguage = selection.backLanguageCode
        ?.let { code -> availableLanguages.firstOrNull { it.code == code } }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else .55f)
            .border(
                FariDimensions.borderWidth,
                MaterialTheme.colorScheme.outline,
                MaterialTheme.shapes.small
            ),
        shape = MaterialTheme.shapes.small,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = FariDimensions.cardElevation),
    ) {
        Column(Modifier.padding(horizontal = FariDimensions.space10, vertical = FariDimensions.space7)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = enabled, onCheckedChange = onEnabledChange)
                Text(
                    deck.name,
                    modifier = Modifier.weight(1f),
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    if (enabled && importedCount != deck.notes.size) "$importedCount of ${deck.notes.size} cards" else  "${deck.notes.size} cards",
                    modifier = Modifier.padding(horizontal = FariDimensions.space10, vertical = FariDimensions.space5),
                    color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            if (enabled) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = FariDimensions.space8),
                    verticalArrangement = Arrangement.spacedBy(FariDimensions.space8),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(
                                FariDimensions.borderWidth,
                                MaterialTheme.colorScheme.outline,
                                MaterialTheme.shapes.small
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LanguageChoice("Front", frontLanguage, Modifier.weight(1f)) { onLanguageClick(LanguageSide.FRONT) }
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(FariDimensions.iconSmall),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LanguageChoice("Back", backLanguage, Modifier.weight(1f)) { onLanguageClick(LanguageSide.BACK) }
                    }
                    if (selection.excludedTags.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .padding(
                                    horizontal = FariDimensions.space10,
                                    vertical = FariDimensions.space6
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Outlined.Check,
                                contentDescription = null,
                                modifier = Modifier.size(FariDimensions.iconSmall),
                                tint = FariColors.positiveContainer,
                            )
                            Spacer(Modifier.width(FariDimensions.space8))
                            Text("All tags included", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
                            TextButton(onClick = onCustomize, modifier = Modifier.height(FariDimensions.compactButtonHeight)) {
                                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(FariDimensions.iconSmall))
                                Spacer(Modifier.width(FariDimensions.space4))
                                Text("Edit", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .padding(FariDimensions.space10),
                            verticalArrangement = Arrangement.spacedBy(FariDimensions.space6),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Outlined.FilterAltOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(FariDimensions.iconSmall),
                                    tint = FariColors.filteredTagContent,
                                )
                                Spacer(Modifier.width(FariDimensions.space8))
                                Text("${selection.excludedTags.size} tags filtered out", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
                                TextButton(onClick = onCustomize, modifier = Modifier.height(FariDimensions.compactButtonHeight)) {
                                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(FariDimensions.iconSmall))
                                    Spacer(Modifier.width(FariDimensions.space4))
                                    Text("Edit", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(FariDimensions.space6),
                            ) {
                                selection.excludedTags.sorted().forEach { tag -> TagPill(tag) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageChoice(
    sideLabel: String,
    language: AvailableLanguage?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = FariDimensions.space8),
        horizontalArrangement = Arrangement.spacedBy(
            FariDimensions.space4,
            Alignment.CenterHorizontally,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(sideLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        Text(language?.flag ?: "🌐", style = MaterialTheme.typography.labelLarge)
        Text(language?.code?.uppercase() ?: "AUTO", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
        Icon(
            Icons.Outlined.KeyboardArrowDown,
            contentDescription = null,
            modifier = Modifier.size(FariDimensions.space16),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TagPill(tag: String) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(FariColors.filteredTagContainer)
            .padding(horizontal = FariDimensions.space8, vertical = FariDimensions.space3),
        horizontalArrangement = Arrangement.spacedBy(FariDimensions.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {

        Text(
            "#$tag",
            color = FariColors.filteredTagContent,
            textDecoration = TextDecoration.LineThrough,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Preview(showBackground = true, name = "Deck import")
@Composable
private fun DeckImportScreenPreview() {
    DeckImportPreviewContent(ImportUiState(decks = previewImportSelections()), darkTheme = false)
}

@Preview(showBackground = true, name = "Deck import · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DeckImportScreenDarkPreview() {
    DeckImportPreviewContent(ImportUiState(decks = previewImportSelections()), darkTheme = true)
}

@Preview(showBackground = true, name = "Import · Cancel confirmation")
@Composable
private fun ImportCancelConfirmationPreview() {
    DeckImportPreviewContent(
        ImportUiState(decks = previewImportSelections(), showCancelConfirmation = true),
        darkTheme = false,
    )
}

@Preview(showBackground = true, name = "Import · Tag rules")
@Composable
private fun ImportTagRulesPreview() {
    DeckImportPreviewContent(
        ImportUiState(decks = previewImportSelections(), editingTagRulesFor = "Italian - Everyday phrases"),
        darkTheme = false,
    )
}

@Preview(showBackground = true, name = "Import · Error dialog · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ImportErrorDialogPreview() {
    DeckImportPreviewContent(
        ImportUiState(decks = previewImportSelections(), errorMessage = "The selected file could not be read."),
        darkTheme = true,
    )
}

@Composable
private fun DeckImportPreviewContent(state: ImportUiState, darkTheme: Boolean) {
    FariTheme(darkTheme = darkTheme) {
        DeckImportScreen(state = state, onAction = {})
    }
}

private fun previewImportSelections(): List<DeckImportSelection> {
    val italianNotes = listOf(
        ImportNote(listOf("Buongiorno", "Good morning"), setOf("greetings", "beginner"), "Basic", "1"),
        ImportNote(listOf("Come stai?", "How are you?"), setOf("greetings", "conversation"), "Basic", "2"),
        ImportNote(listOf("Vorrei un caffè.", "I would like a coffee."), setOf("travel", "beginner"), "Basic", "3"),
        ImportNote(listOf("Dov'è la stazione?", "Where is the station?"), setOf("travel"), "Basic", "4"),
    )
    return listOf(
        DeckImportSelection(
            deck = ImportDeck("Italian — Everyday phrases", italianNotes),
            excludedTags = setOf("travel"),
        ),
        DeckImportSelection(
            deck = ImportDeck(
                "Italian - Food & cafés",
                listOf(
                    ImportNote(listOf("Il conto, per favore.", "The bill, please."), setOf("restaurant", "beginner"), "Basic", "5"),
                    ImportNote(listOf("senza zucchero", "without sugar"), setOf("restaurant", "advanced"), "Basic", "6"),
                    ImportNote(listOf("un tavolo per due", "a table for two"), setOf("restaurant", "travel"), "Basic", "7"),
                ),
            ),
        ),
        DeckImportSelection(
            deck = ImportDeck(
                "Italian - Verb forms",
                listOf(
                    ImportNote(listOf("andare", "to go"), setOf("verbs", "advanced"), "Basic", "8"),
                    ImportNote(listOf("sono andato", "I went"), setOf("verbs", "past tense"), "Basic", "9"),
                ),
            ),
            enabled = false,
        ),
    )
}
