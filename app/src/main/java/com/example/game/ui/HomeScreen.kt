package com.example.game.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.viewmodel.AppScreen
import com.example.game.viewmodel.ClassicCandyUiState
import com.example.ui.theme.BerryPlumDark
import com.example.ui.theme.BerryPlumMid
import com.example.ui.theme.CandyBluePrimary
import com.example.ui.theme.CandyGreenPrimary
import com.example.ui.theme.CandyOrangePrimary
import com.example.ui.theme.CandyPurplePrimary
import com.example.ui.theme.CandyRedPrimary
import com.example.ui.theme.CandyYellowPrimary
import com.example.ui.theme.CaramelGold
import com.example.ui.theme.MintCream
import com.example.ui.theme.StarGold
import com.example.ui.theme.StrawberryPink
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun HomeScreen(
    uiState: ClassicCandyUiState,
    onPlayCurrentLevel: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onToggleMusic: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
    onSoundVolumeChange: (Float) -> Unit,
    onPreviewSfx: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentLevel = uiState.saveData.unlockedLevel.coerceAtMost(uiState.allLevels.size.coerceAtLeast(1))
    val currentConfig = uiState.allLevels.getOrNull(currentLevel - 1)
    val totalBoosters = uiState.saveData.boosterInventory.values.sum()

    var showProfileDialog by remember { mutableStateOf(false) }
    var showQuickAudioDialog by remember { mutableStateOf(false) }

    // Smooth logo & hero entrance animation on launch
    val logoScale = remember { Animatable(0.72f) }
    val logoAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        logoAlpha.animateTo(1f, animationSpec = tween(420, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        logoScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }

    // Gentle, performance-friendly infinite ambient animations
    val ambient = rememberInfiniteTransition(label = "candy_home_ambient")
    val bgDriftScale by ambient.animateFloat(
        initialValue = 1.01f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(9500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bg_drift"
    )
    val floatPhase by ambient.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(6200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "float_phase"
    )
    val sheenProgress by ambient.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, delayMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "play_sheen"
    )
    val playPulse by ambient.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.025f,
        animationSpec = infiniteRepeatable(
            animation = tween(1450, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "play_pulse"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Gently breathing pastel candy fantasy background
        Image(
            painter = painterResource(id = R.drawable.img_candy_kingdom_bg_1796414704744),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = bgDriftScale
                    scaleY = bgDriftScale
                }
        )

        // Soft pastel fantasy gradient veil for rich visual depth & text legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x8832114F),
                            Color(0x446B257E),
                            Color(0x6640155A),
                            Color(0xC8250A3A)
                        )
                    )
                )
        )

        // 2. Floating colorful glossy candies + soft glowing magic particles
        FloatingCandyFantasyOverlay(
            phase = floatPhase,
            modifier = Modifier.fillMaxSize()
        )

        // 3. Responsive foreground layout
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 580.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // --- TOP BAR: Profile, Coins, Daily Reward, Quick Audio/Settings ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Player Profile + Stars Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = BerryPlumDark.copy(alpha = 0.68f),
                    modifier = Modifier
                        .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                        .clip(RoundedCornerShape(50))
                        .clickable { showProfileDialog = true }
                        .testTag("home_profile_button")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 5.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(StrawberryPink, CaramelGold))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = "Player profile",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "Earned stars",
                                tint = StarGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${uiState.saveData.totalStars}",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                modifier = Modifier.testTag("home_stars_pill")
                            )
                        }
                    }
                }

                // Coin Balance Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = BerryPlumDark.copy(alpha = 0.68f),
                    modifier = Modifier
                        .border(1.5.dp, CaramelGold.copy(alpha = 0.65f), RoundedCornerShape(50))
                        .clip(RoundedCornerShape(50))
                        .clickable { onNavigate(AppScreen.DAILY_REWARDS) }
                        .testTag("home_coins_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MonetizationOn,
                            contentDescription = "Coin balance",
                            tint = CaramelGold,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "${uiState.saveData.totalCoins}",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Daily Reward Icon + Settings Icon
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        IconButton(
                            onClick = { onNavigate(AppScreen.DAILY_REWARDS) },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(BerryPlumDark.copy(alpha = 0.68f))
                                .border(
                                    1.5.dp,
                                    if (uiState.canClaimDailyReward) CaramelGold else Color.White.copy(alpha = 0.35f),
                                    CircleShape
                                )
                                .testTag("home_top_daily_reward_icon")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CardGiftcard,
                                contentDescription = "Daily Rewards",
                                tint = if (uiState.canClaimDailyReward) CaramelGold else Color.White
                            )
                        }
                        if (uiState.canClaimDailyReward) {
                            Box(
                                modifier = Modifier
                                    .offset(x = (-2).dp, y = 2.dp)
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(StrawberryPink)
                                    .border(1.5.dp, Color.White, CircleShape)
                            )
                        }
                    }

                    IconButton(
                        onClick = { showQuickAudioDialog = true },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(BerryPlumDark.copy(alpha = 0.68f))
                            .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                            .testTag("home_top_settings_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Audio and Game Settings",
                            tint = Color.White
                        )
                    }
                }
            }

            // --- ANIMATED CLASSIC CANDY GAME LOGO ---
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                        alpha = logoAlpha.value
                    }
                    .padding(top = 2.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = CaramelGold,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = BerryPlumDark,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "PREMIUM EDITION • 500 LEVELS",
                            style = MaterialTheme.typography.labelSmall,
                            color = BerryPlumDark,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    text = "CLASSIC CANDY",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 38.sp,
                        fontWeight = FontWeight.ExtraBold,
                        shadow = Shadow(
                            color = BerryPlumDark.copy(alpha = 0.85f),
                            offset = Offset(0f, 6f),
                            blurRadius = 12f
                        )
                    ),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("home_game_logo")
                )
            }

            // --- CENTER SECTION: Large Animated Candy Fantasy Artwork ---
            val artworkBobY = (sin(floatPhase.toDouble()) * 5.0).dp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = artworkBobY),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .shadow(18.dp, RoundedCornerShape(30.dp))
                        .border(
                            width = 2.5.dp,
                            brush = Brush.linearGradient(
                                listOf(CaramelGold, Color(0xFFFFA8D5), Color(0xFF9DF7FF), CaramelGold)
                            ),
                            shape = RoundedCornerShape(30.dp)
                        ),
                    shape = RoundedCornerShape(30.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_candy_centerpiece_1796417069206),
                            contentDescription = "Classic Candy crystal fantasy castle artwork",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Subtle bottom glass ribbon displaying active chapter & progress
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, BerryPlumDark.copy(alpha = 0.88f))
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = currentConfig?.chapterName ?: "Strawberry Meadow",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${currentConfig?.difficulty?.label ?: "Beginner"} • ${uiState.saveData.completedCount} of ${uiState.allLevels.size.coerceAtLeast(500)} cleared",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MintCream.copy(alpha = 0.92f)
                                ) {
                                    Text(
                                        text = "LVL $currentLevel",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = BerryPlumDark,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // --- MAIN PLAY BUTTON: Large glossy gradient with glowing sheen animation ---
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .scale(playPulse),
                contentAlignment = Alignment.Center
            ) {
                // Soft rosy-gold outer glow halo
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .height(74.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    StrawberryPink.copy(alpha = 0.45f),
                                    CaramelGold.copy(alpha = 0.50f),
                                    StrawberryPink.copy(alpha = 0.45f)
                                )
                            )
                        )
                )

                Button(
                    onClick = onPlayCurrentLevel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .shadow(14.dp, RoundedCornerShape(26.dp))
                        .clip(RoundedCornerShape(26.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFFFF66A1), StrawberryPink, Color(0xFFD11157))
                            )
                        )
                        .border(
                            width = 2.dp,
                            brush = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.8f), CaramelGold.copy(alpha = 0.65f))
                            ),
                            shape = RoundedCornerShape(26.dp)
                        )
                        .drawWithContent {
                            drawContent()
                            // Glossy diagonal light sheen sweep
                            val xPos = size.width * sheenProgress
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.34f),
                                        Color.Transparent
                                    ),
                                    start = Offset(xPos - 90f, 0f),
                                    end = Offset(xPos + 90f, size.height)
                                )
                            )
                        }
                        .testTag("play_current_level_button"),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = "PLAY LEVEL $currentLevel",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Continue your sweet adventure",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            // --- BOTTOM QUICK DOCK: Level Map, Daily Rewards, Boosters, Shop, Settings ---
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = BerryPlumDark.copy(alpha = 0.70f),
                tonalElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HomeDockShortcut(
                        label = "Map",
                        icon = Icons.Filled.Map,
                        badge = null,
                        tint = MintCream,
                        onClick = { onNavigate(AppScreen.LEVEL_MAP) },
                        testTag = "home_dock_map"
                    )
                    HomeDockShortcut(
                        label = "Rewards",
                        icon = Icons.Filled.CardGiftcard,
                        badge = if (uiState.canClaimDailyReward) "!" else null,
                        tint = CaramelGold,
                        onClick = { onNavigate(AppScreen.DAILY_REWARDS) },
                        testTag = "home_dock_rewards"
                    )
                    HomeDockShortcut(
                        label = "Boosters",
                        icon = Icons.Filled.Bolt,
                        badge = "$totalBoosters",
                        tint = CandyBluePrimary,
                        onClick = { onNavigate(AppScreen.DAILY_REWARDS) },
                        testTag = "home_dock_boosters"
                    )
                    HomeDockShortcut(
                        label = "Shop",
                        icon = Icons.Filled.ShoppingBag,
                        badge = null,
                        tint = StrawberryPink,
                        onClick = { onNavigate(AppScreen.DAILY_REWARDS) },
                        testTag = "home_dock_shop"
                    )
                    HomeDockShortcut(
                        label = "Settings",
                        icon = Icons.Filled.Settings,
                        badge = null,
                        tint = CandyPurplePrimary,
                        onClick = { onNavigate(AppScreen.SETTINGS) },
                        testTag = "home_dock_settings"
                    )
                }
            }

            // Compact version & offline readiness pill
            Text(
                text = "v${uiState.appVersion} • Content v${uiState.saveData.currentContentVersion} • ${uiState.levelsValidatedCount} Validated Levels",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center
            )
        }
    }

    // Player Profile Quick Dialog
    if (showProfileDialog) {
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = { Text("Candy Explorer Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Player ID: ${uiState.saveData.playerId.take(8).uppercase()}")
                    Text("Unlocked Level: $currentLevel / ${uiState.allLevels.size}")
                    Text("Completed Levels: ${uiState.saveData.completedCount}")
                    Text("Total Stars Earned: ${uiState.saveData.totalStars}")
                    Text("Coin Balance: ${uiState.saveData.totalCoins}")
                    Text("Daily Reward Claims: ${uiState.saveData.dailyRewardState.totalClaims}")
                }
            },
            confirmButton = {
                TextButton(onClick = { showProfileDialog = false }) { Text("Awesome!") }
            }
        )
    }

    // Quick Audio Settings Modal right from the Home Screen top gear
    if (showQuickAudioDialog) {
        AlertDialog(
            onDismissRequest = { showQuickAudioDialog = false },
            title = { Text("Music & Audio Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = StrawberryPink)
                            Text("Background Music", style = MaterialTheme.typography.bodyLarge)
                        }
                        Switch(
                            checked = uiState.saveData.musicEnabled,
                            onCheckedChange = onToggleMusic
                        )
                    }
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Music Volume", style = MaterialTheme.typography.labelMedium)
                            Text("${(uiState.saveData.musicVolume * 100).roundToInt()}%", color = StrawberryPink)
                        }
                        Slider(
                            value = uiState.saveData.musicVolume,
                            onValueChange = onMusicVolumeChange,
                            enabled = uiState.saveData.musicEnabled,
                            colors = SliderDefaults.colors(thumbColor = StrawberryPink, activeTrackColor = StrawberryPink)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = StrawberryPink)
                            Text("Sound Effects", style = MaterialTheme.typography.bodyLarge)
                        }
                        Switch(
                            checked = uiState.saveData.soundEnabled,
                            onCheckedChange = onToggleSound
                        )
                    }
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Sound Volume", style = MaterialTheme.typography.labelMedium)
                            Text("${(uiState.saveData.soundVolume * 100).roundToInt()}%", color = StrawberryPink)
                        }
                        Slider(
                            value = uiState.saveData.soundVolume,
                            onValueChange = onSoundVolumeChange,
                            onValueChangeFinished = onPreviewSfx,
                            enabled = uiState.saveData.soundEnabled,
                            colors = SliderDefaults.colors(thumbColor = StrawberryPink, activeTrackColor = StrawberryPink)
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showQuickAudioDialog = false
                        onNavigate(AppScreen.SETTINGS)
                    }
                ) {
                    Text("All Settings")
                }
            },
            confirmButton = {
                TextButton(onClick = { showQuickAudioDialog = false }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun HomeDockShortcut(
    label: String,
    icon: ImageVector,
    badge: String?,
    tint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.24f))
                    .border(1.5.dp, tint.copy(alpha = 0.72f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            if (badge != null) {
                Surface(
                    shape = CircleShape,
                    color = if (badge == "!") CaramelGold else StrawberryPink
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (badge == "!") BerryPlumDark else Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1
        )
    }
}

/**
 * Lightweight, allocation-free ambient Canvas drawing glowing fantasy particles
 * and gently bobbing colorful glossy candy charms along the edges of the Home screen.
 */
@Composable
private fun FloatingCandyFantasyOverlay(
    phase: Float,
    modifier: Modifier = Modifier
) {
    val candyPalette = remember {
        listOf(
            CandyRedPrimary,
            CandyYellowPrimary,
            CandyBluePrimary,
            CandyGreenPrimary,
            CandyPurplePrimary,
            CandyOrangePrimary
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // 1. Soft glowing magic sparkles gently floating upward
        for (i in 0 until 16) {
            val seed = i * 1.37f
            val baseX = ((i * 67 + 23) % 100) / 100f * w
            val driftX = sin((phase + seed).toDouble()).toFloat() * 14f
            val verticalProgress = ((phase / (2f * PI.toFloat())) + i * 0.0625f) % 1f
            val y = h * (1f - verticalProgress)
            val radius = (3.5f + (i % 4) * 1.8f)
            val sparkleAlpha = (sin(verticalProgress * PI).toFloat() * 0.65f).coerceIn(0f, 0.7f)
            val color = if (i % 2 == 0) CaramelGold else Color(0xFFFFB8E6)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = sparkleAlpha), color.copy(alpha = sparkleAlpha * 0.5f), Color.Transparent),
                    center = Offset(baseX + driftX, y),
                    radius = radius * 3.2f
                ),
                radius = radius * 3.2f,
                center = Offset(baseX + driftX, y)
            )
        }

        // 2. Six floating glossy candies positioned gracefully around perimeter margins
        val anchors = arrayOf(
            Offset(0.08f, 0.22f),
            Offset(0.92f, 0.24f),
            Offset(0.07f, 0.56f),
            Offset(0.93f, 0.53f),
            Offset(0.11f, 0.80f),
            Offset(0.89f, 0.79f)
        )
        for (i in anchors.indices) {
            val bobY = sin((phase + i * 1.1f).toDouble()).toFloat() * 14f
            val swayX = cos((phase * 0.7f + i * 0.9f).toDouble()).toFloat() * 6f
            val cx = anchors[i].x * w + swayX
            val cy = anchors[i].y * h + bobY
            val r = 18f + (i % 3) * 4f
            drawFloatingCandyGem(
                center = Offset(cx, cy),
                radius = r,
                color = candyPalette[i % candyPalette.size],
                isStar = i % 2 == 1
            )
        }
    }
}

