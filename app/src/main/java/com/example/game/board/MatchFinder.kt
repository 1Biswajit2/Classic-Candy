package com.example.game.board

import com.example.game.model.CandyTile
import com.example.game.model.CandyType
import com.example.game.model.GridPosition
import com.example.game.model.MatchGroup
import com.example.game.model.MatchShape
import com.example.game.model.SpecialType

/**
 * Pure, deterministic match detector for an 8x8 Match-3 grid.
 * Handles horizontal, vertical, 4-in-a-row, 5-in-a-row, L-shape, T-shape,
 * and overlapping cluster detection with strict priority rules.
 */
object MatchFinder {

    data class LineRun(
        val cells: List<GridPosition>,
        val candyType: CandyType,
        val isHorizontal: Boolean
    )

    fun findAllMatches(
        grid: Array<Array<CandyTile?>>,
        preferredSpawnPositions: Set<GridPosition> = emptySet()
    ): List<MatchGroup> {
        val rows = grid.size
        if (rows == 0) return emptyList()
        val cols = grid[0].size

        val runs = mutableListOf<LineRun>()

        // Horizontal runs
        for (r in 0 until rows) {
            var c = 0
            while (c < cols) {
                val tile = grid[r][c]
                if (tile == null || tile.special == SpecialType.RAINBOW_BOMB) {
                    c++
                    continue
                }
                val startC = c
                while (c + 1 < cols) {
                    val next = grid[r][c + 1]
                    if (next != null && next.special != SpecialType.RAINBOW_BOMB && next.type == tile.type) {
                        c++
                    } else {
                        break
                    }
                }
                val length = c - startC + 1
                if (length >= 3) {
                    val cells = (startC..c).map { GridPosition(r, it) }
                    runs.add(LineRun(cells, tile.type, isHorizontal = true))
                }
                c++
            }
        }

        // Vertical runs
        for (c in 0 until cols) {
            var r = 0
            while (r < rows) {
                val tile = grid[r][c]
                if (tile == null || tile.special == SpecialType.RAINBOW_BOMB) {
                    r++
                    continue
                }
                val startR = r
                while (r + 1 < rows) {
                    val next = grid[r + 1][c]
                    if (next != null && next.special != SpecialType.RAINBOW_BOMB && next.type == tile.type) {
                        r++
                    } else {
                        break
                    }
                }
                val length = r - startR + 1
                if (length >= 3) {
                    val cells = (startR..r).map { GridPosition(it, c) }
                    runs.add(LineRun(cells, tile.type, isHorizontal = false))
                }
                r++
            }
        }

        if (runs.isEmpty()) return emptyList()

        // Merge overlapping runs of the same CandyType via connected components
        val visited = BooleanArray(runs.size)
        val groups = mutableListOf<MatchGroup>()

        for (i in runs.indices) {
            if (visited[i]) continue
            val clusterRuns = mutableListOf<LineRun>()
            val queue = ArrayDeque<Int>()
            queue.add(i)
            visited[i] = true

            while (queue.isNotEmpty()) {
                val idx = queue.removeFirst()
                val current = runs[idx]
                clusterRuns.add(current)
                val currentSet = current.cells.toSet()

                for (j in runs.indices) {
                    if (!visited[j] && runs[j].candyType == current.candyType) {
                        if (runs[j].cells.any { it in currentSet }) {
                            visited[j] = true
                            queue.add(j)
                        }
                    }
                }
            }

            groups.add(classifyCluster(clusterRuns, preferredSpawnPositions))
        }

        return groups
    }

    private fun classifyCluster(
        clusterRuns: List<LineRun>,
        preferredSpawnPositions: Set<GridPosition>
    ): MatchGroup {
        val candyType = clusterRuns.first().candyType
        val allCells = clusterRuns.flatMap { it.cells }.toSet()
        val horizontalRuns = clusterRuns.filter { it.isHorizontal }
        val verticalRuns = clusterRuns.filter { !it.isHorizontal }

        val maxH = horizontalRuns.maxOfOrNull { it.cells.size } ?: 0
        val maxV = verticalRuns.maxOfOrNull { it.cells.size } ?: 0
        val maxLine = maxOf(maxH, maxV)

        // Find intersection cells (present in both an H run and a V run)
        val hCells = horizontalRuns.flatMap { it.cells }.toSet()
        val vCells = verticalRuns.flatMap { it.cells }.toSet()
        val intersections = hCells.intersect(vCells)

        val shape: MatchShape
        val spawnSpecial: SpecialType

        when {
            maxLine >= 5 -> {
                shape = MatchShape.LINE_5
                spawnSpecial = SpecialType.RAINBOW_BOMB
            }
            horizontalRuns.isNotEmpty() && verticalRuns.isNotEmpty() -> {
                shape = determineIntersectionShape(horizontalRuns, verticalRuns, intersections)
                spawnSpecial = SpecialType.WRAPPED
            }
            maxH == 4 -> {
                shape = MatchShape.LINE_4_HORIZONTAL
                spawnSpecial = SpecialType.STRIPED_HORIZONTAL
            }
            maxV == 4 -> {
                shape = MatchShape.LINE_4_VERTICAL
                spawnSpecial = SpecialType.STRIPED_VERTICAL
            }
            clusterRuns.size > 1 -> {
                shape = MatchShape.OVERLAPPING
                spawnSpecial = SpecialType.WRAPPED
            }
            else -> {
                shape = MatchShape.LINE_3
                spawnSpecial = SpecialType.NONE
            }
        }

        val spawnPosition = if (spawnSpecial != SpecialType.NONE) {
            preferredSpawnPositions.firstOrNull { it in allCells }
                ?: intersections.firstOrNull()
                ?: clusterRuns.maxByOrNull { it.cells.size }?.cells?.let { it[it.size / 2] }
                ?: allCells.first()
        } else {
            null
        }

        return MatchGroup(
            cells = allCells,
            candyType = candyType,
            shape = shape,
            spawnSpecial = spawnSpecial,
            spawnPosition = spawnPosition
        )
    }

