package com.gimpel.fari.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.gimpel.fari.core.navigation.AppNavigation

@Composable
fun FariApp() {
    MaterialTheme {
        AppNavigation()
    }
}
