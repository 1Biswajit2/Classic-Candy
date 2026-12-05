package com.example.game.updates

import com.example.game.diagnostics.ErrorHandler
import com.example.game.diagnostics.ErrorSeverity
import com.example.game.levels.LevelConfig
import com.example.game.levels.LevelRepository
import com.example.game.model.DifficultyTier
import com.example.game.save.PlayerSaveData
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class SemVer(val major: Int, val minor: Int, val patch: Int) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        return patch.compareTo(other.patch)
    }

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        fun parse(raw: String): SemVer? {
            val cleaned = raw.trim().removePrefix("v")
            val parts = cleaned.split(".")
            if (parts.size != 3) return null
            val maj = parts[0].toIntOrNull() ?: return null
            val min = parts[1].toIntOrNull() ?: return null
            val pat = parts[2].toIntOrNull() ?: return null
            if (maj < 0 || min < 0 || pat < 0) return null
            return SemVer(maj, min, pat)
        }
    }
}

data class UpdateManifest(
    val version: String,
    val minimumSupportedVersion: String,
    val contentVersion: Int,
    val releaseDate: String,
    val mandatory: Boolean,
    val description: String,
    val downloadUrl: String = "",
    val fileSizeBytes: Long = 0L,
    val sha256Checksum: String = "",
    val contentPackUrl: String = "",
    val contentPackSha256: String = ""
)

sealed class UpdateCheckResult {
    data class UpToDate(val currentVersion: String, val contentVersion: Int) : UpdateCheckResult()
    data class OptionalUpdateAvailable(val manifest: UpdateManifest) : UpdateCheckResult()
    data class MandatoryUpdateRequired(val manifest: UpdateManifest, val reason: String) : UpdateCheckResult()
    data class ContentUpdateAvailable(val manifest: UpdateManifest) : UpdateCheckResult()
    data class ServerUnavailable(val message: String) : UpdateCheckResult()
}

sealed class DownloadVerificationResult {
    data class Success(val file: File, val verifiedSha256: String) : DownloadVerificationResult()
    data class ChecksumMismatch(val expected: String, val actual: String) : DownloadVerificationResult()
    data class Failed(val reason: String) : DownloadVerificationResult()
}

sealed class ContentApplyResult {
    data class Applied(
        val newContentVersion: Int,
        val addedLevelsCount: Int,
        val eventBannerTitle: String?,
        val updatedSave: PlayerSaveData
    ) : ContentApplyResult()

    data class Failed(val reason: String) : ContentApplyResult()
}

interface UpdateTransport {
    suspend fun fetchText(httpsUrl: String): String
    suspend fun downloadBytes(httpsUrl: String, destination: File, onProgress: (Float) -> Unit = {})
}

class HttpsUpdateTransport(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followSslRedirects(true)
        .followRedirects(false)
        .build()
) : UpdateTransport {

    private fun requireHttps(url: String) {
        if (!url.startsWith("https://", ignoreCase = true)) {
            throw SecurityException("Insecure URL rejected; HTTPS is required: $url")
        }
    }

    override suspend fun fetchText(httpsUrl: String): String = withContext(Dispatchers.IO) {
        requireHttps(httpsUrl)
        val request = Request.Builder()
            .url(httpsUrl)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} from update endpoint")
            }
            response.body?.string() ?: throw IOException("Empty response body")
        }
    }

    override suspend fun downloadBytes(
        httpsUrl: String,
        destination: File,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        requireHttps(httpsUrl)
        val request = Request.Builder().url(httpsUrl).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Download failed with HTTP ${response.code}")
            }
            val body = response.body ?: throw IOException("Empty download body")
            val total = body.contentLength()
            body.byteStream().use { input ->
                FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(8192)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (total > 0) {
                            onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    output.flush()
                }
            }
        }
    }
}

