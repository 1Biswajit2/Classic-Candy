package com.example.game.save

import com.example.game.model.BoosterType
import java.util.UUID

data class LevelProgress(
    val levelId: Int,
    val bestScore: Int,
    val starsEarned: Int
)

data class DailyRewardSaveState(
    val currentStreakDay: Int = 1, // 1..7
    val lastClaimEpochDay: Long = -1L,
    val totalClaims: Int = 0,
    val claimedDaysInCycle: List<Int> = emptyList()
)

data class PlayerSaveData(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val playerId: String = UUID.randomUUID().toString(),
    val unlockedLevel: Int = 1,
    val completedLevels: Map<Int, LevelProgress> = emptyMap(),
    val totalCoins: Int = DEFAULT_STARTING_COINS,
    val boosterInventory: Map<BoosterType, Int> = defaultBoosters(),
    val dailyRewardState: DailyRewardSaveState = DailyRewardSaveState(),
    val soundEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val musicVolume: Float = DEFAULT_MUSIC_VOLUME,
    val soundVolume: Float = DEFAULT_SOUND_VOLUME,
    val tutorialCompleted: Boolean = false,
    val currentContentVersion: Int = 1,
    val diagnosticsConsentGiven: Boolean = false,
    val lastSavedTimestampMs: Long = System.currentTimeMillis()
) {
    val totalStars: Int
        get() = completedLevels.values.sumOf { it.starsEarned.coerceIn(0, 3) }

    val completedCount: Int
        get() = completedLevels.size

    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
        const val DEFAULT_STARTING_COINS = 250
        const val DEFAULT_MUSIC_VOLUME = 0.75f
        const val DEFAULT_SOUND_VOLUME = 0.85f

        fun defaultBoosters(): Map<BoosterType, Int> = mapOf(
            BoosterType.HAMMER to 3,
            BoosterType.STRIPED_CANDY to 2,
            BoosterType.WRAPPED_CANDY to 2,
            BoosterType.RAINBOW_BOMB to 1,
            BoosterType.SHUFFLE to 2
        )
    }
}

sealed class SaveLoadOutcome {
    data class Loaded(val data: PlayerSaveData, val migratedFromVersion: Int? = null) : SaveLoadOutcome()
    data class RecoveredFromBackup(val data: PlayerSaveData, val reason: String) : SaveLoadOutcome()
    data class CreatedFresh(val data: PlayerSaveData, val recoveryNote: String? = null) : SaveLoadOutcome()
}
