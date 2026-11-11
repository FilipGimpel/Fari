package com.gimpel.fari.feature.library.presentation

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gimpel.fari.core.domain.model.DeckSummary
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel

private val WarmBackground = Color(0xFFFAF8F5)
private val Forest = Color(0xFF1B4332)
private val MutedText = Color(0xFF5B655F)
private val Outline = Color(0xFFE2DED9)

@Composable
fun LibraryRoute(onImport: () -> Unit) {
    val viewModel: LibraryViewModel = koinViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LibraryScreen(state = state, onImport = onImport, onAction = viewModel::onAction)
}

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onImport: () -> Unit,
    onAction: (LibraryAction) -> Unit,
) {
    when {
        state.isLoading -> LoadingLibrary()
        state.errorMessage != null -> LibraryError(state.errorMessage, onRetry = { onAction(LibraryAction.Retry) })
        state.decks.isEmpty() -> EmptyStateScreen(onImportClick = onImport)
        else -> ImportedLibraryScreen(state.decks, onImport)
    }
}

@Composable
private fun LoadingLibrary() {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CircularProgressIndicator(color = Forest)
    }
}

@Composable
private fun LibraryError(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Library problem", color = Forest, fontWeight = FontWeight.Bold)
        Text(message, color = MutedText, modifier = Modifier.padding(vertical = 12.dp))
        Button(onClick = onRetry, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = Forest)) {
            Text("Try again")
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ImportedLibraryScreen(decks: List<DeckSummary>, onImportMore: () -> Unit) {
    Scaffold(
        containerColor = WarmBackground,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Fari", color = Forest, fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WarmBackground),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Your library", color = Forest, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            decks.forEach { deck ->
                Card(
                    modifier = Modifier.fillMaxWidth().border(1.dp, Outline, RoundedCornerShape(16.dp)),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                ) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(deck.name, color = Forest, fontWeight = FontWeight.SemiBold)
                            Text("${deck.cardCount} cards", color = MutedText, fontSize = 13.sp)
                        }
                        Icon(Icons.Outlined.Check, contentDescription = "Imported", tint = Forest)
                    }
                }
            }
            Button(
                onClick = onImportMore,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Forest),
            ) { Text("Import another file") }
            Spacer(Modifier.padding(bottom = 12.dp))
        }
    }
}