private fun DrawScope.drawFloatingCandyGem(
    center: Offset,
    radius: Float,
    color: Color,
    isStar: Boolean
) {
    // Soft glowing aura behind floating candy
    drawCircle(
        brush = Brush.radialGradient(
            listOf(color.copy(alpha = 0.42f), Color.Transparent),
            center = center,
            radius = radius * 1.8f
        ),
        radius = radius * 1.8f,
        center = center
    )

    val fill = Brush.radialGradient(
        listOf(Color.White.copy(alpha = 0.9f), color.copy(alpha = 0.88f), BerryPlumMid.copy(alpha = 0.85f)),
        center = Offset(center.x - radius * 0.3f, center.y - radius * 0.3f),
        radius = radius * 1.35f
    )

    if (isStar) {
        val path = Path()
        val inner = radius * 0.5f
        for (k in 0 until 10) {
            val rad = if (k % 2 == 0) radius else inner
            val angle = (k * PI / 5.0) - PI / 2.0
            val x = center.x + (rad * cos(angle)).toFloat()
            val y = center.y + (rad * sin(angle)).toFloat()
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, brush = fill)
    } else {
        drawCircle(brush = fill, radius = radius * 0.92f, center = center)
    }

    // Crisp glossy highlight dot
    drawCircle(
        color = Color.White.copy(alpha = 0.75f),
        radius = radius * 0.24f,
        center = Offset(center.x - radius * 0.28f, center.y - radius * 0.30f)
    )
}
