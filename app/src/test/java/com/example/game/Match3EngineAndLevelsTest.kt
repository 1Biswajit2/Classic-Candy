package com.example.game

import com.example.game.board.BoardEngine
import com.example.game.board.MatchFinder
import com.example.game.board.PowerUpManager
import com.example.game.levels.LevelRepository
import com.example.game.levels.LevelValidator
import com.example.game.model.CandyTile
import com.example.game.model.CandyType
import com.example.game.model.DifficultyTier
import com.example.game.model.GridPosition
import com.example.game.model.MatchShape
import com.example.game.model.SpecialType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class Match3EngineAndLevelsTest {

    private fun emptyGrid(): Array<Array<CandyTile?>> =
        Array(8) { arrayOfNulls(8) }

    private fun filledGrid(defaultType: CandyType = CandyType.BLUE): Array<Array<CandyTile?>> {
        var id = 1L
        return Array(8) { r ->
            Array<CandyTile?>(8) { c ->
                // Non-matching checkerboard pattern by default
                val t = when ((r * 3 + c) % 4) {
                    0 -> CandyType.BLUE
                    1 -> CandyType.GREEN
                    2 -> CandyType.PURPLE
                    else -> CandyType.ORANGE
                }
                CandyTile(id++, if (defaultType == CandyType.BLUE) t else defaultType, SpecialType.NONE, r, c)
            }
        }
    }

    private fun setTile(
        grid: Array<Array<CandyTile?>>,
        r: Int,
        c: Int,
        type: CandyType,
        special: SpecialType = SpecialType.NONE
    ) {
        grid[r][c] = CandyTile(1000L + r * 10L + c, type, special, r, c)
    }

    // --- BOARD TESTS ---

    @Test
    fun `board generation produces 8x8 grid with no initial matches and at least one valid move`() {
        val engine = BoardEngine(random = Random(42))
        repeat(20) {
            val board = engine.generatePlayableBoard()
            assertEquals(8, board.size)
            board.forEach { row ->
                assertEquals(8, row.size)
                row.forEach { tile -> assertNotNull(tile) }
            }
            assertTrue("Initial board must have no automatic matches", MatchFinder.findAllMatches(board).isEmpty())
            assertTrue("Initial board must have at least one valid move", MatchFinder.findValidMoves(board).isNotEmpty())
        }
    }

    // --- MATCH TESTS ---

    @Test
    fun `detects 3 horizontal and 3 vertical matches`() {
        val grid = filledGrid()
        setTile(grid, 0, 1, CandyType.RED)
        setTile(grid, 0, 2, CandyType.RED)
        setTile(grid, 0, 3, CandyType.RED)

        setTile(grid, 4, 6, CandyType.YELLOW)
        setTile(grid, 5, 6, CandyType.YELLOW)
        setTile(grid, 6, 6, CandyType.YELLOW)

        val matches = MatchFinder.findAllMatches(grid)
        assertEquals(2, matches.size)
        assertTrue(matches.any { it.candyType == CandyType.RED && it.shape == MatchShape.LINE_3 && it.cells.size == 3 })
        assertTrue(matches.any { it.candyType == CandyType.YELLOW && it.shape == MatchShape.LINE_3 && it.cells.size == 3 })
    }

    @Test
    fun `detects 4-candy horizontal and vertical matches and spawns striped candies`() {
        val grid = filledGrid()
        for (c in 1..4) setTile(grid, 2, c, CandyType.RED)
        for (r in 3..6) setTile(grid, r, 7, CandyType.YELLOW)

        val matches = MatchFinder.findAllMatches(grid)
        val hMatch = matches.first { it.candyType == CandyType.RED }
        val vMatch = matches.first { it.candyType == CandyType.YELLOW }

        assertEquals(MatchShape.LINE_4_HORIZONTAL, hMatch.shape)
        assertEquals(SpecialType.STRIPED_HORIZONTAL, hMatch.spawnSpecial)
        assertEquals(MatchShape.LINE_4_VERTICAL, vMatch.shape)
        assertEquals(SpecialType.STRIPED_VERTICAL, vMatch.spawnSpecial)
    }

    @Test
    fun `detects 5-candy match and spawns rainbow bomb`() {
        val grid = filledGrid()
        for (c in 1..5) setTile(grid, 3, c, CandyType.RED)

        val matches = MatchFinder.findAllMatches(grid)
        assertEquals(1, matches.size)
        assertEquals(MatchShape.LINE_5, matches[0].shape)
        assertEquals(SpecialType.RAINBOW_BOMB, matches[0].spawnSpecial)
        assertEquals(5, matches[0].cells.size)
    }

    @Test
    fun `detects L-shaped and T-shaped matches and spawns wrapped candy`() {
        val lGrid = filledGrid()
        // L-shape with corner at (2, 2)
        setTile(lGrid, 2, 2, CandyType.RED)
        setTile(lGrid, 2, 3, CandyType.RED)
        setTile(lGrid, 2, 4, CandyType.RED)
        setTile(lGrid, 3, 2, CandyType.RED)
        setTile(lGrid, 4, 2, CandyType.RED)

        val lMatches = MatchFinder.findAllMatches(lGrid)
        assertEquals(1, lMatches.size)
        assertEquals(MatchShape.L_SHAPE, lMatches[0].shape)
        assertEquals(SpecialType.WRAPPED, lMatches[0].spawnSpecial)
        assertEquals(5, lMatches[0].cells.size)

        val tGrid = filledGrid()
        // T-shape centered at (2, 3)
        setTile(tGrid, 2, 2, CandyType.YELLOW)
        setTile(tGrid, 2, 3, CandyType.YELLOW)
        setTile(tGrid, 2, 4, CandyType.YELLOW)
        setTile(tGrid, 3, 3, CandyType.YELLOW)
        setTile(tGrid, 4, 3, CandyType.YELLOW)

        val tMatches = MatchFinder.findAllMatches(tGrid)
        assertEquals(1, tMatches.size)
        assertEquals(MatchShape.T_SHAPE, tMatches[0].shape)
        assertEquals(SpecialType.WRAPPED, tMatches[0].spawnSpecial)
        assertEquals(5, tMatches[0].cells.size)
    }

    @Test
    fun `detects overlapping 5-line plus intersecting run with rainbow bomb priority`() {
        val grid = filledGrid()
        for (c in 1..5) setTile(grid, 4, c, CandyType.RED)
        setTile(grid, 2, 3, CandyType.RED)
        setTile(grid, 3, 3, CandyType.RED)

        val matches = MatchFinder.findAllMatches(grid)
        assertEquals(1, matches.size)
        assertEquals(7, matches[0].cells.size)
        assertEquals(SpecialType.RAINBOW_BOMB, matches[0].spawnSpecial)
    }

    // --- GAMEPLAY TESTS ---

    @Test
    fun `valid swap, invalid swap rejection, reverse swap, gravity, refill, and shuffle`() {
        val engine = BoardEngine(random = Random(99))
        val grid = filledGrid()
        // Setup [RED, RED, YELLOW, RED] on row 0 -> swapping (0,2) and (0,3) is valid
        setTile(grid, 0, 0, CandyType.RED)
        setTile(grid, 0, 1, CandyType.RED)
        setTile(grid, 0, 2, CandyType.YELLOW)
        setTile(grid, 0, 3, CandyType.RED)

        assertTrue(MatchFinder.wouldSwapProduceEffect(grid, GridPosition(0, 2), GridPosition(0, 3)))
        assertFalse(MatchFinder.wouldSwapProduceEffect(grid, GridPosition(7, 0), GridPosition(7, 1)))
        // Non-adjacent swap rejected
        assertFalse(engine.swapTiles(grid, GridPosition(0, 0), GridPosition(0, 2)))

        // Perform valid swap & clear
        assertTrue(engine.swapTiles(grid, GridPosition(0, 2), GridPosition(0, 3)))
        val matches = MatchFinder.findAllMatches(grid)
        assertEquals(1, matches.size)
        val cleared = engine.clearAndSpawnSpecials(grid, matches[0].cells, matches)
        assertEquals(3, cleared)
        assertNull(grid[0][0])

        // Test gravity from mid-column hole
        grid[6][5] = null
        grid[7][5] = null
        val moved = engine.applyGravity(grid)
        assertTrue(moved)
        assertNotNull(grid[7][5])
        assertNull(grid[0][5])

        // Test refill fills all empty cells
        val spawned = engine.refillEmptyCells(grid)
        assertTrue(spawned >= 5)
        for (r in 0..7) for (c in 0..7) assertNotNull(grid[r][c])

        // Test shuffle maintains valid move & zero automatic matches
        assertTrue(engine.shuffleBoard(grid))
        assertTrue(MatchFinder.findAllMatches(grid).isEmpty())
        assertTrue(MatchFinder.findValidMoves(grid).isNotEmpty())
    }

    // --- POWER-UP & SPECIAL COMBINATION TESTS ---

    @Test
    fun `striped, wrapped, rainbow bomb, hammer, and special combinations clear exact expected areas`() {
        val grid = filledGrid()

        // 1. Striped horizontal clears full row 3 (8 cells)
        setTile(grid, 3, 4, CandyType.RED, SpecialType.STRIPED_HORIZONTAL)
        val hRes = PowerUpManager.expandClearsWithSpecials(grid, setOf(GridPosition(3, 4)))
        assertEquals(8, hRes.clearedPositions.size)
        assertTrue((0..7).all { GridPosition(3, it) in hRes.clearedPositions })

        // 2. Wrapped clears 3x3 = 9 cells around (4,4)
        val wGrid = filledGrid()
        setTile(wGrid, 4, 4, CandyType.RED, SpecialType.WRAPPED)
        val wRes = PowerUpManager.expandClearsWithSpecials(wGrid, setOf(GridPosition(4, 4)))
        assertEquals(9, wRes.clearedPositions.size)

        // 3. Rainbow + Regular clears all candies of that color
        val rGrid = filledGrid()
        setTile(rGrid, 2, 2, CandyType.RED, SpecialType.RAINBOW_BOMB)
        setTile(rGrid, 2, 3, CandyType.YELLOW, SpecialType.NONE)
        setTile(rGrid, 5, 5, CandyType.YELLOW, SpecialType.NONE)
        val rRes = PowerUpManager.resolveSpecialSwap(rGrid, GridPosition(2, 2), GridPosition(2, 3))
        assertTrue(GridPosition(2, 2) in rRes.clearedPositions)
        assertTrue(GridPosition(2, 3) in rRes.clearedPositions)
        assertTrue(GridPosition(5, 5) in rRes.clearedPositions)

        // 4. Rainbow + Rainbow clears entire 8x8 = 64 cells
        val rrGrid = filledGrid()
        setTile(rrGrid, 1, 1, CandyType.RED, SpecialType.RAINBOW_BOMB)
        setTile(rrGrid, 1, 2, CandyType.BLUE, SpecialType.RAINBOW_BOMB)
        val rrRes = PowerUpManager.resolveSpecialSwap(rrGrid, GridPosition(1, 1), GridPosition(1, 2))
        assertEquals(64, rrRes.clearedPositions.size)

        // 5. Striped + Striped clears full row + full col = 15 cells
        val ssGrid = filledGrid()
        setTile(ssGrid, 4, 3, CandyType.RED, SpecialType.STRIPED_HORIZONTAL)
        setTile(ssGrid, 4, 4, CandyType.BLUE, SpecialType.STRIPED_VERTICAL)
        val ssRes = PowerUpManager.resolveSpecialSwap(ssGrid, GridPosition(4, 3), GridPosition(4, 4))
        assertEquals(15, ssRes.clearedPositions.size)

        // 6. Wrapped + Wrapped clears 5x5 = 25 cells around (4,4)
        val wwGrid = filledGrid()
        setTile(wwGrid, 4, 3, CandyType.RED, SpecialType.WRAPPED)
        setTile(wwGrid, 4, 4, CandyType.BLUE, SpecialType.WRAPPED)
        val wwRes = PowerUpManager.resolveSpecialSwap(wwGrid, GridPosition(4, 3), GridPosition(4, 4))
        assertEquals(25, wwRes.clearedPositions.size)

        // 7. Hammer removes single targeted candy
        val hGrid = filledGrid()
        val hamRes = PowerUpManager.resolveHammerBooster(hGrid, GridPosition(0, 0))
        assertEquals(setOf(GridPosition(0, 0)), hamRes.clearedPositions)
    }

    // --- 500 LEVELS & PROGRESSION VALIDATION TESTS ---

    @Test
    fun `all 500 levels pass automated validation and difficulty progression tiers`() {
        val repo = LevelRepository()
        val allLevels = repo.getAllLevels()
        assertEquals(500, allLevels.size)

        val report = LevelValidator.validateAll(allLevels, 500)
        assertTrue("Level validation errors: ${report.errors}", report.isValid)

        assertEquals(DifficultyTier.BEGINNER, repo.getLevel(1).difficulty)
        assertEquals(DifficultyTier.BEGINNER, repo.getLevel(50).difficulty)
        assertEquals(DifficultyTier.EASY, repo.getLevel(51).difficulty)
        assertEquals(DifficultyTier.EASY, repo.getLevel(150).difficulty)
        assertEquals(DifficultyTier.NORMAL, repo.getLevel(151).difficulty)
        assertEquals(DifficultyTier.NORMAL, repo.getLevel(250).difficulty)
        assertEquals(DifficultyTier.HARD, repo.getLevel(251).difficulty)
        assertEquals(DifficultyTier.HARD, repo.getLevel(350).difficulty)
        assertEquals(DifficultyTier.EXPERT, repo.getLevel(351).difficulty)
        assertEquals(DifficultyTier.EXPERT, repo.getLevel(450).difficulty)
        assertEquals(DifficultyTier.MASTER, repo.getLevel(451).difficulty)
        assertEquals(DifficultyTier.MASTER, repo.getLevel(500).difficulty)

        // Star calculation verification
        val lvl1 = repo.getLevel(1)
        assertEquals(0, lvl1.calculateStars(lvl1.starOneScore - 1))
        assertEquals(1, lvl1.calculateStars(lvl1.starOneScore))
        assertEquals(2, lvl1.calculateStars(lvl1.starTwoScore))
        assertEquals(3, lvl1.calculateStars(lvl1.starThreeScore))
    }

    @Test
    fun `score calculation applies combo multiplier properly`() {
        val engine = BoardEngine()
        val c1 = engine.calculatePoints(clearedCount = 3, bonusPoints = 0, comboLevel = 1)
        val c2 = engine.calculatePoints(clearedCount = 3, bonusPoints = 0, comboLevel = 2)
        val c3 = engine.calculatePoints(clearedCount = 3, bonusPoints = 0, comboLevel = 3)
        assertEquals(180, c1)
        assertEquals(270, c2)
        assertEquals(360, c3)
    }
}
