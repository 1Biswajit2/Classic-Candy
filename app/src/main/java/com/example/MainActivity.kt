package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.ui.DailyRewardsScreen
import com.example.game.ui.GameplayScreen
import com.example.game.ui.HomeScreen
import com.example.game.ui.LevelMapScreen
import com.example.game.ui.SettingsAndUpdatesScreen
import com.example.game.viewmodel.AppScreen
import com.example.game.viewmodel.ClassicCandyViewModel
import com.example.ui.theme.ClassicCandyTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ClassicCandyViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ClassicCandyTheme {
                ClassicCandyApp(viewModel = viewModel)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.onAppPause()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResume()
    }
}

@Composable
fun ClassicCandyApp(viewModel: ClassicCandyViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.toastMessage) {
        val msg = uiState.toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    if (uiState.currentScreen == AppScreen.GAMEPLAY) {
        Box(modifier = Modifier.fillMaxSize()) {
            GameplayScreen(
                uiState = uiState,
                onTileTapped = viewModel::onTileTapped,
                onTileSwiped = viewModel::onTileSwiped,
                onBoosterSelected = viewModel::selectOrTriggerBooster,
                onRequestHint = viewModel::requestHint,
                onRetryLevel = {
                    val lvl = uiState.gameplay?.level?.levelId ?: uiState.saveData.unlockedLevel
                    viewModel.startLevel(lvl)
                },
                onNextLevel = {
                    val next = ((uiState.gameplay?.level?.levelId ?: 1) + 1)
                        .coerceAtMost(uiState.allLevels.size)
                    viewModel.startLevel(next)
                },
                onBackToMap = { viewModel.navigateTo(AppScreen.LEVEL_MAP) }
            )
        }
        return
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(
                windowInsets = WindowInsets.navigationBars
            ) {
                NavigationBarItem(
                    selected = uiState.currentScreen == AppScreen.HOME,
                    onClick = { viewModel.navigateTo(AppScreen.HOME) },
                    icon = {
                        Icon(
                            imageVector = if (uiState.currentScreen == AppScreen.HOME) Icons.Filled.Home else Icons.Outlined.Home,
                            contentDescription = "Home"
                        )
                    },
                    label = { Text("Home") },
                    modifier = Modifier.testTag("nav_home")
                )
                NavigationBarItem(
                    selected = uiState.currentScreen == AppScreen.LEVEL_MAP,
                    onClick = { viewModel.navigateTo(AppScreen.LEVEL_MAP) },
                    icon = {
                        Icon(
                            imageVector = if (uiState.currentScreen == AppScreen.LEVEL_MAP) Icons.Filled.Map else Icons.Outlined.Map,
                            contentDescription = "500 Levels"
                        )
                    },
                    label = { Text("Levels") },
                    modifier = Modifier.testTag("nav_map")
                )
                NavigationBarItem(
                    selected = uiState.currentScreen == AppScreen.DAILY_REWARDS,
                    onClick = { viewModel.navigateTo(AppScreen.DAILY_REWARDS) },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (uiState.canClaimDailyReward) {
                                    Badge()
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (uiState.currentScreen == AppScreen.DAILY_REWARDS) Icons.Filled.CardGiftcard else Icons.Outlined.CardGiftcard,
                                contentDescription = "Daily Rewards"
                            )
                        }
                    },
                    label = { Text("Rewards") },
                    modifier = Modifier.testTag("nav_rewards")
                )
                NavigationBarItem(
                    selected = uiState.currentScreen == AppScreen.SETTINGS,
                    onClick = { viewModel.navigateTo(AppScreen.SETTINGS) },
                    icon = {
                        Icon(
                            imageVector = if (uiState.currentScreen == AppScreen.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                            contentDescription = "Settings"
                        )
                    },
                    label = { Text("Settings") },
                    modifier = Modifier.testTag("nav_settings")
                )
            }
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = uiState.currentScreen,
            transitionSpec = {
                fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
            },
            label = "screen_transition",
            modifier = Modifier.padding(innerPadding)
        ) { targetScreen ->
            when (targetScreen) {
                AppScreen.HOME -> HomeScreen(
                    uiState = uiState,
                    onPlayCurrentLevel = { viewModel.startLevel(uiState.saveData.unlockedLevel) },
                    onNavigate = viewModel::navigateTo,
                    onToggleMusic = viewModel::toggleMusic,
                    onToggleSound = viewModel::toggleSound,
                    onMusicVolumeChange = viewModel::setMusicVolume,
                    onSoundVolumeChange = viewModel::setSoundVolume,
                    onPreviewSfx = viewModel::previewSoundEffect
                )
                AppScreen.LEVEL_MAP -> LevelMapScreen(
                    uiState = uiState,
                    onSelectLevel = viewModel::startLevel
                )
                AppScreen.DAILY_REWARDS -> DailyRewardsScreen(
                    uiState = uiState,
                    onClaimDailyReward = viewModel::claimDailyReward,
                    onBuyBooster = viewModel::buyBooster
                )
                AppScreen.SETTINGS -> SettingsAndUpdatesScreen(
                    uiState = uiState,
                    onToggleMusic = viewModel::toggleMusic,
                    onToggleSound = viewModel::toggleSound,
                    onMusicVolumeChange = viewModel::setMusicVolume,
                    onSoundVolumeChange = viewModel::setSoundVolume,
                    onPreviewSfx = viewModel::previewSoundEffect,
                    onToggleDiagnosticsConsent = viewModel::toggleDiagnosticsConsent,
                    onCheckUpdates = viewModel::checkForUpdatesManually,
                    onCreateBackup = viewModel::createManualBackup,
                    onRestoreBackup = viewModel::restoreFromBackup,
                    buildDiagnosticsText = viewModel::buildDiagnosticsReportText
                )
                AppScreen.GAMEPLAY -> Unit
            }
        }
    }
}
