package com.example.game.rewards

import com.example.game.model.BoosterType
import com.example.game.save.DailyRewardSaveState
import com.example.game.save.PlayerSaveData

data class DailyRewardDefinition(
    val day: Int,
    val title: String,
    val subtitle: String,
    val coins: Int = 0,
    val boosters: Map<BoosterType, Int> = emptyMap()
)

sealed class DailyClaimResult {
    data class Claimed(
        val reward: DailyRewardDefinition,
        val updatedSave: PlayerSaveData
    ) : DailyClaimResult()

    data class AlreadyClaimedToday(val nextAvailableDay: Int) : DailyClaimResult()
}

/**
 * 7-day offline-safe daily login reward system.
 * - One reward claim per calendar day
 * - Prevents duplicate claims & backward clock tampering
 * - Never punishes players for temporary network outages
 * - Resets the 7-day reward cycle cleanly after Day 7
 */
class DailyRewardManager(
    private val epochDayProvider: () -> Long = { System.currentTimeMillis() / MILLIS_PER_DAY }
) {
    companion object {
        const val MILLIS_PER_DAY = 86_400_000L

        val SCHEDULE: List<DailyRewardDefinition> = listOf(
            DailyRewardDefinition(1, "100 Coins", "Sweet Welcome Bonus", coins = 100),
            DailyRewardDefinition(2, "150 Coins", "Sugar Rush Coins", coins = 150),
            DailyRewardDefinition(
                3,
                "Hammer Booster",
                "1x Candy Hammer",
                boosters = mapOf(BoosterType.HAMMER to 1)
            ),
            DailyRewardDefinition(4, "200 Coins", "Caramel Stash", coins = 200),
            DailyRewardDefinition(
                5,
                "Two Boosters",
                "1x Striped + 1x Wrapped",
                boosters = mapOf(
                    BoosterType.STRIPED_CANDY to 1,
                    BoosterType.WRAPPED_CANDY to 1
                )
            ),
            DailyRewardDefinition(6, "300 Coins", "Golden Frosting Chest", coins = 300),
            DailyRewardDefinition(
                7,
                "Rainbow Booster",
                "1x Rainbow Bomb",
                boosters = mapOf(BoosterType.RAINBOW_BOMB to 1)
            )
        )
    }

    fun getCurrentEpochDay(): Long = epochDayProvider()

    fun canClaimToday(state: DailyRewardSaveState): Boolean {
        val today = getCurrentEpochDay()
        // Reject if already claimed today OR if system clock was set backwards earlier than last claim
        return state.lastClaimEpochDay < today
    }

    fun getActiveRewardDay(state: DailyRewardSaveState): Int {
        // If all 7 days were claimed previously and it's a new day, start a fresh cycle at Day 1
        if (state.claimedDaysInCycle.size >= 7 && canClaimToday(state)) {
            return 1
        }
        return state.currentStreakDay.coerceIn(1, 7)
    }

    fun claimTodayReward(saveData: PlayerSaveData): DailyClaimResult {
        val state = saveData.dailyRewardState
        val today = getCurrentEpochDay()

        if (!canClaimToday(state)) {
            return DailyClaimResult.AlreadyClaimedToday(getActiveRewardDay(state))
        }

        val isFreshCycle = state.claimedDaysInCycle.size >= 7
        val claimDay = if (isFreshCycle) 1 else state.currentStreakDay.coerceIn(1, 7)
        val definition = SCHEDULE.first { it.day == claimDay }

        val updatedBoosters = saveData.boosterInventory.toMutableMap()
        definition.boosters.forEach { (booster, qty) ->
            updatedBoosters[booster] = (updatedBoosters[booster] ?: 0) + qty
        }

        val nextCycleClaimed = if (isFreshCycle) {
            listOf(claimDay)
        } else {
            (state.claimedDaysInCycle + claimDay).distinct().sorted()
        }
        val nextStreakDay = if (claimDay >= 7) 1 else claimDay + 1

        val updatedDailyState = DailyRewardSaveState(
            currentStreakDay = nextStreakDay,
            lastClaimEpochDay = today,
            totalClaims = state.totalClaims + 1,
            claimedDaysInCycle = nextCycleClaimed
        )

        val updatedSave = saveData.copy(
            totalCoins = saveData.totalCoins + definition.coins,
            boosterInventory = updatedBoosters,
            dailyRewardState = updatedDailyState
        )

        return DailyClaimResult.Claimed(definition, updatedSave)
    }
}
