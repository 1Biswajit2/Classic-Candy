package com.example.game.board

import com.example.game.model.CandyTile
import com.example.game.model.CandyType
import com.example.game.model.GridPosition
import com.example.game.model.SpecialType
import com.example.game.model.VisualEffectEvent

/**
 * Resolves special candy activations, chain reactions, special-special combinations,
 * and Hammer booster impacts without duplicate tile destruction.
 */
object PowerUpManager {

    data class ClearResolution(
        val clearedPositions: Set<GridPosition>,
        val bonusPoints: Int,
        val visualEvents: List<VisualEffectEvent>,
        val triggeredSpecialsCount: Int
    )

    /**
     * Expands a set of matched positions by recursively triggering any special candies
     * caught inside the blast area (BFS with visited guard so no tile is cleared twice).
     */
    fun expandClearsWithSpecials(
        grid: Array<Array<CandyTile?>>,
        initialPositions: Set<GridPosition>,
        protectedSpawnPositions: Set<GridPosition> = emptySet()
    ): ClearResolution {
        val rows = grid.size
        val cols = if (rows > 0) grid[0].size else 0

        val cleared = LinkedHashSet<GridPosition>()
        val activatedSpecials = HashSet<GridPosition>()
        val queue = ArrayDeque<GridPosition>()
        val events = mutableListOf<VisualEffectEvent>()
        var bonusPoints = 0

        for (pos in initialPositions) {
            if (pos.isWithinBounds(rows, cols) && cleared.add(pos)) {
                queue.add(pos)
            }
        }

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val tile = grid[current.row][current.col] ?: continue

            if (tile.special != SpecialType.NONE && current !in protectedSpawnPositions && activatedSpecials.add(current)) {
                val extra = collectSpecialImpact(grid, current, tile, events)
                bonusPoints += when (tile.special) {
                    SpecialType.STRIPED_HORIZONTAL, SpecialType.STRIPED_VERTICAL -> 120
                    SpecialType.WRAPPED -> 180
                    SpecialType.RAINBOW_BOMB -> 300
                    SpecialType.NONE -> 0
                }
                for (target in extra) {
                    if (target.isWithinBounds(rows, cols) && cleared.add(target)) {
                        queue.add(target)
                    }
                }
            }
        }

