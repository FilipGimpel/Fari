package com.gimpel.fari.feature.deckimport.presentation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gimpel.fari.core.domain.model.DeckImportSelection
import com.gimpel.fari.core.domain.model.ImportDeck
import com.gimpel.fari.core.domain.model.ImportNote
import org.koin.compose.viewmodel.koinViewModel

private val WarmBackground = Color(0xFFFAF8F5)
private val Forest = Color(0xFF1B4332)
private val Terracotta = Color(0xFFC85A32)
private val MutedText = Color(0xFF5B655F)
private val Outline = Color(0xFFE2DED9)

@Composable
fun DeckImportRoute(onNavigateBack: () -> Unit) {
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
            }
        }
    }
    LaunchedEffect(viewModel) { viewModel.onScreenStarted() }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DeckImportScreen(state = state, onAction = viewModel::onAction)
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun DeckImportScreen(
    state: ImportUiState,
    onAction: (ImportAction) -> Unit,
) {
    val filteredCount = state.selectedCount
    val skippedCount = state.skippedCount

    Scaffold(
        containerColor = WarmBackground,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Decks & Rules", color = Forest, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { onAction(ImportAction.RequestCancel) }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Cancel import", tint = Forest)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WarmBackground),
            )
        },
        bottomBar = {
            Column(
                Modifier.fillMaxWidth()
                    .background(WarmBackground)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { onAction(ImportAction.ConfirmImport) },
                    enabled = filteredCount > 0 && !state.isSaving,
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Forest, contentColor = Color.White),
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import $filteredCount filtered sentences", fontWeight = FontWeight.SemiBold)
                        if (skippedCount > 0) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "$skippedCount skipped",
                                modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = .18f)).padding(horizontal = 9.dp, vertical = 5.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                TextButton(
                    enabled = !state.isSaving,
                    modifier = Modifier.fillMaxWidth().height(58.dp).padding(),
                    onClick = { onAction(ImportAction.RequestCancel) },
                ) { Text("Cancel and pick another file", color = MutedText, fontSize = 13.sp) }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${state.decks.size} decks", color = Forest, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("${state.enabledDeckCount} of ${state.decks.size} enabled", color = MutedText, fontSize = 13.sp)
            }
            state.decks.forEach { selection ->
                DeckChoiceCard(
                    selection = selection,
                    onEnabledChange = { enabled -> onAction(ImportAction.SetDeckEnabled(selection.deck.name, enabled)) },
                    onCustomize = { onAction(ImportAction.EditTagRules(selection.deck.name)) },
                )
            }
        }
    }

    state.editingTagRulesFor?.let { deckName ->
        val selection = state.decks.firstOrNull { it.deck.name == deckName }
        if (selection != null) {
            TagRulesDialog(
                selection = selection,
                onTagExcluded = { tag, excluded -> onAction(ImportAction.SetTagExcluded(deckName, tag, excluded)) },
                onDismiss = { onAction(ImportAction.EditTagRules(null)) },
            )
        }
    }

    if (state.showCancelConfirmation) {
        AlertDialog(
            onDismissRequest = { onAction(ImportAction.DismissCancel) },
            title = { Text("Cancel this import?", color = Forest) },
            text = { Text("Your deck choices will be discarded. Nothing has been saved yet.", color = MutedText) },
            confirmButton = {
                TextButton(onClick = { onAction(ImportAction.ConfirmCancel) }) {
                    Text("Pick another file", color = Terracotta)
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(ImportAction.DismissCancel) }) { Text("Keep importing", color = Forest) }
            },
        )
    }

    state.errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { onAction(ImportAction.DismissError) },
            title = { Text("Import problem", color = Forest) },
            text = { Text(message, color = MutedText) },
            confirmButton = { TextButton(onClick = { onAction(ImportAction.DismissError) }) { Text("OK", color = Forest) } },
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFFAF8F5, name = "Deck import")
@Composable
private fun DeckImportScreenPreview() {
    val italianNotes = listOf(
        ImportNote(listOf("Buongiorno", "Good morning"), setOf("greetings", "beginner"), "Basic", "1"),
        ImportNote(listOf("Come stai?", "How are you?"), setOf("greetings", "conversation"), "Basic", "2"),
        ImportNote(listOf("Vorrei un caffè.", "I would like a coffee."), setOf("travel", "beginner"), "Basic", "3"),
        ImportNote(listOf("Dov'è la stazione?", "Where is the station?"), setOf("travel"), "Basic", "4"),
    )
    val state = ImportUiState(
        decks = listOf(
            DeckImportSelection(
                deck = ImportDeck("Italian — Everyday phrases", italianNotes),
                excludedTags = setOf("travel"),
            ),
            DeckImportSelection(
                deck = ImportDeck(
                    "Italian — Food & cafés",
                    listOf(
                        ImportNote(listOf("Il conto, per favore.", "The bill, please."), setOf("restaurant", "beginner"), "Basic", "5"),
                        ImportNote(listOf(" senza zucchero", "without sugar"), setOf("restaurant", "advanced"), "Basic", "6"),
                        ImportNote(listOf("un tavolo per due", "a table for two"), setOf("restaurant", "travel"), "Basic", "7"),
                    ),
                ),
            ),
            DeckImportSelection(
                deck = ImportDeck(
                    "Italian — Verb forms",
                    listOf(
                        ImportNote(listOf("andare", "to go"), setOf("verbs", "advanced"), "Basic", "8"),
                        ImportNote(listOf("sono andato", "I went"), setOf("verbs", "past tense"), "Basic", "9"),
                    ),
                ),
                enabled = false,
            ),
        ),
    )

    MaterialTheme {
        DeckImportScreen(state = state, onAction = {})
    }
}

