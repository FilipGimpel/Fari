package com.gimpel.fari.feature.library.presentation

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.gimpel.fari.core.designsystem.FariColors
import com.gimpel.fari.core.designsystem.FariDimensions
import com.gimpel.fari.core.designsystem.FariTheme

/** Empty library screen shown before the user imports their first deck. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun EmptyStateScreen(
    onAccountClick: () -> Unit = {},
    onHelpClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onImportClick: () -> Unit = {},
    scannerAvailable: Boolean = false,
    onScan: () -> Unit = {},
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            if (scannerAvailable) {
                FloatingActionButton(
                    onClick = onScan,
                    modifier = Modifier.navigationBarsPadding(),
                ) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = "Scan a page")
                }
            }
        },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text("Fari", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
                },
                actions = {
                    IconButton(onClick = onAccountClick) {
                        Icon(Icons.Outlined.AccountCircle, contentDescription = "Account", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = FariDimensions.hairline) {
                NavigationBarItem(
                    selected = true,
                    onClick = {},
                    icon = { Icon(Icons.Outlined.FolderCopy, contentDescription = null) },
                    label = { Text("Library") },
                    colors = navColors(),
                )
                NavigationBarItem(
                    selected = false,
                    onClick = {},
                    enabled = false,
                    icon = { Icon(Icons.Outlined.Headphones, contentDescription = null) },
                    label = { Text("Practice") },
                    colors = navColors(),
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onSettingsClick,
                    icon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                    label = { Text("Settings") },
                    colors = navColors(),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FariDimensions.space20, vertical = FariDimensions.space12),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FariDimensions.space16),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                elevation = CardDefaults.cardElevation(defaultElevation = FariDimensions.cardElevation),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(FariDimensions.space20),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AudioHeroGraphic(Modifier.size(width = FariDimensions.heroGraphicWidth, height = FariDimensions.heroGraphicHeight))
                    Spacer(Modifier.height(FariDimensions.space10))
                    Text(
                        "Bring your cards to life",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.headlineLarge,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(FariDimensions.space8))
                    Text(
                        "Import your Anki sentences and listen to them anywhere.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(FariDimensions.space20))
                    Button(
                        onClick = onImportClick,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(FariDimensions.iconSmall))
                        Spacer(Modifier.width(FariDimensions.space9))
                        Text("Import from file", style = MaterialTheme.typography.labelLarge)
                    }
                    TextButton(onClick = onHelpClick) {
                        Text("How do I export from Anki? →", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge)
                    }
                    Text(
                        "Supports Anki text exports (.txt). Deck packages (.apkg) coming soon.",
                        color = FariColors.subtleText,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(FariDimensions.space12), modifier = Modifier.fillMaxWidth()) {
                FeatureCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Headphones,
                    title = "Eyes-Free Mode",
                    subtitle = "Audio prompts play automatically on your walks.",
                    iconBackground = FariColors.featureGreenContainer,
                )
                FeatureCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Equalizer,
                    title = "Spaced Recall",
                    subtitle = "Tap earbud stems or screen to rate retention.",
                    iconBackground = FariColors.featureWarmContainer,
                )
            }
        }
    }
}

@Composable
private fun FeatureCard(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    iconBackground: Color,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = FariDimensions.cardElevation),
    ) {
        Column(Modifier.fillMaxWidth().padding(FariDimensions.space14), verticalArrangement = Arrangement.spacedBy(FariDimensions.space9)) {
            Box(
                modifier = Modifier.size(FariDimensions.cardIcon).clip(CircleShape).background(iconBackground),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(FariDimensions.iconMedium))
            }
            Text(title, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun navColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.primary,
    selectedTextColor = MaterialTheme.colorScheme.primary,
    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    disabledIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
    disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
)

@Composable
private fun AudioHeroGraphic(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(FariDimensions.heroCircle)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Headphones,
                contentDescription = "Headphones",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(FariDimensions.iconHero),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = FariDimensions.heroBadgeOffsetX, y = FariDimensions.heroBadgeOffsetY)
                .size(FariDimensions.heroBadge)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Mic,
                contentDescription = "Microphone",
                tint = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier.size(FariDimensions.iconLarge),
            )
        }
    }
}

@Preview(showBackground = true, name = "Empty library")
@Composable
private fun EmptyStateScreenPreview() {
    FariTheme(darkTheme = false) { EmptyStateScreen() }
}

@Preview(showBackground = true, name = "Empty library · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EmptyStateScreenDarkPreview() {
    FariTheme(darkTheme = true) { EmptyStateScreen() }
}