        return ClearResolution(
            clearedPositions = cleared,
            bonusPoints = bonusPoints,
            visualEvents = events,
            triggeredSpecialsCount = activatedSpecials.size
        )
    }

    /**
     * Resolves a direct swap between two special candies or a Rainbow Bomb + any candy.
     */
    fun resolveSpecialSwap(
        grid: Array<Array<CandyTile?>>,
        posA: GridPosition,
        posB: GridPosition
    ): ClearResolution {
        val rows = grid.size
        val cols = if (rows > 0) grid[0].size else 0
        val tileA = grid[posA.row][posA.col]
            ?: return ClearResolution(emptySet(), 0, emptyList(), 0)
        val tileB = grid[posB.row][posB.col]
            ?: return ClearResolution(emptySet(), 0, emptyList(), 0)

        val seeds = LinkedHashSet<GridPosition>()
        val events = mutableListOf<VisualEffectEvent>()
        var comboBonus = 0

        val specA = tileA.special
        val specB = tileB.special

        when {
            // Rainbow + Rainbow => Full 8x8 board clear
            specA == SpecialType.RAINBOW_BOMB && specB == SpecialType.RAINBOW_BOMB -> {
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        seeds.add(GridPosition(r, c))
                    }
                }
                events.add(VisualEffectEvent.RainbowZap(posA, seeds.toSet(), null))
                comboBonus = 1200
            }

            // Rainbow + Striped => Convert all of that color to striped blasts (clear their rows & cols)
            (specA == SpecialType.RAINBOW_BOMB && isStriped(specB)) ||
                (specB == SpecialType.RAINBOW_BOMB && isStriped(specA)) -> {
                val rainbowPos = if (specA == SpecialType.RAINBOW_BOMB) posA else posB
                val otherTile = if (specA == SpecialType.RAINBOW_BOMB) tileB else tileA
                val targetColor = otherTile.type
                seeds.add(posA)
                seeds.add(posB)

                val matchingCells = findPositionsOfColor(grid, targetColor)
                events.add(VisualEffectEvent.RainbowZap(rainbowPos, matchingCells, targetColor))
                matchingCells.forEachIndexed { idx, p ->
                    seeds.add(p)
                    if (idx % 2 == 0) {
                        for (c in 0 until cols) seeds.add(GridPosition(p.row, c))
                        events.add(VisualEffectEvent.RowBeam(p.row))
                    } else {
                        for (r in 0 until rows) seeds.add(GridPosition(r, p.col))
                        events.add(VisualEffectEvent.ColBeam(p.col))
                    }
                }
                comboBonus = 800
            }

            // Rainbow + Wrapped => Detonate 3x3 around every candy of that color
            (specA == SpecialType.RAINBOW_BOMB && specB == SpecialType.WRAPPED) ||
                (specB == SpecialType.RAINBOW_BOMB && specA == SpecialType.WRAPPED) -> {
                val rainbowPos = if (specA == SpecialType.RAINBOW_BOMB) posA else posB
                val otherTile = if (specA == SpecialType.RAINBOW_BOMB) tileB else tileA
                val targetColor = otherTile.type
                seeds.add(posA)
                seeds.add(posB)

                val matchingCells = findPositionsOfColor(grid, targetColor)
                events.add(VisualEffectEvent.RainbowZap(rainbowPos, matchingCells, targetColor))
                for (center in matchingCells) {
                    addSquareRadius(center, radius = 1, rows = rows, cols = cols, out = seeds)
                    events.add(VisualEffectEvent.WrappedBlast(center, 1))
                }
                comboBonus = 900
            }

            // Rainbow + Regular candy => Clear all candies of that regular candy's color
            specA == SpecialType.RAINBOW_BOMB || specB == SpecialType.RAINBOW_BOMB -> {
                val rainbowPos = if (specA == SpecialType.RAINBOW_BOMB) posA else posB
                val otherTile = if (specA == SpecialType.RAINBOW_BOMB) tileB else tileA
                val targetColor = otherTile.type
                seeds.add(posA)
                seeds.add(posB)
                val matchingCells = findPositionsOfColor(grid, targetColor)
                seeds.addAll(matchingCells)
                events.add(VisualEffectEvent.RainbowZap(rainbowPos, matchingCells, targetColor))
                comboBonus = 350
            }

            // Striped + Striped => Cross blast (full row + full column at posB)
            isStriped(specA) && isStriped(specB) -> {
                for (c in 0 until cols) seeds.add(GridPosition(posB.row, c))
                for (r in 0 until rows) seeds.add(GridPosition(r, posB.col))
                events.add(VisualEffectEvent.RowBeam(posB.row))
                events.add(VisualEffectEvent.ColBeam(posB.col))
                comboBonus = 400
            }

            // Striped + Wrapped => Giant 3-row + 3-column cross blast
            (isStriped(specA) && specB == SpecialType.WRAPPED) ||
                (specA == SpecialType.WRAPPED && isStriped(specB)) -> {
                for (dr in -1..1) {
                    val r = posB.row + dr
                    if (r in 0 until rows) {
                        for (c in 0 until cols) seeds.add(GridPosition(r, c))
                        events.add(VisualEffectEvent.RowBeam(r))
                    }
                }
                for (dc in -1..1) {
                    val c = posB.col + dc
                    if (c in 0 until cols) {
                        for (r in 0 until rows) seeds.add(GridPosition(r, c))
                        events.add(VisualEffectEvent.ColBeam(c))
                    }
                }
                events.add(VisualEffectEvent.WrappedBlast(posB, 1))
                comboBonus = 600
            }

            // Wrapped + Wrapped => Massive 5x5 super explosion
            specA == SpecialType.WRAPPED && specB == SpecialType.WRAPPED -> {
                addSquareRadius(posB, radius = 2, rows = rows, cols = cols, out = seeds)
                events.add(VisualEffectEvent.WrappedBlast(posB, 2))
                comboBonus = 550
            }
        }

        // Now chain-expand any OTHER specials caught inside seeds (excluding posA & posB already consumed)
        val expanded = expandClearsWithSpecials(
            grid = grid,
            initialPositions = seeds,
            protectedSpawnPositions = setOf(posA, posB)
        )

        return ClearResolution(
            clearedPositions = expanded.clearedPositions,
            bonusPoints = comboBonus + expanded.bonusPoints,
            visualEvents = events + expanded.visualEvents,
            triggeredSpecialsCount = 2 + expanded.triggeredSpecialsCount
        )
    }

    /**
     * Applies Hammer booster to a single target position (and chains if the target itself is special).
     */
    fun resolveHammerBooster(
        grid: Array<Array<CandyTile?>>,
        target: GridPosition
    ): ClearResolution {
        val rows = grid.size
        val cols = if (rows > 0) grid[0].size else 0
        if (!target.isWithinBounds(rows, cols) || grid[target.row][target.col] == null) {
            return ClearResolution(emptySet(), 0, emptyList(), 0)
        }
        return expandClearsWithSpecials(grid, setOf(target))
    }

    private fun collectSpecialImpact(
        grid: Array<Array<CandyTile?>>,
        pos: GridPosition,
        tile: CandyTile,
        events: MutableList<VisualEffectEvent>
    ): Set<GridPosition> {
        val rows = grid.size
        val cols = grid[0].size
        val impacted = LinkedHashSet<GridPosition>()

        when (tile.special) {
            SpecialType.STRIPED_HORIZONTAL -> {
                for (c in 0 until cols) impacted.add(GridPosition(pos.row, c))
                events.add(VisualEffectEvent.RowBeam(pos.row))
            }
            SpecialType.STRIPED_VERTICAL -> {
                for (r in 0 until rows) impacted.add(GridPosition(r, pos.col))
                events.add(VisualEffectEvent.ColBeam(pos.col))
            }
            SpecialType.WRAPPED -> {
                addSquareRadius(pos, radius = 1, rows = rows, cols = cols, out = impacted)
                events.add(VisualEffectEvent.WrappedBlast(pos, 1))
            }
            SpecialType.RAINBOW_BOMB -> {
                val color = mostAbundantColor(grid)
                if (color != null) {
                    val matching = findPositionsOfColor(grid, color)
                    impacted.addAll(matching)
                    events.add(VisualEffectEvent.RainbowZap(pos, matching, color))
                }
            }
            SpecialType.NONE -> Unit
        }
        return impacted
    }

    private fun isStriped(special: SpecialType): Boolean {
        return special == SpecialType.STRIPED_HORIZONTAL || special == SpecialType.STRIPED_VERTICAL
    }

    private fun addSquareRadius(
        center: GridPosition,
        radius: Int,
        rows: Int,
        cols: Int,
        out: MutableSet<GridPosition>
    ) {
        for (dr in -radius..radius) {
            for (dc in -radius..radius) {
                val r = center.row + dr
                val c = center.col + dc
                if (r in 0 until rows && c in 0 until cols) {
                    out.add(GridPosition(r, c))
                }
            }
        }
    }

    private fun findPositionsOfColor(
        grid: Array<Array<CandyTile?>>,
        color: CandyType
    ): Set<GridPosition> {
        val result = LinkedHashSet<GridPosition>()
        for (r in grid.indices) {
            for (c in grid[r].indices) {
                val t = grid[r][c]
                if (t != null && t.special != SpecialType.RAINBOW_BOMB && t.type == color) {
                    result.add(GridPosition(r, c))
                }
            }
        }
        return result
    }

    private fun mostAbundantColor(grid: Array<Array<CandyTile?>>): CandyType? {
        val counts = mutableMapOf<CandyType, Int>()
        for (row in grid) {
            for (tile in row) {
                if (tile != null && tile.special != SpecialType.RAINBOW_BOMB) {
                    counts[tile.type] = (counts[tile.type] ?: 0) + 1
                }
            }
        }
        return counts.maxByOrNull { it.value }?.key
    }
}
