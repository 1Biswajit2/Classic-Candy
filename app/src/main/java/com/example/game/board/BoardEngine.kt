package com.example.game.board

import com.example.game.model.CandyTile
import com.example.game.model.CandyType
import com.example.game.model.GridPosition
import com.example.game.model.MatchGroup
import com.example.game.model.SpecialType
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * Pure 8x8 board manager handling generation, swaps, gravity, refilling,
 * shuffling, and score calculation. Thread-safe tile IDs and deterministic
 * Random support for unit testing.
 */
class BoardEngine(
    val rows: Int = DEFAULT_ROWS,
    val cols: Int = DEFAULT_COLS,
    private val random: Random = Random.Default
) {
    companion object {
        const val DEFAULT_ROWS = 8
        const val DEFAULT_COLS = 8
        const val BASE_POINTS_PER_CANDY = 60
    }

    private val idCounter = AtomicLong(1L)

    fun nextTileId(): Long = idCounter.getAndIncrement()

    /**
     * Generates a playable 8x8 board with:
     * - No automatic matches on start
     * - At least one valid move guaranteed
     */
    fun generatePlayableBoard(availableTypes: List<CandyType> = CandyType.entries): Array<Array<CandyTile?>> {
        val types = if (availableTypes.size >= 4) availableTypes else CandyType.entries
        var attempts = 0

        while (attempts < 100) {
            val grid = Array(rows) { arrayOfNulls<CandyTile>(cols) }
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val forbidden = mutableSetOf<CandyType>()
                    if (c >= 2) {
                        val t1 = grid[r][c - 1]?.type
                        val t2 = grid[r][c - 2]?.type
                        if (t1 != null && t1 == t2) forbidden.add(t1)
                    }
                    if (r >= 2) {
                        val t1 = grid[r - 1][c]?.type
                        val t2 = grid[r - 2][c]?.type
                        if (t1 != null && t1 == t2) forbidden.add(t1)
                    }
                    val candidates = types.filterNot { it in forbidden }
                    val chosen = candidates[random.nextInt(candidates.size)]
                    grid[r][c] = CandyTile(
                        id = nextTileId(),
                        type = chosen,
                        special = SpecialType.NONE,
                        row = r,
                        col = c
                    )
                }
            }

            if (MatchFinder.findAllMatches(grid).isEmpty() && MatchFinder.findValidMoves(grid).isNotEmpty()) {
                return grid
            }
            attempts++
        }

        // Deterministic guaranteed fallback: inject a valid move into a match-free board
        val fallback = Array(rows) { r ->
            Array<CandyTile?>(cols) { c ->
                val type = types[(r * 2 + c) % types.size]
                CandyTile(nextTileId(), type, SpecialType.NONE, r, c)
            }
        }
        // Create pattern [A, A, B, A] at row 0 so swapping (0,2) and (0,3) makes 3-in-a-row
        val a = types[0]
        val b = types[1]
        fallback[0][0] = CandyTile(nextTileId(), a, SpecialType.NONE, 0, 0)
        fallback[0][1] = CandyTile(nextTileId(), a, SpecialType.NONE, 0, 1)
        fallback[0][2] = CandyTile(nextTileId(), b, SpecialType.NONE, 0, 2)
        fallback[0][3] = CandyTile(nextTileId(), a, SpecialType.NONE, 0, 3)
        return fallback
    }

    fun copyGrid(grid: Array<Array<CandyTile?>>): Array<Array<CandyTile?>> {
        return Array(grid.size) { r ->
            Array(grid[r].size) { c -> grid[r][c] }
        }
    }

    fun swapTiles(
        grid: Array<Array<CandyTile?>>,
        a: GridPosition,
        b: GridPosition
    ): Boolean {
        if (!a.isWithinBounds(rows, cols) || !b.isWithinBounds(rows, cols)) return false
        if (!a.isAdjacentTo(b)) return false
        val tileA = grid[a.row][a.col] ?: return false
        val tileB = grid[b.row][b.col] ?: return false

        grid[a.row][a.col] = tileB.copy(row = a.row, col = a.col)
        grid[b.row][b.col] = tileA.copy(row = b.row, col = b.col)
        return true
    }

    /**
     * Clears matched positions and spawns newly forged special candies at their anchor positions.
     */
    fun clearAndSpawnSpecials(
        grid: Array<Array<CandyTile?>>,
        clearedPositions: Set<GridPosition>,
        matchGroups: List<MatchGroup>
    ): Int {
        var clearedCount = 0
        for (pos in clearedPositions) {
            if (pos.isWithinBounds(rows, cols) && grid[pos.row][pos.col] != null) {
                grid[pos.row][pos.col] = null
                clearedCount++
            }
        }

        // Spawn newly forged special candies
        val usedSpawnCells = mutableSetOf<GridPosition>()
        for (group in matchGroups) {
            val spawnPos = group.spawnPosition
            if (group.spawnSpecial != SpecialType.NONE && spawnPos != null && spawnPos !in usedSpawnCells) {
                usedSpawnCells.add(spawnPos)
                grid[spawnPos.row][spawnPos.col] = CandyTile(
                    id = nextTileId(),
                    type = group.candyType,
                    special = group.spawnSpecial,
                    row = spawnPos.row,
                    col = spawnPos.col
                )
            }
        }
        return clearedCount
    }

    /**
     * Applies downward gravity in every column. Returns true if any tile moved.
     */
    fun applyGravity(grid: Array<Array<CandyTile?>>): Boolean {
        var moved = false
        for (c in 0 until cols) {
            var writeRow = rows - 1
            for (r in rows - 1 downTo 0) {
                val tile = grid[r][c]
                if (tile != null) {
                    if (r != writeRow) {
                        grid[writeRow][c] = tile.copy(row = writeRow, col = c)
                        grid[r][c] = null
                        moved = true
                    }
                    writeRow--
                }
            }
        }
        return moved
    }

    /**
     * Refills all null slots from the top with fresh candies. Returns number of spawned candies.
     */
    fun refillEmptyCells(
        grid: Array<Array<CandyTile?>>,
        availableTypes: List<CandyType> = CandyType.entries
    ): Int {
        val types = if (availableTypes.isNotEmpty()) availableTypes else CandyType.entries
        var spawned = 0
        for (c in 0 until cols) {
            for (r in 0 until rows) {
                if (grid[r][c] == null) {
                    val chosen = types[random.nextInt(types.size)]
                    grid[r][c] = CandyTile(
                        id = nextTileId(),
                        type = chosen,
                        special = SpecialType.NONE,
                        row = r,
                        col = c
                    )
                    spawned++
                }
            }
        }
        return spawned
    }

    /**
     * Shuffles regular candies until there are no automatic matches AND at least one valid move exists.
     */
    fun shuffleBoard(grid: Array<Array<CandyTile?>>): Boolean {
        val regularPositions = mutableListOf<GridPosition>()
        val regularTypes = mutableListOf<CandyType>()

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val tile = grid[r][c]
                if (tile != null && tile.special == SpecialType.NONE) {
                    regularPositions.add(GridPosition(r, c))
                    regularTypes.add(tile.type)
                }
            }
        }

        if (regularPositions.size < 4) return false

        for (attempt in 0 until 60) {
            regularTypes.shuffle(random)
            for (i in regularPositions.indices) {
                val pos = regularPositions[i]
                val existing = grid[pos.row][pos.col] ?: continue
                grid[pos.row][pos.col] = existing.copy(type = regularTypes[i])
            }
            if (MatchFinder.findAllMatches(grid).isEmpty() && MatchFinder.findValidMoves(grid).isNotEmpty()) {
                return true
            }
        }

        // Guaranteed fallback: regenerate regular tiles cleanly while keeping any special tiles
        val fresh = generatePlayableBoard()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val current = grid[r][c]
                if (current == null || current.special == SpecialType.NONE) {
                    grid[r][c] = fresh[r][c]
                }
            }
        }
        return MatchFinder.findValidMoves(grid).isNotEmpty()
    }

    fun calculatePoints(
        clearedCount: Int,
        bonusPoints: Int,
        comboLevel: Int
    ): Int {
        if (clearedCount <= 0 && bonusPoints <= 0) return 0
        val effectiveCombo = comboLevel.coerceAtLeast(1)
        val comboMultiplier = 1.0 + (effectiveCombo - 1) * 0.5
        val base = clearedCount * BASE_POINTS_PER_CANDY + bonusPoints
        return (base * comboMultiplier).toInt()
    }
}