@Composable
private fun TagRulesDialog(
    selection: DeckImportSelection,
    onTagExcluded: (tag: String, excluded: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tags in ${selection.deck.name}", color = Forest) },
        text = {
            if (selection.deck.tagCounts.isEmpty()) {
                Text("This deck has no tags.", color = MutedText)
            } else {
                Column(Modifier.height(300.dp).verticalScroll(rememberScrollState())) {
                    Text("Exclude notes with selected tags", color = MutedText, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    selection.deck.tagCounts.forEach { (tag, count) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = tag in selection.excludedTags,
                                onCheckedChange = { onTagExcluded(tag, it) },
                            )
                            Text("#$tag ($count)", color = MutedText)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = Forest) } },
    )
}

@Composable
private fun DeckChoiceCard(
    selection: DeckImportSelection,
    onEnabledChange: (Boolean) -> Unit,
    onCustomize: () -> Unit,
) {
    val deck = selection.deck
    val enabled = selection.enabled
    val importedCount = selection.selectedNotes.size
    Card(
        modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else .55f).border(1.dp, Outline, RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = enabled, onCheckedChange = onEnabledChange)
                Text(
                    deck.name,
                    modifier = Modifier.weight(1f),
                    color = if (enabled) Color(0xFF262D29) else MutedText,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                )
                Text(
                    if (enabled && importedCount != deck.notes.size) "$importedCount / ${deck.notes.size} cards" else if (enabled) "${deck.notes.size} cards" else "Excluded (${deck.notes.size} cards)",
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (enabled) Color(0xFFC8EEDB) else Color(0xFFF0EFEC)).padding(horizontal = 10.dp, vertical = 5.dp),
                    color = if (enabled) Forest else MutedText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (enabled) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 42.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (selection.excludedTags.isEmpty()) "All tags enabled" else "Filtered:", color = MutedText, fontSize = 11.sp)
                    Spacer(Modifier.width(6.dp))
                    selection.excludedTags.forEach { tag ->
                        TagPill("#$tag")
                        Spacer(Modifier.width(4.dp))
                    }
                    TextButton(onClick = onCustomize, modifier = Modifier.height(32.dp)) {
                        Text("Customize", color = Forest, fontSize = 11.sp, textDecoration = TextDecoration.Underline)
                    }
                }
            } else {
                Text("Deck disabled for this import session", modifier = Modifier.padding(start = 52.dp, bottom = 3.dp), color = MutedText, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun TagPill(label: String) {
    Text(
        label,
        modifier = Modifier.clip(CircleShape).background(Color(0xFFF9D8CC)).padding(horizontal = 8.dp, vertical = 3.dp),
        color = Color(0xFF8E3F25),
        textDecoration = TextDecoration.LineThrough,
        fontSize = 10.sp,
    )
}

