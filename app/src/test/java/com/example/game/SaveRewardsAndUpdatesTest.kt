package com.example.game

import com.example.game.levels.LevelRepository
import com.example.game.model.BoosterType
import com.example.game.rewards.DailyClaimResult
import com.example.game.rewards.DailyRewardManager
import com.example.game.save.LevelProgress
import com.example.game.save.PlayerSaveData
import com.example.game.save.SaveLoadOutcome
import com.example.game.save.SaveManager
import com.example.game.updates.ContentApplyResult
import com.example.game.updates.ContentUpdateManager
import com.example.game.updates.DownloadVerificationResult
import com.example.game.updates.UpdateCheckResult
import com.example.game.updates.UpdateManager
import com.example.game.updates.UpdateTransport
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.security.MessageDigest

class SaveRewardsAndUpdatesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // --- SAVE, CORRUPTION RECOVERY, BACKUP & MIGRATION TESTS ---

    @Test
    fun `saves and loads player progress accurately`() {
        val dir = tempFolder.newFolder("save_basic")
        val manager = SaveManager(dir)

        val saveData = PlayerSaveData(
            playerId = "player-abc-123",
            unlockedLevel = 14,
            completedLevels = mapOf(
                1 to LevelProgress(1, 2400, 3),
                2 to LevelProgress(2, 1950, 2)
            ),
            totalCoins = 875,
            boosterInventory = mapOf(
                BoosterType.HAMMER to 5,
                BoosterType.RAINBOW_BOMB to 2
            ),
            soundEnabled = false,
            musicEnabled = true,
            musicVolume = 0.42f,
            soundVolume = 0.91f,
            tutorialCompleted = true,
            currentContentVersion = 3
        )

        assertTrue(manager.save(saveData))
        val outcome = manager.load()
        assertTrue(outcome is SaveLoadOutcome.Loaded)
        val loaded = (outcome as SaveLoadOutcome.Loaded).data
        assertEquals("player-abc-123", loaded.playerId)
        assertEquals(14, loaded.unlockedLevel)
        assertEquals(875, loaded.totalCoins)
        assertEquals(2400, loaded.completedLevels[1]?.bestScore)
        assertEquals(3, loaded.completedLevels[1]?.starsEarned)
        assertEquals(5, loaded.boosterInventory[BoosterType.HAMMER])
        assertFalse(loaded.soundEnabled)
        assertTrue(loaded.musicEnabled)
        assertEquals(0.42f, loaded.musicVolume, 0.001f)
        assertEquals(0.91f, loaded.soundVolume, 0.001f)
        assertEquals(3, loaded.currentContentVersion)
    }

    @Test
    fun `recovers automatically from corrupted primary save using backup`() {
        val dir = tempFolder.newFolder("save_corrupt")
        val manager = SaveManager(dir)

        val validSave = PlayerSaveData(
            playerId = "recover-me",
            unlockedLevel = 25,
            totalCoins = 1200
        )
        assertTrue(manager.save(validSave))
        // Save a second time so backup definitely mirrors valid save
        assertTrue(manager.save(validSave.copy(totalCoins = 1350)))

        // Corrupt primary save file intentionally
        val primaryFile = File(dir, SaveManager.PRIMARY_FILE_NAME)
        primaryFile.writeText("{ corrupted_json !!!", Charsets.UTF_8)

        val outcome = manager.load()
        assertTrue("Should recover from backup", outcome is SaveLoadOutcome.RecoveredFromBackup)
        val recovered = (outcome as SaveLoadOutcome.RecoveredFromBackup).data
        assertEquals("recover-me", recovered.playerId)
        assertEquals(25, recovered.unlockedLevel)
    }

    @Test
    fun `manual backup and restore preserves earlier snapshot`() {
        val dir = tempFolder.newFolder("save_manual_backup")
        val manager = SaveManager(dir)

        val snapshot = PlayerSaveData(playerId = "backup-player", unlockedLevel = 42, totalCoins = 999)
        assertTrue(manager.save(snapshot))
        assertTrue(manager.createManualBackup(snapshot))
        assertTrue(manager.hasBackupAvailable())

        // Overwrite primary with different state
        assertTrue(manager.save(snapshot.copy(totalCoins = 10)))

        val restored = manager.restoreManualBackup()
        assertNotNull(restored)
        assertEquals(999, restored!!.totalCoins)
        assertEquals(42, restored.unlockedLevel)
    }

    @Test
    fun `migrates legacy v1 save format to v2 without losing progress`() {
        val dir = tempFolder.newFolder("save_migrate")
        val manager = SaveManager(dir)

        val legacyV1Json = """
            {
              "schemaVersion": 1,
              "playerId": "legacy-user-01",
              "unlockedLevel": 18,
              "totalCoins": 640,
              "soundEnabled": true,
              "musicEnabled": false,
              "bestScores": { "1": 3100, "2": 4200 },
              "stars": { "1": 3, "2": 2 }
            }
        """.trimIndent()
        File(dir, SaveManager.PRIMARY_FILE_NAME).writeText(legacyV1Json, Charsets.UTF_8)

        val outcome = manager.load()
        assertTrue(outcome is SaveLoadOutcome.Loaded)
        val loadedOutcome = outcome as SaveLoadOutcome.Loaded
        assertEquals(1, loadedOutcome.migratedFromVersion)
        assertEquals(PlayerSaveData.CURRENT_SCHEMA_VERSION, loadedOutcome.data.schemaVersion)
        assertEquals("legacy-user-01", loadedOutcome.data.playerId)
        assertEquals(18, loadedOutcome.data.unlockedLevel)
        assertEquals(640, loadedOutcome.data.totalCoins)
        assertEquals(3100, loadedOutcome.data.completedLevels[1]?.bestScore)
        assertEquals(2, loadedOutcome.data.completedLevels[2]?.starsEarned)
    }

    // --- DAILY REWARD TESTS ---

    @Test
    fun `daily rewards pay exact 7-day schedule, block duplicate claims, work offline, and reset cycle`() {
        var currentDay = 20_000L
        val rewardMgr = DailyRewardManager(epochDayProvider = { currentDay })
        var save = PlayerSaveData(totalCoins = 0, boosterInventory = emptyMap())

        // Day 1: 100 Coins
        val r1 = rewardMgr.claimTodayReward(save)
        assertTrue(r1 is DailyClaimResult.Claimed)
        save = (r1 as DailyClaimResult.Claimed).updatedSave
        assertEquals(100, save.totalCoins)

        // Duplicate claim on same day blocked
        val dup = rewardMgr.claimTodayReward(save)
        assertTrue(dup is DailyClaimResult.AlreadyClaimedToday)
        assertEquals(100, save.totalCoins)

        // Day 2: +150 Coins
        currentDay += 1
        save = (rewardMgr.claimTodayReward(save) as DailyClaimResult.Claimed).updatedSave
        assertEquals(250, save.totalCoins)

        // Day 3: Hammer Booster
        currentDay += 1
        save = (rewardMgr.claimTodayReward(save) as DailyClaimResult.Claimed).updatedSave
        assertEquals(1, save.boosterInventory[BoosterType.HAMMER])

        // Day 4 (simulate 3 days offline gap — player is NOT punished!)
        currentDay += 3
        save = (rewardMgr.claimTodayReward(save) as DailyClaimResult.Claimed).updatedSave
        assertEquals(450, save.totalCoins)

        // Day 5: Two Boosters (Striped + Wrapped)
        currentDay += 1
        save = (rewardMgr.claimTodayReward(save) as DailyClaimResult.Claimed).updatedSave
        assertEquals(1, save.boosterInventory[BoosterType.STRIPED_CANDY])
        assertEquals(1, save.boosterInventory[BoosterType.WRAPPED_CANDY])

        // Day 6: +300 Coins
        currentDay += 1
        save = (rewardMgr.claimTodayReward(save) as DailyClaimResult.Claimed).updatedSave
        assertEquals(750, save.totalCoins)

        // Day 7: Rainbow Booster
        currentDay += 1
        save = (rewardMgr.claimTodayReward(save) as DailyClaimResult.Claimed).updatedSave
        assertEquals(1, save.boosterInventory[BoosterType.RAINBOW_BOMB])

        // Next day resets cleanly back to Day 1 (+100 Coins)
        currentDay += 1
        val cycle2Day1 = rewardMgr.claimTodayReward(save) as DailyClaimResult.Claimed
        assertEquals(1, cycle2Day1.reward.day)
        assertEquals(850, cycle2Day1.updatedSave.totalCoins)
    }

    // --- UPDATE & MONTHLY CONTENT UPDATE TESTS ---

    @Test
    fun `update manager handles up-to-date, optional, mandatory, and server unavailable scenarios`() = runTest {
        val cacheDir = tempFolder.newFolder("upd_cache")

        // 1. Up to date
        val upToDateMgr = UpdateManager(
            transport = FakeTransport(
                manifestJson = """{"version":"1.0.0","minimumSupportedVersion":"1.0.0","contentVersion":1,"releaseDate":"2026-12-01","mandatory":false,"description":"Current"}"""
            ),
            cacheDir = cacheDir
        )
        assertTrue(upToDateMgr.checkForUpdates("1.0.0", 1) is UpdateCheckResult.UpToDate)

        // 2. Optional update
        val optionalMgr = UpdateManager(
            transport = FakeTransport(
                manifestJson = """{"version":"1.1.0","minimumSupportedVersion":"1.0.0","contentVersion":2,"releaseDate":"2026-12-31","mandatory":false,"description":"New levels"}"""
            ),
            cacheDir = cacheDir
        )
        val opt = optionalMgr.checkForUpdates("1.0.0", 1)
        assertTrue(opt is UpdateCheckResult.OptionalUpdateAvailable)
        assertEquals("1.1.0", (opt as UpdateCheckResult.OptionalUpdateAvailable).manifest.version)

        // 3. Mandatory update (via minimumSupportedVersion)
        val mandatoryMgr = UpdateManager(
            transport = FakeTransport(
                manifestJson = """{"version":"2.0.0","minimumSupportedVersion":"1.5.0","contentVersion":3,"releaseDate":"2026-12-31","mandatory":true,"description":"Security fix"}"""
            ),
            cacheDir = cacheDir
        )
        assertTrue(mandatoryMgr.checkForUpdates("1.0.0", 1) is UpdateCheckResult.MandatoryUpdateRequired)

        // 4. Server unavailable falls back safely without throwing
        val offlineMgr = UpdateManager(
            transport = FakeTransport(throwOnFetch = IOException("No network")),
            cacheDir = cacheDir
        )
        assertTrue(offlineMgr.checkForUpdates("1.0.0", 1) is UpdateCheckResult.ServerUnavailable)
    }

    @Test
    fun `update download verifies SHA-256 checksum and cleans up interrupted or invalid files`() = runTest {
        val cacheDir = tempFolder.newFolder("dl_cache")
        val payload = "verified-monthly-pack-payload".toByteArray()
        val goodSha = sha256(payload)

        // Good download + valid checksum
        val okMgr = UpdateManager(transport = FakeTransport(downloadBytes = payload), cacheDir = cacheDir)
        val okRes = okMgr.downloadAndVerifyUpdate("https://updates.example/pack.json", goodSha, "pack.json")
        assertTrue(okRes is DownloadVerificationResult.Success)

        // Invalid checksum rejected & file cleaned up
        val badRes = okMgr.downloadAndVerifyUpdate("https://updates.example/pack.json", "0000deadbeef", "bad_pack.json")
        assertTrue(badRes is DownloadVerificationResult.ChecksumMismatch)
        assertFalse(File(cacheDir, "bad_pack.json.part").exists())

        // Interrupted download handled cleanly
        val interruptedMgr = UpdateManager(
            transport = FakeTransport(throwOnDownload = IOException("Connection reset")),
            cacheDir = cacheDir
        )
        val intRes = interruptedMgr.downloadAndVerifyUpdate("https://updates.example/pack.json", goodSha, "int_pack.json")
        assertTrue(intRes is DownloadVerificationResult.Failed)
        assertFalse(File(cacheDir, "int_pack.json.part").exists())
    }

    @Test
    fun `monthly content update appends validated levels while preserving existing player progress`() = runTest {
        val cacheDir = tempFolder.newFolder("content_cache")
        val repo = LevelRepository()
        val packJson = """
            {
              "contentVersion": 2,
              "eventTitle": "Winter Frost Festival",
              "extraLevels": [
                {
                  "levelId": 501,
                  "chapterName": "Frost Festival",
                  "targetScore": 15000,
                  "maxMoves": 22,
                  "starTwoScore": 21000,
                  "starThreeScore": 28000,
                  "candyVarietyCount": 6,
                  "coinReward": 200
                }
              ]
            }
        """.trimIndent()
        val packBytes = packJson.toByteArray(Charsets.UTF_8)
        val packSha = sha256(packBytes)

        val manifestJson = """
            {
              "version": "1.0.0",
              "minimumSupportedVersion": "1.0.0",
              "contentVersion": 2,
              "releaseDate": "2026-12-31",
              "mandatory": false,
              "description": "Monthly Winter Content Pack",
              "contentPackUrl": "https://updates.example/content_v2.json",
              "contentPackSha256": "$packSha"
            }
        """.trimIndent()

        val updMgr = UpdateManager(
            transport = FakeTransport(manifestJson = manifestJson, downloadBytes = packBytes),
            cacheDir = cacheDir
        )
        val check = updMgr.checkForUpdates("1.0.0", 1)
        assertTrue(check is UpdateCheckResult.ContentUpdateAvailable)

        val existingProgress = PlayerSaveData(
            playerId = "keep-my-data",
            unlockedLevel = 77,
            totalCoins = 2500,
            completedLevels = mapOf(76 to LevelProgress(76, 12340, 3)),
            currentContentVersion = 1
        )

        val contentMgr = ContentUpdateManager(repo, updMgr)
        val applied = contentMgr.downloadAndApplyContentPack(
            manifest = (check as UpdateCheckResult.ContentUpdateAvailable).manifest,
            currentSave = existingProgress
        )
        assertTrue(applied is ContentApplyResult.Applied)
        val result = applied as ContentApplyResult.Applied
        assertEquals(2, result.newContentVersion)
        assertEquals(1, result.addedLevelsCount)
        assertEquals(501, repo.getTotalLevelCount())
        // Existing player progress must remain completely intact
        assertEquals("keep-my-data", result.updatedSave.playerId)
        assertEquals(77, result.updatedSave.unlockedLevel)
        assertEquals(2500, result.updatedSave.totalCoins)
        assertEquals(12340, result.updatedSave.completedLevels[76]?.bestScore)
    }

    private fun sha256(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private class FakeTransport(
        private val manifestJson: String = "",
        private val downloadBytes: ByteArray = ByteArray(0),
        private val throwOnFetch: Exception? = null,
        private val throwOnDownload: Exception? = null
    ) : UpdateTransport {
        override suspend fun fetchText(httpsUrl: String): String {
            throwOnFetch?.let { throw it }
            return manifestJson
        }

        override suspend fun downloadBytes(httpsUrl: String, destination: File, onProgress: (Float) -> Unit) {
            throwOnDownload?.let {
                destination.writeText("partial")
                throw it
            }
            destination.writeBytes(downloadBytes)
            onProgress(1f)
        }
    }
}
