package com.example.game.save

import com.example.game.diagnostics.ErrorHandler
import com.example.game.diagnostics.ErrorSeverity
import com.example.game.model.BoosterType
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * Reliable, versioned JSON save manager featuring:
 * - SHA-256 payload integrity checksum
 * - Safe temporary file write + atomic rename
 * - Automatic backup of last valid save
 * - Automatic recovery from corrupted primary save
 * - Safe schema migration (v1 -> v2) without resetting player progress
 */
class SaveManager(
    private val saveDir: File,
    private val errorHandler: ErrorHandler = ErrorHandler
) {
    companion object {
        const val PRIMARY_FILE_NAME = "classic_candy_save.json"
        const val BACKUP_FILE_NAME = "classic_candy_save.bak.json"
        const val TEMP_FILE_NAME = "classic_candy_save.tmp"
        const val MANUAL_BACKUP_FILE_NAME = "classic_candy_manual_backup.json"

        private val moshi: Moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        private val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        private val mapAdapter = moshi.adapter<Map<String, Any?>>(mapType)
    }

    private val primaryFile: File get() = File(saveDir, PRIMARY_FILE_NAME)
    private val backupFile: File get() = File(saveDir, BACKUP_FILE_NAME)
    private val tempFile: File get() = File(saveDir, TEMP_FILE_NAME)
    private val manualBackupFile: File get() = File(saveDir, MANUAL_BACKUP_FILE_NAME)

    @Synchronized
    fun save(data: PlayerSaveData): Boolean {
        return try {
            if (!saveDir.exists()) {
                saveDir.mkdirs()
            }
            val validated = sanitizeAndValidate(data)
            val envelopeJson = serializeEnvelope(validated)

            // 1. Write to temporary file and force disk sync
            FileOutputStream(tempFile).use { fos ->
                fos.write(envelopeJson.toByteArray(Charsets.UTF_8))
                fos.flush()
                try {
                    fos.fd.sync()
                } catch (_: Exception) {
                    // Some filesystems may not support fd.sync()
                }
            }

            // 2. Preserve existing valid primary save as backup before replacing
            if (primaryFile.exists() && isFileValid(primaryFile)) {
                primaryFile.copyTo(backupFile, overwrite = true)
            }

            // 3. Atomic replacement (rename temp -> primary)
            if (primaryFile.exists() && !tempFile.renameTo(primaryFile)) {
                tempFile.copyTo(primaryFile, overwrite = true)
                tempFile.delete()
            } else if (!primaryFile.exists()) {
                if (!tempFile.renameTo(primaryFile)) {
                    tempFile.copyTo(primaryFile, overwrite = true)
                    tempFile.delete()
                }
            }

            // Ensure backup always exists after first successful save
            if (!backupFile.exists() && primaryFile.exists()) {
                primaryFile.copyTo(backupFile, overwrite = true)
            }
            true
        } catch (e: Exception) {
            errorHandler.reportError(
                category = "SaveManager",
                message = "Failed to save player progress: ${e.message}",
                throwable = e,
                severity = ErrorSeverity.ERROR
            )
            false
        }
    }

    @Synchronized
    fun load(): SaveLoadOutcome {
        if (primaryFile.exists()) {
            val primaryResult = parseAndValidateFile(primaryFile)
            if (primaryResult != null) {
                val (data, migratedFrom) = primaryResult
                if (migratedFrom != null) {
                    save(data)
                }
                return SaveLoadOutcome.Loaded(data, migratedFrom)
            } else {
                errorHandler.reportError(
                    category = "SaveManager",
                    message = "Primary save file failed integrity check; attempting backup recovery.",
                    severity = ErrorSeverity.WARNING
                )
            }
        }

        if (backupFile.exists()) {
            val backupResult = parseAndValidateFile(backupFile)
            if (backupResult != null) {
                val (data, _) = backupResult
                save(data)
                return SaveLoadOutcome.RecoveredFromBackup(
                    data = data,
                    reason = "Primary save was corrupted or unreadable; restored from automatic backup."
                )
            }
        }

        if (manualBackupFile.exists()) {
            val manualResult = parseAndValidateFile(manualBackupFile)
            if (manualResult != null) {
                val (data, _) = manualResult
                save(data)
                return SaveLoadOutcome.RecoveredFromBackup(
                    data = data,
                    reason = "Restored progress from manual recovery snapshot."
                )
            }
        }

        val fresh = PlayerSaveData()
        save(fresh)
        val note = if (primaryFile.exists() || backupFile.exists()) {
            "Save files could not be recovered; initialized clean profile."
        } else {
            null
        }
        return SaveLoadOutcome.CreatedFresh(fresh, note)
    }

    @Synchronized
    fun createManualBackup(currentData: PlayerSaveData): Boolean {
        return try {
            if (!saveDir.exists()) saveDir.mkdirs()
            val envelopeJson = serializeEnvelope(sanitizeAndValidate(currentData))
            manualBackupFile.writeText(envelopeJson, Charsets.UTF_8)
            true
        } catch (e: Exception) {
            errorHandler.reportError("SaveManager", "Manual backup failed: ${e.message}", e)
            false
        }
    }

    @Synchronized
    fun restoreManualBackup(): PlayerSaveData? {
        val source = when {
            manualBackupFile.exists() -> manualBackupFile
            backupFile.exists() -> backupFile
            else -> return null
        }
        val parsed = parseAndValidateFile(source) ?: return null
        save(parsed.first)
        return parsed.first
    }

    fun hasBackupAvailable(): Boolean {
        return (manualBackupFile.exists() && isFileValid(manualBackupFile)) ||
            (backupFile.exists() && isFileValid(backupFile))
    }

    private fun isFileValid(file: File): Boolean = parseAndValidateFile(file) != null

    private fun parseAndValidateFile(file: File): Pair<PlayerSaveData, Int?>? {
        return try {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return null
            val root = mapAdapter.fromJson(raw) ?: return null

            // Legacy v1 flat JSON without envelope -> migrate cleanly to v2
            if (!root.containsKey("payloadRaw") && root.intVal("schemaVersion", 1) == 1 && root.containsKey("unlockedLevel")) {
                val migrated = parsePayloadV1(root)
                return sanitizeAndValidate(migrated) to 1
            }

            val storedChecksum = root.strVal("checksumSha256", "")
            val payloadCanonical = root.strVal("payloadRaw", "")
            if (storedChecksum.isBlank() || payloadCanonical.isBlank()) return null

            val computed = sha256Hex(payloadCanonical)
            if (computed != storedChecksum) {
                errorHandler.reportError(
                    category = "SaveManager",
                    message = "Checksum mismatch while loading ${file.name}",
                    severity = ErrorSeverity.WARNING
                )
                return null
            }

            val parsedPayload = mapAdapter.fromJson(payloadCanonical) ?: return null
            val version = parsedPayload.intVal("schemaVersion", 0)
            if (version < 1) return null

            val data = when (version) {
                1 -> parsePayloadV1(parsedPayload)
                else -> parsePayloadV2(parsedPayload)
            }
            val migratedFrom = if (version < PlayerSaveData.CURRENT_SCHEMA_VERSION) version else null
            sanitizeAndValidate(data) to migratedFrom
        } catch (e: Exception) {
            errorHandler.reportError(
                category = "SaveManager",
                message = "Corrupted save file ${file.name}: ${e.message}",
                throwable = e,
                severity = ErrorSeverity.WARNING
            )
            null
        }
    }

    private fun serializeEnvelope(data: PlayerSaveData): String {
        val completedList = data.completedLevels.values.sortedBy { it.levelId }.map { lp ->
            mapOf(
                "levelId" to lp.levelId,
                "bestScore" to lp.bestScore,
                "starsEarned" to lp.starsEarned
            )
        }

        val boostersMap = BoosterType.entries.associate { it.name to (data.boosterInventory[it] ?: 0) }
        val dailyMap = mapOf(
            "currentStreakDay" to data.dailyRewardState.currentStreakDay,
            "lastClaimEpochDay" to data.dailyRewardState.lastClaimEpochDay,
            "totalClaims" to data.dailyRewardState.totalClaims,
            "claimedDaysInCycle" to data.dailyRewardState.claimedDaysInCycle
        )

        val payloadMap = linkedMapOf<String, Any?>(
            "schemaVersion" to PlayerSaveData.CURRENT_SCHEMA_VERSION,
            "playerId" to data.playerId,
            "unlockedLevel" to data.unlockedLevel,
            "totalCoins" to data.totalCoins,
            "soundEnabled" to data.soundEnabled,
            "musicEnabled" to data.musicEnabled,
            "musicVolume" to data.musicVolume,
            "soundVolume" to data.soundVolume,
            "tutorialCompleted" to data.tutorialCompleted,
            "currentContentVersion" to data.currentContentVersion,
            "diagnosticsConsentGiven" to data.diagnosticsConsentGiven,
            "lastSavedTimestampMs" to data.lastSavedTimestampMs,
            "completedLevels" to completedList,
            "boosterInventory" to boostersMap,
            "dailyRewardState" to dailyMap
        )

        val payloadRaw = mapAdapter.toJson(payloadMap)
        val checksum = sha256Hex(payloadRaw)

        val envelope = linkedMapOf<String, Any?>(
            "envelopeVersion" to 1,
            "checksumSha256" to checksum,
            "payloadRaw" to payloadRaw
        )
        return mapAdapter.indent("  ").toJson(envelope)
    }

    private fun parsePayloadV1(json: Map<String, Any?>): PlayerSaveData {
        val completed = mutableMapOf<Int, LevelProgress>()
        val scoresMap = json.mapVal("bestScores")
        val starsMap = json.mapVal("stars")
        scoresMap?.forEach { (k, v) ->
            val lvl = k.toIntOrNull() ?: return@forEach
            val best = (v as? Number)?.toInt()?.coerceAtLeast(0) ?: 0
            val st = (starsMap?.get(k) as? Number)?.toInt()?.coerceIn(0, 3) ?: 1
            completed[lvl] = LevelProgress(lvl, best, st)
        }
        return PlayerSaveData(
            schemaVersion = PlayerSaveData.CURRENT_SCHEMA_VERSION,
            playerId = json.strVal("playerId", "").ifBlank { UUID.randomUUID().toString() },
            unlockedLevel = json.intVal("unlockedLevel", 1).coerceAtLeast(1),
            completedLevels = completed,
            totalCoins = json.intVal("totalCoins", PlayerSaveData.DEFAULT_STARTING_COINS).coerceAtLeast(0),
            boosterInventory = PlayerSaveData.defaultBoosters(),
            dailyRewardState = DailyRewardSaveState(),
            soundEnabled = json.boolVal("soundEnabled", true),
            musicEnabled = json.boolVal("musicEnabled", true),
            tutorialCompleted = json.boolVal("tutorialCompleted", false),
            currentContentVersion = json.intVal("currentContentVersion", 1).coerceAtLeast(1)
        )
    }

    private fun parsePayloadV2(json: Map<String, Any?>): PlayerSaveData {
        val completed = mutableMapOf<Int, LevelProgress>()
        val completedList = json["completedLevels"] as? List<*>
        completedList?.forEach { entry ->
            @Suppress("UNCHECKED_CAST")
            val item = entry as? Map<String, Any?> ?: return@forEach
            val levelId = item.intVal("levelId", -1)
            if (levelId >= 1) {
                completed[levelId] = LevelProgress(
                    levelId = levelId,
                    bestScore = item.intVal("bestScore", 0).coerceAtLeast(0),
                    starsEarned = item.intVal("starsEarned", 0).coerceIn(0, 3)
                )
            }
        }

        val boosters = mutableMapOf<BoosterType, Int>()
        val boostersMap = json.mapVal("boosterInventory")
        BoosterType.entries.forEach { b ->
            boosters[b] = boostersMap?.intVal(b.name, 0)?.coerceAtLeast(0) ?: 0
        }

        val dailyMap = json.mapVal("dailyRewardState")
        val claimedCycle = (dailyMap?.get("claimedDaysInCycle") as? List<*>)
            ?.mapNotNull { (it as? Number)?.toInt() }
            ?.filter { it in 1..7 }
            ?.distinct()
            ?.sorted()
            ?: emptyList()

        val dailyState = DailyRewardSaveState(
            currentStreakDay = dailyMap?.intVal("currentStreakDay", 1)?.coerceIn(1, 7) ?: 1,
            lastClaimEpochDay = dailyMap?.longVal("lastClaimEpochDay", -1L) ?: -1L,
            totalClaims = dailyMap?.intVal("totalClaims", 0)?.coerceAtLeast(0) ?: 0,
            claimedDaysInCycle = claimedCycle
        )

        return PlayerSaveData(
            schemaVersion = PlayerSaveData.CURRENT_SCHEMA_VERSION,
            playerId = json.strVal("playerId", "").ifBlank { UUID.randomUUID().toString() },
            unlockedLevel = json.intVal("unlockedLevel", 1).coerceAtLeast(1),
            completedLevels = completed,
            totalCoins = json.intVal("totalCoins", 0).coerceAtLeast(0),
            boosterInventory = boosters,
            dailyRewardState = dailyState,
            soundEnabled = json.boolVal("soundEnabled", true),
            musicEnabled = json.boolVal("musicEnabled", true),
            musicVolume = json.floatVal("musicVolume", PlayerSaveData.DEFAULT_MUSIC_VOLUME).coerceIn(0f, 1f),
            soundVolume = json.floatVal("soundVolume", PlayerSaveData.DEFAULT_SOUND_VOLUME).coerceIn(0f, 1f),
            tutorialCompleted = json.boolVal("tutorialCompleted", false),
            currentContentVersion = json.intVal("currentContentVersion", 1).coerceAtLeast(1),
            diagnosticsConsentGiven = json.boolVal("diagnosticsConsentGiven", false),
            lastSavedTimestampMs = json.longVal("lastSavedTimestampMs", System.currentTimeMillis())
        )
    }

    private fun sanitizeAndValidate(data: PlayerSaveData): PlayerSaveData {
        val highestCompleted = data.completedLevels.keys.maxOrNull() ?: 0
        val safeUnlocked = maxOf(1, data.unlockedLevel, highestCompleted + 1)
        val safeBoosters = BoosterType.entries.associateWith { (data.boosterInventory[it] ?: 0).coerceAtLeast(0) }
        return data.copy(
            schemaVersion = PlayerSaveData.CURRENT_SCHEMA_VERSION,
            playerId = data.playerId.ifBlank { UUID.randomUUID().toString() },
            unlockedLevel = safeUnlocked,
            totalCoins = data.totalCoins.coerceAtLeast(0),
            boosterInventory = safeBoosters,
            musicVolume = data.musicVolume.coerceIn(0f, 1f),
            soundVolume = data.soundVolume.coerceIn(0f, 1f),
            currentContentVersion = data.currentContentVersion.coerceAtLeast(1),
            lastSavedTimestampMs = System.currentTimeMillis()
        )
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun Map<String, Any?>.intVal(key: String, default: Int): Int =
        (this[key] as? Number)?.toInt() ?: default

    private fun Map<String, Any?>.longVal(key: String, default: Long): Long =
        (this[key] as? Number)?.toLong() ?: default

    private fun Map<String, Any?>.strVal(key: String, default: String): String =
        (this[key] as? String) ?: default

    private fun Map<String, Any?>.boolVal(key: String, default: Boolean): Boolean =
        (this[key] as? Boolean) ?: default

    private fun Map<String, Any?>.floatVal(key: String, default: Float): Float =
        (this[key] as? Number)?.toFloat() ?: default

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.mapVal(key: String): Map<String, Any?>? =
        this[key] as? Map<String, Any?>
}
