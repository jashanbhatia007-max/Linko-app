package com.example.updates

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.R
import com.example.data.AppUpdateConfig
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject

sealed class UpdateDownloadState {
    data object Idle : UpdateDownloadState()
    data class Downloading(val progress: Int, val bytesRead: Long, val totalBytes: Long) : UpdateDownloadState()
    data class ReadyToInstall(val file: File) : UpdateDownloadState()
    data class Error(val message: String) : UpdateDownloadState()
}

object LinkoUpdateManager {

    const val CURRENT_VERSION_CODE: Long = BuildConfig.VERSION_CODE.toLong()
    const val CURRENT_VERSION_NAME: String = BuildConfig.VERSION_NAME
    private const val GITHUB_LATEST_RELEASE_API =
        "https://api.github.com/repos/jashanbhatia007-max/Linko-app/releases/latest"

    fun isSafeHttpsUrl(raw: String): Boolean {
        if (raw.isBlank()) return false
        return try {
            val uri = Uri.parse(raw.trim())
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun isUpdateAvailable(config: AppUpdateConfig): Boolean {
        return config.latestVersionCode > CURRENT_VERSION_CODE && isSafeHttpsUrl(config.downloadUrl)
    }

    suspend fun fetchLatestConfig(context: Context): Result<AppUpdateConfig?> {
        val firestoreCfg = runCatching {
            val dbId = context.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            val snap = db.collection("appConfig").document("latest").get().await()
            if (snap.exists()) snap.toObject(AppUpdateConfig::class.java) else null
        }.getOrNull()

        val githubCfg = fetchLatestFromGitHub().getOrNull()

        val best = listOfNotNull(firestoreCfg, githubCfg)
            .filter { isSafeHttpsUrl(it.downloadUrl) && it.latestVersionCode > 0L }
            .maxByOrNull { it.latestVersionCode }

        return if (best != null) {
            Result.success(best)
        } else {
            Result.success(firestoreCfg ?: githubCfg)
        }
    }

    private suspend fun fetchLatestFromGitHub(): Result<AppUpdateConfig?> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(GITHUB_LATEST_RELEASE_API)
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 15_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "LINKO-Android/$CURRENT_VERSION_NAME")
            }
            if (conn.responseCode !in 200..299) {
                return@withContext Result.failure(IllegalStateException("GitHub API HTTP ${conn.responseCode}"))
            }
            val raw = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(raw)
            val tag = json.optString("tag_name", "").trim()
            val body = json.optString("body", "").trim()

            // Parse tag format like "v1.2-b3" or fall back to body metadata
            val tagMatch = Regex("^v?([0-9][0-9.]*)-b([0-9]+)$", RegexOption.IGNORE_CASE).find(tag)
            var versionName = tagMatch?.groupValues?.getOrNull(1).orEmpty()
            var versionCode = tagMatch?.groupValues?.getOrNull(2)?.toLongOrNull() ?: 0L

            if (versionCode <= 0L) {
                versionCode = Regex("`?latestVersionCode`?:\\s*`?([0-9]+)`?").find(body)
                    ?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
            }
            if (versionName.isBlank()) {
                versionName = Regex("`?latestVersionName`?:\\s*`?\"?([0-9][0-9.]*)\"?`?").find(body)
                    ?.groupValues?.getOrNull(1).orEmpty().ifBlank { tag.removePrefix("v") }
            }