    private fun determineIntersectionShape(
        horizontalRuns: List<LineRun>,
        verticalRuns: List<LineRun>,
        intersections: Set<GridPosition>
    ): MatchShape {
        if (horizontalRuns.size == 1 && verticalRuns.size == 1 && intersections.size == 1) {
            val pivot = intersections.first()
            val hRun = horizontalRuns.first().cells
            val vRun = verticalRuns.first().cells
            val pivotIsHEnd = pivot == hRun.first() || pivot == hRun.last()
            val pivotIsVEnd = pivot == vRun.first() || pivot == vRun.last()
            return if (pivotIsHEnd && pivotIsVEnd) {
                MatchShape.L_SHAPE
            } else {
                MatchShape.T_SHAPE
            }
        }
        return MatchShape.OVERLAPPING
    }

    fun isSpecialSwap(a: CandyTile?, b: CandyTile?): Boolean {
        if (a == null || b == null) return false
        if (a.special == SpecialType.RAINBOW_BOMB || b.special == SpecialType.RAINBOW_BOMB) {
            return true
        }
        return a.special != SpecialType.NONE && b.special != SpecialType.NONE
    }

    fun findValidMoves(grid: Array<Array<CandyTile?>>): List<Pair<GridPosition, GridPosition>> {
        val rows = grid.size
        if (rows == 0) return emptyList()
        val cols = grid[0].size
        val validMoves = mutableListOf<Pair<GridPosition, GridPosition>>()

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val p1 = GridPosition(r, c)
                val t1 = grid[r][c] ?: continue

                // Check right neighbor
                if (c + 1 < cols) {
                    val p2 = GridPosition(r, c + 1)
                    val t2 = grid[r][c + 1]
                    if (t2 != null && wouldSwapProduceEffect(grid, p1, p2)) {
                        validMoves.add(p1 to p2)
                    }
                }
                // Check bottom neighbor
                if (r + 1 < rows) {
                    val p2 = GridPosition(r + 1, c)
                    val t2 = grid[r + 1][c]
                    if (t2 != null && wouldSwapProduceEffect(grid, p1, p2)) {
                        validMoves.add(p1 to p2)
                    }
                }
            }
        }
        return validMoves
    }

    fun wouldSwapProduceEffect(
        grid: Array<Array<CandyTile?>>,
        a: GridPosition,
        b: GridPosition
    ): Boolean {
        if (!a.isAdjacentTo(b)) return false
        val t1 = grid[a.row][a.col] ?: return false
        val t2 = grid[b.row][b.col] ?: return false

        if (isSpecialSwap(t1, t2)) return true

        // Temporarily swap in-place and test
        grid[a.row][a.col] = t2.copy(row = a.row, col = a.col)
        grid[b.row][b.col] = t1.copy(row = b.row, col = b.col)
        val hasMatch = hasLocalMatchAt(grid, a) || hasLocalMatchAt(grid, b)
        // Restore
        grid[a.row][a.col] = t1
        grid[b.row][b.col] = t2
        return hasMatch
    }

    private fun hasLocalMatchAt(grid: Array<Array<CandyTile?>>, pos: GridPosition): Boolean {
        val rows = grid.size
        val cols = grid[0].size
        val tile = grid[pos.row][pos.col] ?: return false
        if (tile.special == SpecialType.RAINBOW_BOMB) return false
        val type = tile.type

        var hCount = 1
        var c = pos.col - 1
        while (c >= 0 && grid[pos.row][c]?.let { it.special != SpecialType.RAINBOW_BOMB && it.type == type } == true) {
            hCount++
            c--
        }
        c = pos.col + 1
        while (c < cols && grid[pos.row][c]?.let { it.special != SpecialType.RAINBOW_BOMB && it.type == type } == true) {
            hCount++
            c++
        }
        if (hCount >= 3) return true

        var vCount = 1
        var r = pos.row - 1
        while (r >= 0 && grid[r][pos.col]?.let { it.special != SpecialType.RAINBOW_BOMB && it.type == type } == true) {
            vCount++
            r--
        }
        r = pos.row + 1
        while (r < rows && grid[r][pos.col]?.let { it.special != SpecialType.RAINBOW_BOMB && it.type == type } == true) {
            vCount++
            r++
        }
        return vCount >= 3
    }
}
