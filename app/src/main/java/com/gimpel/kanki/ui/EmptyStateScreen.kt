package com.gimpel.kanki.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview

private val WarmBackground = Color(0xFFFAF8F5)
private val Forest = Color(0xFF1B4332)
private val Terracotta = Color(0xFFC85A32)
private val MutedText = Color(0xFF5B655F)

/** Empty library screen shown before the user imports their first deck. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun EmptyStateScreen(
    onAccountClick: () -> Unit = {},
    onHelpClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onImportSelected: (android.net.Uri) -> Unit = {},
) {
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        result.data?.data?.let(onImportSelected)
    }

    Scaffold(
        containerColor = WarmBackground,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text("Parlo", color = Forest, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                },
                actions = {
                    IconButton(onClick = onAccountClick) {
                        Icon(Icons.Outlined.AccountCircle, contentDescription = "Account", tint = Forest)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = WarmBackground),
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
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
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AudioHeroGraphic(Modifier.size(width = 176.dp, height = 132.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Bring your cards to life",
                        color = Forest,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        lineHeight = 30.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Import your Anki sentences and listen to them anywhere.",
                        color = MutedText,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 22.sp,
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = {
                            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "*/*"
                                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/plain", "application/octet-stream"))
                            }
                            filePicker.launch(intent)
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Forest, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(9.dp))
                        Text("Import from file", fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = onHelpClick) {
                        Text("How do I export from Anki? →", color = Terracotta, fontWeight = FontWeight.Medium)
                    }
                    Text(
                        "Supports Anki text exports (.txt). Deck packages (.apkg) coming soon.",
                        color = Color(0xFF8A948D),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                FeatureCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Headphones,
                    title = "Eyes-Free Mode",
                    subtitle = "Audio prompts play automatically on your walks.",
                    iconBackground = Color(0xFFE8F5E9),
                )
                FeatureCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Equalizer,
                    title = "Spaced Recall",
                    subtitle = "Tap earbud stems or screen to rate retention.",
                    iconBackground = Color(0xFFFBE9E7),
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
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(
                modifier = Modifier.size(38.dp).clip(CircleShape).background(iconBackground),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = Forest, modifier = Modifier.size(21.dp))
            }
            Text(title, color = Forest, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, color = MutedText, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun navColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = Forest,
    selectedTextColor = Forest,
    indicatorColor = Color(0xFFE8F0EB),
    unselectedIconColor = MutedText,
    unselectedTextColor = MutedText,
    disabledIconColor = MutedText.copy(alpha = 0.38f),
    disabledTextColor = MutedText.copy(alpha = 0.38f),
)

@Composable
private fun AudioHeroGraphic(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(112.dp)
                .clip(CircleShape)
                .background(Color(0xFFE8F0EB)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Headphones,
                contentDescription = "Headphones",
                tint = Forest,
                modifier = Modifier.size(72.dp),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (-23).dp, y = (-8).dp)
                .size(52.dp)
                .clip(CircleShape)
                .background(Terracotta),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Mic,
                contentDescription = "Microphone",
                tint = Color.White,
                modifier = Modifier.size(29.dp),
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFFAF8F5, name = "Empty library")
@Composable
private fun EmptyStateScreenPreview() {
    MaterialTheme {
        EmptyStateScreen()
    }
}
