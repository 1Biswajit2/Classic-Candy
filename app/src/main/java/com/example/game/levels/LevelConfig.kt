package com.example.game.levels

import com.example.game.model.CandyType
import com.example.game.model.DifficultyTier

sealed class LevelObjective {
    data class CollectCandy(val candyType: CandyType, val targetCount: Int) : LevelObjective()
    data class CreateSpecials(val targetCount: Int) : LevelObjective()
}

data class LevelConfig(
    val levelId: Int,
    val chapterName: String,
    val difficulty: DifficultyTier,
    val targetScore: Int,
    val maxMoves: Int,
    val starOneScore: Int,
    val starTwoScore: Int,
    val starThreeScore: Int,
    val candyVarietyCount: Int,
    val specialObjective: LevelObjective? = null,
    val coinReward: Int = 50
) {
    fun calculateStars(score: Int): Int = when {
        score >= starThreeScore -> 3
        score >= starTwoScore -> 2
        score >= starOneScore -> 1
        else -> 0
    }

    fun availableCandyTypes(): List<CandyType> {
        return CandyType.entries.take(candyVarietyCount.coerceIn(4, CandyType.entries.size))
    }
}

data class LevelValidationReport(
    val totalLevelsChecked: Int,
    val errors: List<String>
) {
    val isValid: Boolean get() = errors.isEmpty()
}

object LevelValidator {
    // Upper bound on achievable average points per move so no level has an impossible target
    private const val MAX_REASONABLE_POINTS_PER_MOVE = 1200

    fun validateAll(levels: List<LevelConfig>, expectedMinimumCount: Int = 500): LevelValidationReport {
        val errors = mutableListOf<String>()

        if (levels.size < expectedMinimumCount) {
            errors.add("Expected at least $expectedMinimumCount levels, found ${levels.size}")
        }

        val seenIds = mutableSetOf<Int>()
        for ((index, level) in levels.withIndex()) {
            val expectedId = index + 1
            if (level.levelId != expectedId) {
                errors.add("Level progression gap at index $index: expected ID $expectedId, got ${level.levelId}")
            }
            if (!seenIds.add(level.levelId)) {
                errors.add("Duplicate level ID detected: ${level.levelId}")
            }
            if (level.chapterName.isBlank()) {
                errors.add("Level ${level.levelId}: missing chapter name")
            }
            if (level.maxMoves <= 0 || level.maxMoves > 60) {
                errors.add("Level ${level.levelId}: invalid maxMoves=${level.maxMoves}")
            }
            if (level.targetScore <= 0) {
                errors.add("Level ${level.levelId}: non-positive targetScore=${level.targetScore}")
            }
            if (level.maxMoves > 0 && level.targetScore / level.maxMoves > MAX_REASONABLE_POINTS_PER_MOVE) {
                errors.add("Level ${level.levelId}: targetScore=${level.targetScore} impossible for maxMoves=${level.maxMoves}")
            }
            if (level.starOneScore != level.targetScore) {
                errors.add("Level ${level.levelId}: starOneScore (${level.starOneScore}) must equal targetScore (${level.targetScore})")
            }
            if (!(level.starOneScore > 0 && level.starTwoScore > level.starOneScore && level.starThreeScore > level.starTwoScore)) {
                errors.add(
                    "Level ${level.levelId}: invalid star thresholds (${level.starOneScore}, ${level.starTwoScore}, ${level.starThreeScore})"
                )
            }
            if (level.candyVarietyCount !in 4..CandyType.entries.size) {
                errors.add("Level ${level.levelId}: invalid candyVarietyCount=${level.candyVarietyCount}")
            }
            val expectedTier = expectedTierForLevel(level.levelId)
            if (level.levelId <= 500 && level.difficulty != expectedTier) {
                errors.add("Level ${level.levelId}: expected tier $expectedTier, got ${level.difficulty}")
            }
            when (val obj = level.specialObjective) {
                is LevelObjective.CollectCandy -> {
                    if (obj.targetCount <= 0 || obj.targetCount > level.maxMoves * 6) {
                        errors.add("Level ${level.levelId}: invalid CollectCandy count=${obj.targetCount}")
                    }
                }
                is LevelObjective.CreateSpecials -> {
                    if (obj.targetCount <= 0 || obj.targetCount > level.maxMoves) {
                        errors.add("Level ${level.levelId}: invalid CreateSpecials count=${obj.targetCount}")
                    }
                }
                null -> Unit
            }
        }

        return LevelValidationReport(levels.size, errors)
    }

    fun expectedTierForLevel(levelId: Int): DifficultyTier = when (levelId) {
        in 1..50 -> DifficultyTier.BEGINNER
        in 51..150 -> DifficultyTier.EASY
        in 151..250 -> DifficultyTier.NORMAL
        in 251..350 -> DifficultyTier.HARD
        in 351..450 -> DifficultyTier.EXPERT
        else -> DifficultyTier.MASTER
    }
}
