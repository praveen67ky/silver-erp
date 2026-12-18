package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import com.example.ui.navigation.MainAppStructure
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.SilverErpTheme
import com.example.ui.theme.computeScaledDensity
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.SilverViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val silverViewModel: SilverViewModel by viewModels()
    private val authViewModel: AuthViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by silverViewModel.themeMode.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> systemDark
            }

            var showSplash by rememberSaveable { mutableStateOf(true) }
            LaunchedEffect(Unit) {
                if (showSplash) {
                    delay(1800L)
                    showSplash = false
                }
            }

            val useDarkSystemBars = isDarkTheme || showSplash
            DisposableEffect(useDarkSystemBars) {
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkSystemBars) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (useDarkSystemBars) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            val fontScaleSetting by silverViewModel.fontScale.collectAsState()
            val uiScaleSetting by silverViewModel.uiScale.collectAsState()

            val configuration = LocalConfiguration.current
            val currentDensity = LocalDensity.current
            val scaledDensity = remember(
                configuration.screenWidthDp,
                currentDensity,
                fontScaleSetting,
                uiScaleSetting
            ) {
                computeScaledDensity(
                    screenWidthDp = configuration.screenWidthDp,
                    baseDensity = currentDensity,
                    fontScaleMultiplier = fontScaleSetting,
                    uiScaleMultiplier = uiScaleSetting
                )
            }

            SilverErpTheme(darkTheme = isDarkTheme) {
                CompositionLocalProvider(LocalDensity provides scaledDensity) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            MainAppStructure(
                                silverViewModel = silverViewModel,
                                authViewModel = authViewModel,
                                isDarkTheme = isDarkTheme
                            )

                            AnimatedVisibility(
                                visible = showSplash,
                                exit = fadeOut(animationSpec = tween(durationMillis = 450))
                            ) {
                                SplashScreenOverlay()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SplashScreenOverlay() {
    val scale = remember { Animatable(1.0f) }
    LaunchedEffect(Unit) {
        scale.animateTo(
            targetValue = 1.08f,
            animationSpec = tween(durationMillis = 1750, easing = FastOutSlowInEasing)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050100)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.kky_splash_logo),
            contentDescription = "KKY Silvers Splash Screen",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                }
        )
    }
}
