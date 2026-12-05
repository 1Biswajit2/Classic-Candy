package com.example.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.game.levels.LevelConfig
import com.example.game.levels.LevelObjective
import com.example.game.model.DifficultyTier
import com.example.game.save.LevelProgress
import com.example.game.viewmodel.ClassicCandyUiState
import com.example.ui.theme.BerryPlumDark
import com.example.ui.theme.CaramelGold
import com.example.ui.theme.MintCream
import com.example.ui.theme.StarGold
import com.example.ui.theme.StrawberryPink
import kotlinx.coroutines.launch

/**
 * Smooth scrolling 500-level map with difficulty tier filters, automatic focus on
 * the player's current unlocked level, star ratings, lock states, and best scores.
 */
@Composable
fun LevelMapScreen(
    uiState: ClassicCandyUiState,
    onSelectLevel: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTier by remember { mutableStateOf<DifficultyTier?>(null) }
    val filteredLevels = remember(uiState.allLevels, selectedTier) {
        if (selectedTier == null) uiState.allLevels
        else uiState.allLevels.filter { it.difficulty == selectedTier }
    }

    val unlockedLevel = uiState.saveData.unlockedLevel
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Automatically focus on the player's current unlocked level when opening the map
    LaunchedEffect(selectedTier, unlockedLevel) {
        val targetIndex = filteredLevels.indexOfFirst { it.levelId == unlockedLevel }
        if (targetIndex >= 0) {
            listState.scrollToItem((targetIndex - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header bar
        Surface(
            tonalElevation = 4.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Candy Kingdom Map",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${uiState.saveData.totalStars} / ${uiState.allLevels.size * 3} Stars • ${uiState.allLevels.size} Levels",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            selectedTier = null
                            scope.launch {
                                val idx = uiState.allLevels.indexOfFirst { it.levelId == unlockedLevel }
                                if (idx >= 0) listState.animateScrollToItem((idx - 1).coerceAtLeast(0))
                            }
                        },
                        modifier = Modifier.testTag("jump_to_current_level_button")
                    ) {
                        Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Lvl $unlockedLevel")
                    }
                }

                // Difficulty tier chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedTier == null,
                        onClick = { selectedTier = null },
                        label = { Text("All 500") }
                    )
                    DifficultyTier.entries.forEach { tier ->
                        val rangeLabel = when (tier) {
                            DifficultyTier.BEGINNER -> "Beginner 1–50"
                            DifficultyTier.EASY -> "Easy 51–150"
                            DifficultyTier.NORMAL -> "Normal 151–250"
                            DifficultyTier.HARD -> "Hard 251–350"
                            DifficultyTier.EXPERT -> "Expert 351–450"
                            DifficultyTier.MASTER -> "Master 451–500"
                        }
                        FilterChip(
                            selected = selectedTier == tier,
                            onClick = { selectedTier = if (selectedTier == tier) null else tier },
                            label = { Text(rangeLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StrawberryPink,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
            }
        }

        // Scrolling 500-level list
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("level_map_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(
                items = filteredLevels,
                key = { _, item -> item.levelId }
            ) { index, config ->
                val isUnlocked = config.levelId <= unlockedLevel
                val isCurrent = config.levelId == unlockedLevel
                val progress = uiState.saveData.completedLevels[config.levelId]

                // Show chapter divider whenever a new chapter starts
                val prevChapter = filteredLevels.getOrNull(index - 1)?.chapterName
                if (prevChapter != config.chapterName) {
                    ChapterBanner(
                        chapterName = config.chapterName,
                        tier = config.difficulty
                    )
                }

                LevelNodeCard(
                    config = config,
                    progress = progress,
                    isUnlocked = isUnlocked,
                    isCurrent = isCurrent,
                    onClick = { onSelectLevel(config.levelId) }
                )
            }
        }
    }
}

@Composable
private fun ChapterBanner(chapterName: String, tier: DifficultyTier) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = chapterName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(50)
        ) {
            Text(
                text = tier.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun LevelNodeCard(
    config: LevelConfig,
    progress: LevelProgress?,
    isUnlocked: Boolean,
    isCurrent: Boolean,
    onClick: () -> Unit
) {
    val stars = progress?.starsEarned ?: 0
    val cardBg = when {
        isCurrent -> StrawberryPink.copy(alpha = 0.12f)
        isUnlocked -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isCurrent) {
                    Modifier.border(2.dp, StrawberryPink, RoundedCornerShape(20.dp))
                } else {
                    Modifier
                }
            )
            .clickable(enabled = isUnlocked, onClick = onClick)
            .testTag("level_card_${config.levelId}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isCurrent) 5.dp else 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Level Badge
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isCurrent -> Brush.linearGradient(listOf(StrawberryPink, CaramelGold))
                            progress != null -> Brush.linearGradient(listOf(MintCream, Color(0xFF0E9F78)))
                            isUnlocked -> Brush.linearGradient(listOf(BerryPlumDark, Color(0xFF6B2C91)))
                            else -> Brush.linearGradient(listOf(Color.Gray.copy(alpha = 0.35f), Color.Gray.copy(alpha = 0.5f)))
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isUnlocked) {
                    Text(
                        text = "${config.levelId}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Locked Level ${config.levelId}",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Details
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Level ${config.levelId}",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isUnlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isCurrent) {
                        Surface(
                            color = StrawberryPink,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "CURRENT",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                val objectiveText = when (val obj = config.specialObjective) {
                    is LevelObjective.CollectCandy -> " • Collect ${obj.targetCount} ${obj.candyType.name.lowercase()}"
                    is LevelObjective.CreateSpecials -> " • Create ${obj.targetCount} specials"
                    null -> ""
                }
                Text(
                    text = "Target ${config.targetScore} • ${config.maxMoves} moves$objectiveText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (progress != null) {
                    Text(
                        text = "Best: ${progress.bestScore} pts",
                        style = MaterialTheme.typography.labelSmall,
                        color = MintCream
                    )
                }
            }

            // Star rating or Play badge
            Column(horizontalAlignment = Alignment.End) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (s in 1..3) {
                        Icon(
                            imageVector = if (s <= stars) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (s <= stars) "Earned star" else "Unearned star",
                            tint = if (s <= stars) StarGold else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (isCurrent) {
                    Spacer(Modifier.height(4.dp))
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Play level ${config.levelId}",
                        tint = StrawberryPink,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