class UpdateManager(
    private val manifestUrl: String = DEFAULT_MANIFEST_URL,
    private val transport: UpdateTransport = HttpsUpdateTransport(),
    private val cacheDir: File,
    private val errorHandler: ErrorHandler = ErrorHandler
) {
    companion object {
        const val DEFAULT_MANIFEST_URL = "https://updates.classiccandy.example/v1/manifest.json"

        private val moshi: Moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        private val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        internal val mapAdapter = moshi.adapter<Map<String, Any?>>(mapType)

        fun parseManifestJson(rawJson: String): UpdateManifest {
            val json = mapAdapter.fromJson(rawJson) ?: throw IllegalArgumentException("Empty manifest JSON")
            val version = (json["version"] as? String)?.trim()
                ?: throw IllegalArgumentException("Missing version field")
            val minSupported = (json["minimumSupportedVersion"] as? String)?.trim()
                ?: throw IllegalArgumentException("Missing minimumSupportedVersion field")
            val contentVersion = (json["contentVersion"] as? Number)?.toInt() ?: 1
            val releaseDate = (json["releaseDate"] as? String) ?: ""
            val mandatory = (json["mandatory"] as? Boolean) ?: false
            val description = (json["description"] as? String) ?: ""
            val downloadUrl = (json["downloadUrl"] as? String) ?: ""
            val fileSize = (json["fileSizeBytes"] as? Number)?.toLong() ?: 0L
            val sha256 = (json["sha256Checksum"] as? String) ?: ""
            val contentPackUrl = (json["contentPackUrl"] as? String) ?: ""
            val contentPackSha = (json["contentPackSha256"] as? String) ?: ""

            require(SemVer.parse(version) != null) { "Invalid manifest version: $version" }
            require(SemVer.parse(minSupported) != null) { "Invalid minimumSupportedVersion: $minSupported" }
            require(contentVersion >= 1) { "Invalid contentVersion: $contentVersion" }
            if (downloadUrl.isNotBlank()) {
                require(downloadUrl.startsWith("https://", ignoreCase = true)) {
                    "downloadUrl must use HTTPS"
                }
            }
            if (contentPackUrl.isNotBlank()) {
                require(contentPackUrl.startsWith("https://", ignoreCase = true)) {
                    "contentPackUrl must use HTTPS"
                }
            }

            return UpdateManifest(
                version = version,
                minimumSupportedVersion = minSupported,
                contentVersion = contentVersion,
                releaseDate = releaseDate,
                mandatory = mandatory,
                description = description,
                downloadUrl = downloadUrl,
                fileSizeBytes = fileSize,
                sha256Checksum = sha256,
                contentPackUrl = contentPackUrl,
                contentPackSha256 = contentPackSha
            )
        }

        fun evaluateManifest(
            currentAppVersion: String,
            currentContentVersion: Int,
            manifest: UpdateManifest
        ): UpdateCheckResult {
            val current = SemVer.parse(currentAppVersion)
                ?: return UpdateCheckResult.ServerUnavailable("Invalid local version: $currentAppVersion")
            val latest = SemVer.parse(manifest.version)
                ?: return UpdateCheckResult.ServerUnavailable("Invalid remote version: ${manifest.version}")
            val minSupported = SemVer.parse(manifest.minimumSupportedVersion)
                ?: return UpdateCheckResult.ServerUnavailable("Invalid minimum supported version")

            if (current < minSupported) {
                return UpdateCheckResult.MandatoryUpdateRequired(
                    manifest = manifest,
                    reason = "Version $currentAppVersion is below minimum supported ${manifest.minimumSupportedVersion}."
                )
            }

            if (latest > current) {
                return if (manifest.mandatory) {
                    UpdateCheckResult.MandatoryUpdateRequired(
                        manifest = manifest,
                        reason = manifest.description.ifBlank { "Critical update ${manifest.version} is required." }
                    )
                } else {
                    UpdateCheckResult.OptionalUpdateAvailable(manifest)
                }
            }

            if (manifest.contentVersion > currentContentVersion) {
                return UpdateCheckResult.ContentUpdateAvailable(manifest)
            }

            return UpdateCheckResult.UpToDate(currentAppVersion, currentContentVersion)
        }

        fun computeFileSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    digest.update(buf, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }

    suspend fun checkForUpdates(
        currentAppVersion: String,
        currentContentVersion: Int
    ): UpdateCheckResult {
        return try {
            if (!manifestUrl.startsWith("https://", ignoreCase = true)) {
                throw SecurityException("Manifest URL must use HTTPS")
            }
            val raw = transport.fetchText(manifestUrl)
            val manifest = parseManifestJson(raw)
            evaluateManifest(currentAppVersion, currentContentVersion, manifest)
        } catch (e: Exception) {
            errorHandler.reportError(
                category = "UpdateManager",
                message = "Update check unavailable (continuing offline): ${e.message}",
                throwable = e,
                severity = ErrorSeverity.INFO
            )
            UpdateCheckResult.ServerUnavailable(
                "Offline or update server unreachable. Current v$currentAppVersion remains fully playable."
            )
        }
    }

    suspend fun downloadAndVerifyUpdate(
        url: String,
        expectedSha256: String,
        fileName: String,
        onProgress: (Float) -> Unit = {}
    ): DownloadVerificationResult {
        if (!url.startsWith("https://", ignoreCase = true)) {
            return DownloadVerificationResult.Failed("Rejected non-HTTPS download URL.")
        }
        if (expectedSha256.isBlank()) {
            return DownloadVerificationResult.Failed("Missing SHA-256 checksum in manifest.")
        }

        if (!cacheDir.exists()) cacheDir.mkdirs()
        val partFile = File(cacheDir, "$fileName.part")
        val finalFile = File(cacheDir, fileName)

        return try {
            if (partFile.exists()) partFile.delete()
            transport.downloadBytes(url, partFile, onProgress)

            if (!partFile.exists() || partFile.length() == 0L) {
                partFile.delete()
                return DownloadVerificationResult.Failed("Downloaded file is empty or incomplete.")
            }

            val actualSha = computeFileSha256(partFile)
            if (!actualSha.equals(expectedSha256.trim(), ignoreCase = true)) {
                partFile.delete()
                errorHandler.reportError(
                    category = "UpdateManager",
                    message = "SHA-256 checksum mismatch for $fileName",
                    severity = ErrorSeverity.WARNING
                )
                return DownloadVerificationResult.ChecksumMismatch(expectedSha256.trim(), actualSha)
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            DownloadVerificationResult.Success(finalFile, actualSha)
        } catch (e: Exception) {
            if (partFile.exists()) partFile.delete()
            errorHandler.reportError(
                category = "UpdateManager",
                message = "Download interrupted or failed: ${e.message}",
                throwable = e,
                severity = ErrorSeverity.WARNING
            )
            DownloadVerificationResult.Failed(e.message ?: "Download interrupted")
        }
    }
}

class ContentUpdateManager(
    private val levelRepository: LevelRepository,
    private val updateManager: UpdateManager
) {
    suspend fun downloadAndApplyContentPack(
        manifest: UpdateManifest,
        currentSave: PlayerSaveData
    ): ContentApplyResult {
        if (manifest.contentPackUrl.isBlank()) {
            return ContentApplyResult.Failed("Manifest contains no content pack URL.")
        }

        val download = updateManager.downloadAndVerifyUpdate(
            url = manifest.contentPackUrl,
            expectedSha256 = manifest.contentPackSha256,
            fileName = "content_pack_v${manifest.contentVersion}.json"
        )

        val file = when (download) {
            is DownloadVerificationResult.Success -> download.file
            is DownloadVerificationResult.ChecksumMismatch ->
                return ContentApplyResult.Failed("Content pack checksum verification failed.")
            is DownloadVerificationResult.Failed ->
                return ContentApplyResult.Failed(download.reason)
        }

        return applyContentPackJson(
            rawJson = file.readText(Charsets.UTF_8),
            expectedContentVersion = manifest.contentVersion,
            currentSave = currentSave
        )
    }

    fun applyContentPackJson(
        rawJson: String,
        expectedContentVersion: Int,
        currentSave: PlayerSaveData
    ): ContentApplyResult {
        return try {
            val root = UpdateManager.mapAdapter.fromJson(rawJson)
                ?: return ContentApplyResult.Failed("Empty content pack JSON")
            val packVersion = (root["contentVersion"] as? Number)?.toInt()
                ?: return ContentApplyResult.Failed("Missing contentVersion")
            if (packVersion != expectedContentVersion) {
                return ContentApplyResult.Failed("Content pack version mismatch: expected $expectedContentVersion, got $packVersion")
            }
            val eventTitle = (root["eventTitle"] as? String)?.ifBlank { null }
            val extraLevelsRaw = root["extraLevels"] as? List<*> ?: emptyList<Any>()
            val extraLevels = mutableListOf<LevelConfig>()

            for (entry in extraLevelsRaw) {
                @Suppress("UNCHECKED_CAST")
                val obj = entry as? Map<String, Any?> ?: continue
                val id = (obj["levelId"] as? Number)?.toInt() ?: continue
                val target = (obj["targetScore"] as? Number)?.toInt() ?: continue
                val moves = (obj["maxMoves"] as? Number)?.toInt() ?: continue
                val star2 = (obj["starTwoScore"] as? Number)?.toInt() ?: continue
                val star3 = (obj["starThreeScore"] as? Number)?.toInt() ?: continue
                extraLevels.add(
                    LevelConfig(
                        levelId = id,
                        chapterName = (obj["chapterName"] as? String) ?: "Monthly Challenge",
                        difficulty = DifficultyTier.MASTER,
                        targetScore = target,
                        maxMoves = moves,
                        starOneScore = target,
                        starTwoScore = star2,
                        starThreeScore = star3,
                        candyVarietyCount = (obj["candyVarietyCount"] as? Number)?.toInt() ?: 6,
                        coinReward = (obj["coinReward"] as? Number)?.toInt() ?: 150
                    )
                )
            }

            val validation = levelRepository.appendMonthlyContentLevels(extraLevels)
            if (!validation.isValid) {
                return ContentApplyResult.Failed("Monthly content validation failed: ${validation.errors.firstOrNull()}")
            }

            val updatedSave = currentSave.copy(
                currentContentVersion = maxOf(currentSave.currentContentVersion, packVersion)
            )
            ContentApplyResult.Applied(
                newContentVersion = packVersion,
                addedLevelsCount = extraLevels.size,
                eventBannerTitle = eventTitle,
                updatedSave = updatedSave
            )
        } catch (e: Exception) {
            ContentApplyResult.Failed("Invalid content pack format: ${e.message}")
        }
    }
}
