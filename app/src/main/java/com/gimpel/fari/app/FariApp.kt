package com.gimpel.fari.app

import androidx.compose.runtime.Composable
import com.gimpel.fari.core.designsystem.FariTheme
import com.gimpel.fari.core.navigation.AppNavigation

@Composable
fun FariApp() {
    FariTheme {
        AppNavigation()
    }
}
