package com.example.game.model

enum class CandyType {
    RED,
    BLUE,
    GREEN,
    YELLOW,
    PURPLE,
    ORANGE
}

enum class SpecialType {
    NONE,
    STRIPED_HORIZONTAL,
    STRIPED_VERTICAL,
    WRAPPED,
    RAINBOW_BOMB
}

enum class BoardState {
    INITIALIZING,
    IDLE,
    SWAPPING,
    CHECKING_MATCHES,
    CLEARING,
    FALLING,
    REFILLING,
    CASCADING,
    LEVEL_COMPLETE,
    GAME_OVER
}

enum class MatchShape {
    LINE_3,
    LINE_4_HORIZONTAL,
    LINE_4_VERTICAL,
    LINE_5,
    L_SHAPE,
    T_SHAPE,
    OVERLAPPING
}

enum class BoosterType(val displayName: String, val coinCost: Int) {
    HAMMER("Hammer", 120),
    STRIPED_CANDY("Striped", 150),
    WRAPPED_CANDY("Wrapped", 180),
    RAINBOW_BOMB("Rainbow", 250),
    SHUFFLE("Shuffle", 80)
}

enum class DifficultyTier(val label: String) {
    BEGINNER("Beginner"),
    EASY("Easy"),
    NORMAL("Normal"),
    HARD("Hard"),
    EXPERT("Expert"),
    MASTER("Master")
}

data class GridPosition(val row: Int, val col: Int) {
    fun isAdjacentTo(other: GridPosition): Boolean {
        val dr = kotlin.math.abs(row - other.row)
        val dc = kotlin.math.abs(col - other.col)
        return (dr == 1 && dc == 0) || (dr == 0 && dc == 1)
    }

    fun isWithinBounds(rows: Int, cols: Int): Boolean {
        return row in 0 until rows && col in 0 until cols
    }
}

data class CandyTile(
    val id: Long,
    val type: CandyType,
    val special: SpecialType = SpecialType.NONE,
    val row: Int,
    val col: Int
)

data class MatchGroup(
    val cells: Set<GridPosition>,
    val candyType: CandyType,
    val shape: MatchShape,
    val spawnSpecial: SpecialType,
    val spawnPosition: GridPosition?
)

data class ScorePopup(
    val id: Long,
    val row: Int,
    val col: Int,
    val points: Int,
    val label: String? = null
)

sealed class VisualEffectEvent {
    data class CandyBurst(val positions: Set<GridPosition>, val colorHint: CandyType?) : VisualEffectEvent()
    data class RowBeam(val row: Int) : VisualEffectEvent()
    data class ColBeam(val col: Int) : VisualEffectEvent()
    data class WrappedBlast(val center: GridPosition, val radius: Int) : VisualEffectEvent()
    data class RainbowZap(val origin: GridPosition, val targets: Set<GridPosition>, val targetColor: CandyType?) : VisualEffectEvent()
    data class ComboBanner(val comboCount: Int) : VisualEffectEvent()
    data object BoardShuffled : VisualEffectEvent()
}
