package com.example.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.game.model.BoosterType
import com.example.game.rewards.DailyRewardDefinition
import com.example.game.rewards.DailyRewardManager
import com.example.game.viewmodel.ClassicCandyUiState
import com.example.ui.theme.BerryPlumDark
import com.example.ui.theme.CaramelGold
import com.example.ui.theme.MintCream
import com.example.ui.theme.StrawberryPink

@Composable
fun DailyRewardsScreen(
    uiState: ClassicCandyUiState,
    onClaimDailyReward: () -> Unit,
    onBuyBooster: (BoosterType) -> Unit,
    modifier: Modifier = Modifier
) {
    val dailyState = uiState.saveData.dailyRewardState
    val claimedDays = if (dailyState.claimedDaysInCycle.size >= 7 && uiState.canClaimDailyReward) {
        emptySet()
    } else {
        dailyState.claimedDaysInCycle.toSet()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "7-Day Daily Rewards",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.OfflinePin,
                            contentDescription = null,
                            tint = MintCream,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Offline-safe • Total claimed: ${dailyState.totalClaims}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MonetizationOn,
                            contentDescription = "Coins",
                            tint = CaramelGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${uiState.saveData.totalCoins}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (uiState.dailyRewardBanner != null) {
                Surface(
                    color = MintCream.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.dailyRewardBanner,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            // 7-Day Reward Schedule Cards
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DailyRewardManager.SCHEDULE.forEach { def ->
                    val isClaimed = def.day in claimedDays
                    val isActive = def.day == uiState.activeDailyRewardDay && uiState.canClaimDailyReward
                    DailyRewardRowCard(
                        definition = def,
                        isClaimed = isClaimed,
                        isActive = isActive
                    )
                }
            }

            // Claim CTA
            Button(
                onClick = onClaimDailyReward,
                enabled = uiState.canClaimDailyReward,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("claim_daily_reward_button"),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StrawberryPink,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Icon(Icons.Filled.CardGiftcard, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (uiState.canClaimDailyReward) {
                        "Claim Day ${uiState.activeDailyRewardDay} Reward"
                    } else {
                        "Claimed Today — Return Tomorrow"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Spacer(Modifier.height(6.dp))

            // Coin Booster Shop
            Text(
                text = "Booster Shop & Inventory",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BoosterShopRow(
                    booster = BoosterType.HAMMER,
                    icon = Icons.Filled.Build,
                    description = "Smash any single candy immediately",
                    owned = uiState.saveData.boosterInventory[BoosterType.HAMMER] ?: 0,
                    coins = uiState.saveData.totalCoins,
                    onBuy = { onBuyBooster(BoosterType.HAMMER) }
                )
                BoosterShopRow(
                    booster = BoosterType.STRIPED_CANDY,
                    icon = Icons.Filled.Bolt,
                    description = "Turn a candy into a line-clearing Striped Candy",
                    owned = uiState.saveData.boosterInventory[BoosterType.STRIPED_CANDY] ?: 0,
                    coins = uiState.saveData.totalCoins,
                    onBuy = { onBuyBooster(BoosterType.STRIPED_CANDY) }
                )
                BoosterShopRow(
                    booster = BoosterType.WRAPPED_CANDY,
                    icon = Icons.Filled.Flare,
                    description = "Convert a candy into a 3×3 Wrapped Bomb",
                    owned = uiState.saveData.boosterInventory[BoosterType.WRAPPED_CANDY] ?: 0,
                    coins = uiState.saveData.totalCoins,
                    onBuy = { onBuyBooster(BoosterType.WRAPPED_CANDY) }
                )
                BoosterShopRow(
                    booster = BoosterType.RAINBOW_BOMB,
                    icon = Icons.Filled.AutoAwesome,
                    description = "Forge a Rainbow Bomb to clear an entire color",
                    owned = uiState.saveData.boosterInventory[BoosterType.RAINBOW_BOMB] ?: 0,
                    coins = uiState.saveData.totalCoins,
                    onBuy = { onBuyBooster(BoosterType.RAINBOW_BOMB) }
                )
                BoosterShopRow(
                    booster = BoosterType.SHUFFLE,
                    icon = Icons.Filled.Shuffle,
                    description = "Reshuffle the board cleanly anytime",
                    owned = uiState.saveData.boosterInventory[BoosterType.SHUFFLE] ?: 0,
                    coins = uiState.saveData.totalCoins,
                    onBuy = { onBuyBooster(BoosterType.SHUFFLE) }
                )
            }
        }
    }
}

@Composable
private fun DailyRewardRowCard(
    definition: DailyRewardDefinition,
    isClaimed: Boolean,
    isActive: Boolean
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isActive) Modifier.border(2.dp, CaramelGold, RoundedCornerShape(18.dp))
                else Modifier
            )
            .testTag("daily_reward_day_${definition.day}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isActive -> StrawberryPink.copy(alpha = 0.12f)
                isClaimed -> MintCream.copy(alpha = 0.10f)
                else -> MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isClaimed -> MintCream
                            isActive -> CaramelGold
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isClaimed) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = "Claimed", tint = Color.White)
                } else {
                    Text(
                        text = "D${definition.day}",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isActive) BerryPlumDark else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Day ${definition.day}: ${definition.title}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = definition.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = when {
                    isClaimed -> MintCream.copy(alpha = 0.2f)
                    isActive -> CaramelGold
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                Text(
                    text = when {
                        isClaimed -> "Claimed"
                        isActive -> "Ready!"
                        else -> "Locked"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) BerryPlumDark else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun BoosterShopRow(
    booster: BoosterType,
    icon: ImageVector,
    description: String,
    owned: Int,
    coins: Int,
    onBuy: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(StrawberryPink.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = booster.displayName, tint = StrawberryPink)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${booster.displayName} (Owned: $owned)",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onBuy,
                enabled = coins >= booster.coinCost,
                modifier = Modifier.testTag("buy_booster_${booster.name.lowercase()}")
            ) {
                Text("${booster.coinCost}c")
            }
        }
    }
}
