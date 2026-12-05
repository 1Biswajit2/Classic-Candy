package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.game.levels.LevelObjective
import com.example.game.model.BoardState
import com.example.game.model.BoosterType
import com.example.game.model.GridPosition
import com.example.game.viewmodel.ClassicCandyUiState
import com.example.game.viewmodel.GameplayUiState
import com.example.ui.theme.BerryPlumDark
import com.example.ui.theme.BerryPlumMid
import com.example.ui.theme.BerryPlumSurface
import com.example.ui.theme.CaramelGold
import com.example.ui.theme.MintCream
import com.example.ui.theme.StarGold
import com.example.ui.theme.StrawberryPink

@Composable
fun GameplayScreen(
    uiState: ClassicCandyUiState,
    onTileTapped: (GridPosition) -> Unit,
    onTileSwiped: (GridPosition, GridPosition) -> Unit,
    onBoosterSelected: (BoosterType) -> Unit,
    onRequestHint: () -> Unit,
    onRetryLevel: () -> Unit,
    onNextLevel: () -> Unit,
    onBackToMap: () -> Unit
) {
    BackHandler { onBackToMap() }

    val gp = uiState.gameplay ?: return
    val level = gp.level

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(BerryPlumDark, BerryPlumMid, Color(0xFF240C38))
                )
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top HUD
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onBackToMap,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .testTag("gameplay_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Level Map",
                            tint = Color.White
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "LEVEL ${level.levelId}",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${level.chapterName} • ${level.difficulty.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CaramelGold
                        )
                    }

                    IconButton(
                        onClick = onRequestHint,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .testTag("gameplay_hint_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lightbulb,
                            contentDescription = "Show Hint",
                            tint = CaramelGold
                        )
                    }
                }

                // Moves + Score + 3-Star Progress Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = BerryPlumSurface.copy(alpha = 0.92f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Moves counter
                            Surface(
                                color = if (gp.movesRemaining <= 5) StrawberryPink else Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("gameplay_moves_badge")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "${gp.movesRemaining}",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "MOVES",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }

                            // Score & Target
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "${gp.score}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = CaramelGold,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("gameplay_score_text")
                                )
                                Text(
                                    text = "Target: ${level.targetScore}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.82f)
                                )
                            }

                            // Live 3-Star indicator
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                val earned = gp.currentStars
                                for (s in 1..3) {
                                    Icon(
                                        imageVector = if (s <= earned) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                        contentDescription = if (s <= earned) "Earned star" else "Unearned star",
                                        tint = if (s <= earned) StarGold else Color.White.copy(alpha = 0.35f),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        // Star progress bar
                        val progress = (gp.score.toFloat() / level.starThreeScore.coerceAtLeast(1).toFloat())
                            .coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                            color = CaramelGold,
                            trackColor = Color.White.copy(alpha = 0.16f)
                        )

                        // Optional Special Objective chip
                        val objective = level.specialObjective
                        if (objective != null) {
                            val objLabel = when (objective) {
                                is LevelObjective.CollectCandy ->
                                    "Objective: Collect ${gp.objectiveProgress}/${objective.targetCount} ${objective.candyType.name.lowercase().replaceFirstChar { it.uppercase() }}"
                                is LevelObjective.CreateSpecials ->
                                    "Objective: Create ${gp.objectiveProgress}/${objective.targetCount} Special Candies"
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = objLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (gp.isObjectiveMet) MintCream else Color.White.copy(alpha = 0.9f)
                                )
                                if (gp.isObjectiveMet) {
                                    Text(
                                        text = "DONE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MintCream,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Dynamic Combo or Booster instruction banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val bannerText = when {
                        gp.comboCount >= 2 -> "${gp.comboCount}x SWEET COMBO!"
                        gp.statusBanner != null -> gp.statusBanner
                        gp.scorePopups.isNotEmpty() -> "+${gp.scorePopups.last().points} pts!"
                        else -> null
                    }
                    if (bannerText != null) {
                        Surface(
                            color = if (gp.comboCount >= 2) CaramelGold else Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = bannerText,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (gp.comboCount >= 2) BerryPlumDark else Color.White,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            // Center 8x8 Animated Candy Board
            CandyBoardCanvas(
                gameplay = gp,
                onTileTapped = onTileTapped,
                onTileSwiped = onTileSwiped,
                modifier = Modifier.padding(vertical = 2.dp)
            )

            // Bottom Booster Inventory Dock
            BoosterDock(
                inventory = uiState.saveData.boosterInventory,
                activeBooster = gp.activeBooster,
                onSelect = onBoosterSelected
            )
        }

        // Level Complete / Game Over Overlay
        AnimatedVisibility(
            visible = gp.boardState == BoardState.LEVEL_COMPLETE || gp.boardState == BoardState.GAME_OVER,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            ResultModalOverlay(
                gameplay = gp,
                hasNextLevel = level.levelId < uiState.allLevels.size,
                onRetry = onRetryLevel,
                onNextLevel = onNextLevel,
                onBackToMap = onBackToMap
            )
        }
    }
}

@Composable
private fun BoosterDock(
    inventory: Map<BoosterType, Int>,
    activeBooster: BoosterType?,
    onSelect: (BoosterType) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(BerryPlumSurface.copy(alpha = 0.92f))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        BoosterItemButton(
            booster = BoosterType.HAMMER,
            icon = Icons.Filled.Build,
            count = inventory[BoosterType.HAMMER] ?: 0,
            selected = activeBooster == BoosterType.HAMMER,
            onClick = { onSelect(BoosterType.HAMMER) }
        )
        BoosterItemButton(
            booster = BoosterType.STRIPED_CANDY,
            icon = Icons.Filled.Bolt,
            count = inventory[BoosterType.STRIPED_CANDY] ?: 0,
            selected = activeBooster == BoosterType.STRIPED_CANDY,
            onClick = { onSelect(BoosterType.STRIPED_CANDY) }
        )
        BoosterItemButton(
            booster = BoosterType.WRAPPED_CANDY,
            icon = Icons.Filled.Flare,
            count = inventory[BoosterType.WRAPPED_CANDY] ?: 0,
            selected = activeBooster == BoosterType.WRAPPED_CANDY,
            onClick = { onSelect(BoosterType.WRAPPED_CANDY) }
        )
        BoosterItemButton(
            booster = BoosterType.RAINBOW_BOMB,
            icon = Icons.Filled.AutoAwesome,
            count = inventory[BoosterType.RAINBOW_BOMB] ?: 0,
            selected = activeBooster == BoosterType.RAINBOW_BOMB,
            onClick = { onSelect(BoosterType.RAINBOW_BOMB) }
        )
        BoosterItemButton(
            booster = BoosterType.SHUFFLE,
            icon = Icons.Filled.Shuffle,
            count = inventory[BoosterType.SHUFFLE] ?: 0,
            selected = false,
            onClick = { onSelect(BoosterType.SHUFFLE) }
        )
    }
}

@Composable
private fun BoosterItemButton(
    booster: BoosterType,
    icon: ImageVector,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .then(
                if (selected) Modifier
                    .background(StrawberryPink.copy(alpha = 0.35f))
                    .border(2.dp, CaramelGold, RoundedCornerShape(14.dp))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("booster_btn_${booster.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (count > 0) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = booster.displayName,
                    tint = if (count > 0) CaramelGold else Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.size(22.dp)
                )
            }
            Surface(
                color = if (count > 0) MintCream else StrawberryPink,
                shape = CircleShape
            ) {
                Text(
                    text = if (count > 0) "$count" else "+",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = booster.displayName,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White
        )
    }
}

@Composable
private fun ResultModalOverlay(
    gameplay: GameplayUiState,
    hasNextLevel: Boolean,
    onRetry: () -> Unit,
    onNextLevel: () -> Unit,
    onBackToMap: () -> Unit
) {
    val isWin = gameplay.boardState == BoardState.LEVEL_COMPLETE
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .testTag(if (isWin) "level_complete_modal" else "game_over_modal"),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (isWin) "Sweet Victory!" else "Out of Moves",
                    style = MaterialTheme.typography.headlineLarge,
                    color = if (isWin) StrawberryPink else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Level ${gameplay.level.levelId} • ${gameplay.level.chapterName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Star Celebration
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val stars = if (isWin) gameplay.lastEarnedStars else 0
                    for (s in 1..3) {
                        Icon(
                            imageVector = if (s <= stars) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (s <= stars) "Earned star" else "Unearned star",
                            tint = if (s <= stars) StarGold else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }

                // Score & Coins summary
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("FINAL SCORE", style = MaterialTheme.typography.labelSmall)
                            Text(
                                "${gameplay.score}",
                                style = MaterialTheme.typography.titleLarge,
                                color = StrawberryPink
                            )
                        }
                        if (isWin) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("COINS EARNED", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    "+${gameplay.lastEarnedCoins}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = CaramelGold
                                )
                            }
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("TARGET", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    "${gameplay.level.targetScore}",
                                    style = MaterialTheme.typography.titleLarge
                                )
                            }
                        }
                    }
                }

                if (isWin && hasNextLevel) {
                    Button(
                        onClick = onNextLevel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("modal_next_level_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StrawberryPink)
                    ) {
                        Text("Next Level (${gameplay.level.levelId + 1})", style = MaterialTheme.typography.titleMedium)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onBackToMap,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("modal_back_map_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Level Map")
                    }
                    Button(
                        onClick = onRetry,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("modal_retry_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isWin) MintCream else StrawberryPink
                        )
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry")
                    }
                }
            }
        }
    }
}
