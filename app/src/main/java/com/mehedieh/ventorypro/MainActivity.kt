package com.mehedieh.ventorypro

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mehedieh.ventorypro.data.prefs.ThemeMode
import com.mehedieh.ventorypro.ui.LocalSnackbar
import com.mehedieh.ventorypro.ui.MainViewModel
import com.mehedieh.ventorypro.ui.components.LocalAppSettings
import com.mehedieh.ventorypro.ui.components.LocalImagesDir
import com.mehedieh.ventorypro.ui.navigation.AppNav
import com.mehedieh.ventorypro.ui.navigation.Routes
import com.mehedieh.ventorypro.ui.screens.onboarding.OnboardingScreen
import com.mehedieh.ventorypro.ui.theme.V
import com.mehedieh.ventorypro.ui.theme.VentoryTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val main: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent {
            val settings by main.settings.collectAsStateWithLifecycle()
            val s = settings
            val dark = when (s?.themeMode) { ThemeMode.DARK -> true; ThemeMode.LIGHT -> false; else -> isSystemInDarkTheme() }
            VentoryTheme(dark = dark) {
                val snackbar = remember { SnackbarHostState() }
                Box(Modifier.fillMaxSize().background(V.colors.bg)) {
                    if (s != null) CompositionLocalProvider(
                        LocalAppSettings provides s,
                        LocalImagesDir provides main.images.dir,
                        LocalSnackbar provides snackbar,
                    ) {
                        if (!s.onboarded) OnboardingScreen() else AppNav(main)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val data = intent?.data
        if (data?.scheme == "ventorypro" && data.host == "activate") {
            data.getQueryParameter("license")?.takeIf { it.isNotBlank() }?.let { main.pendingLicense.value = it }
        }
        intent?.getStringExtra("open")?.let { open ->
            main.pendingRoute.value = when {
                open.startsWith("ventorypro://product/") -> open.substringAfterLast('/').toLongOrNull()?.let { Routes.product(it) }
                open == "attention" -> Routes.ATTENTION
                else -> null
            }
            intent.removeExtra("open")
        }
    }
}
