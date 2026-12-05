package com.example.game.levels

import com.example.game.model.CandyType
import com.example.game.model.DifficultyTier

/**
 * Generates and manages all 500 individually configured, validated base levels
 * plus dynamically appended monthly content pack levels without breaking progression.
 */
class LevelRepository {

    companion object {
        const val BASE_LEVEL_COUNT = 500

        private val CHAPTER_NAMES = listOf(
            "Strawberry Meadow",
            "Lemonade Hills",
            "Mint Frost Valley",
            "Berry Blossom Glade",
            "Caramel Canyon",
            "Toffee Bridge",
            "Sugarplum Harbor",
            "Citrus Terrace",
            "Velvet Truffle Peak",
            "Royal Candy Citadel"
        )
    }

    private val baseLevels: List<LevelConfig> = buildBase500Levels()
    private val bonusContentLevels = mutableListOf<LevelConfig>()

    val validationReport: LevelValidationReport = LevelValidator.validateAll(baseLevels, BASE_LEVEL_COUNT)

    fun getAllLevels(): List<LevelConfig> = baseLevels + bonusContentLevels

    fun getTotalLevelCount(): Int = baseLevels.size + bonusContentLevels.size

    fun getLevel(levelId: Int): LevelConfig {
        val all = getAllLevels()
        return all.getOrNull(levelId - 1) ?: baseLevels.first()
    }

    fun getLevelsByTier(tier: DifficultyTier): List<LevelConfig> {
        return getAllLevels().filter { it.difficulty == tier }
    }

    /**
     * Merges validated monthly content levels after the base 500 levels without overwriting player progress.
     */
    fun appendMonthlyContentLevels(extraLevels: List<LevelConfig>): LevelValidationReport {
        val candidate = baseLevels + extraLevels
        val report = LevelValidator.validateAll(candidate, BASE_LEVEL_COUNT)
        if (report.isValid) {
            bonusContentLevels.clear()
            bonusContentLevels.addAll(extraLevels)
        }
        return report
    }

    private fun buildBase500Levels(): List<LevelConfig> {
        return (1..BASE_LEVEL_COUNT).map { id ->
            val tier = LevelValidator.expectedTierForLevel(id)
            val chapterIndex = ((id - 1) / 50).coerceIn(0, CHAPTER_NAMES.lastIndex)
            val chapterName = CHAPTER_NAMES[chapterIndex]

            // Smooth, balanced progression across 6 difficulty tiers
            val (baseMoves, baseTarget, stepPerLevel, rewardCoins) = when (tier) {
                DifficultyTier.BEGINNER -> TierParams(
                    moves = 26 - ((id - 1) % 5),
                    baseScore = 1000,
                    scorePerStep = 45,
                    coins = 40
                )
                DifficultyTier.EASY -> TierParams(
                    moves = 24 - ((id - 51) % 5),
                    baseScore = 3200,
                    scorePerStep = 35,
                    coins = 55
                )
                DifficultyTier.NORMAL -> TierParams(
                    moves = 23 - ((id - 151) % 5),
                    baseScore = 6200,
                    scorePerStep = 32,
                    coins = 70
                )
                DifficultyTier.HARD -> TierParams(
                    moves = 22 - ((id - 251) % 5),
                    baseScore = 9000,
                    scorePerStep = 30,
                    coins = 90
                )
                DifficultyTier.EXPERT -> TierParams(
                    moves = 21 - ((id - 351) % 4),
                    baseScore = 11500,
                    scorePerStep = 28,
                    coins = 115
                )
                DifficultyTier.MASTER -> TierParams(
                    moves = 20 - ((id - 451) % 4),
                    baseScore = 14000,
                    scorePerStep = 35,
                    coins = 150
                )
            }

            val tierOffset = when (tier) {
                DifficultyTier.BEGINNER -> id - 1
                DifficultyTier.EASY -> id - 51
                DifficultyTier.NORMAL -> id - 151
                DifficultyTier.HARD -> id - 251
                DifficultyTier.EXPERT -> id - 351
                DifficultyTier.MASTER -> id - 451
            }

            // Round cleanly to nearest 50 for readable targets
            val rawTarget = baseTarget + tierOffset * stepPerLevel
            val maxSafeTarget = baseMoves * 950
            val targetScore = ((rawTarget.coerceAtMost(maxSafeTarget) + 25) / 50) * 50

            val starOne = targetScore
            val starTwo = (((targetScore * 1.45).toInt() + 25) / 50) * 50
            val starThree = (((targetScore * 2.0).toInt() + 25) / 50) * 50

            val variety = if (id <= 15) 5 else CandyType.entries.size

            // Add special secondary objectives on milestone & challenge levels
            val objective: LevelObjective? = when {
                id >= 5 && id % 5 == 0 -> {
                    val candyColor = CandyType.entries[(id / 5) % variety]
                    val count = (12 + (id / 25) * 2).coerceAtMost(baseMoves * 2)
                    LevelObjective.CollectCandy(candyColor, count)
                }
                id >= 12 && id % 12 == 0 -> {
                    val specialsNeeded = (2 + id / 120).coerceAtMost(6)
                    LevelObjective.CreateSpecials(specialsNeeded)
                }
                else -> null
            }

            LevelConfig(
                levelId = id,
                chapterName = chapterName,
                difficulty = tier,
                targetScore = targetScore,
                maxMoves = baseMoves,
                starOneScore = starOne,
                starTwoScore = starTwo,
                starThreeScore = starThree,
                candyVarietyCount = variety,
                specialObjective = objective,
                coinReward = rewardCoins + if (id % 10 == 0) 40 else 0
            )
        }
    }

    private data class TierParams(
        val moves: Int,
        val baseScore: Int,
        val scorePerStep: Int,
        val coins: Int
    )
}