            var apkUrl = ""
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    val dlUrl = asset.optString("browser_download_url", "")
                    if (name.endsWith(".apk", ignoreCase = true) && isSafeHttpsUrl(dlUrl)) {
                        apkUrl = dlUrl
                        break
                    }
                }
            }
            if (apkUrl.isBlank()) return@withContext Result.success(null)

            val sha256 = Regex("`?sha256`?:\\s*`?\"?([a-fA-F0-9]{64})\"?`?")
                .find(body)?.groupValues?.getOrNull(1).orEmpty().lowercase()

            val cleanNotes = body.substringBefore("**In-App Update Config").trim()
                .ifBlank { "New features, improvements, and bug fixes." }

            Result.success(
                AppUpdateConfig(
                    id = "github_latest",
                    latestVersionCode = versionCode,
                    latestVersionName = versionName,
                    releaseNotes = cleanNotes,
                    downloadUrl = apkUrl,
                    forceUpdate = false,
                    sha256 = sha256
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        config: AppUpdateConfig,
        onProgress: (UpdateDownloadState.Downloading) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val urlStr = config.downloadUrl.trim()
        if (!isSafeHttpsUrl(urlStr)) {
            return@withContext Result.failure(IllegalArgumentException("Invalid HTTPS download link."))
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val outFile = File(updatesDir, "linko-v${config.latestVersionCode}.apk")
        val tempFile = File(updatesDir, "linko-update.tmp")
        if (tempFile.exists()) tempFile.delete()

        var conn: HttpURLConnection? = null
        try {
            var currentUrl = urlStr
            var redirects = 0
            while (redirects < 6) {
                val url = URL(currentUrl)
                if (!url.protocol.equals("https", ignoreCase = true)) {
                    return@withContext Result.failure(SecurityException("Only HTTPS downloads are allowed."))
                }
                conn = (url.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "LINKO-Android/${CURRENT_VERSION_NAME}")
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (loc.isNullOrBlank()) {
                        return@withContext Result.failure(IllegalStateException("Broken redirect link."))
                    }
                    currentUrl = URL(url, loc).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    return@withContext Result.failure(IllegalStateException("Download failed (HTTP $code)."))
                }
                break
            }
            if (conn == null || redirects >= 6) {
                return@withContext Result.failure(IllegalStateException("Too many redirects while downloading."))
            }

            val totalBytes = conn.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            var bytesRead = 0L
            var lastReportedPct = -1

            conn.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        bytesRead += read
                        val pct = if (totalBytes > 0L) {
                            ((bytesRead * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        } else -1
                        if (pct != lastReportedPct || (pct == -1 && bytesRead % (256 * 1024) < buffer.size)) {
                            lastReportedPct = pct
                            onProgress(UpdateDownloadState.Downloading(pct, bytesRead, totalBytes))
                        }
                    }
                    output.flush()
                }
            }

            if (bytesRead < 1024L) {
                tempFile.delete()
                return@withContext Result.failure(IllegalStateException("Downloaded file is empty or incomplete."))
            }

            // Confirm ZIP/APK magic header ("PK\x03\x04") so HTML pages never go to package installer.
            val header = ByteArray(4)
            val hdrRead = tempFile.inputStream().use { it.read(header) }
            val isApkZip = hdrRead == 4 &&
                header[0] == 'P'.code.toByte() &&
                header[1] == 'K'.code.toByte() &&
                header[2] == 3.toByte() &&
                header[3] == 4.toByte()
            if (!isApkZip) {
                tempFile.delete()
                return@withContext Result.failure(
                    IllegalStateException("Link is not a direct APK file. Tap Open Link to download in browser.")
                )
            }

            val expectedSha = config.sha256.trim().lowercase()
            if (expectedSha.isNotEmpty()) {
                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (actualSha != expectedSha) {
                    tempFile.delete()
                    return@withContext Result.failure(
                        SecurityException("APK integrity check failed (SHA-256 mismatch).")
                    )
                }
            }

            if (outFile.exists()) outFile.delete()
            if (!tempFile.renameTo(outFile)) {
                tempFile.copyTo(outFile, overwrite = true)
                tempFile.delete()
            }
            Result.success(outFile)
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Returns true if the system installer was launched, or false if the user
     * first needs to grant "Install unknown apps" permission in Settings.
     */
    fun launchInstaller(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            return false
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
        return true
    }

    fun openInBrowser(context: Context, rawUrl: String) {
        if (!isSafeHttpsUrl(rawUrl)) return
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl.trim())).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
