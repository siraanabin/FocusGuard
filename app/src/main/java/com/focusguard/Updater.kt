package com.focusguard

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * In-app update from GitHub Releases (siraanabin/FocusGuard), like JET.
 * Checks releases/latest, compares the tag with the installed version,
 * downloads the APK asset with progress, verifies its size (and SHA-256
 * when GitHub provides a digest), then opens the system installer.
 */
object Updater {
    private const val LATEST_URL =
        "https://api.github.com/repos/siraanabin/FocusGuard/releases/latest"

    data class UpdateInfo(
        val version: String,
        val apkUrl: String,
        val sizeBytes: Long,
        val sha256: String?,
        val notes: String
    )

    fun currentVersion(context: Context): String =
        try {
            context.packageManager.getPackageInfo(context.packageName, 0)
                .versionName?.removeSuffix("-debug") ?: "0.0.0"
        } catch (e: Exception) {
            "0.0.0"
        }

    /** Returns update info when a newer release exists, else null. */
    suspend fun check(context: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        val conn = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "FocusGuard-Updater")
        }
        if (conn.responseCode != 200) {
            val code = conn.responseCode
            conn.disconnect()
            // API rate limit (403): fall back to the web redirect, no API needed.
            if (code == 403 || code == 429) return@withContext checkViaRedirect(context)
            throw IllegalStateException("GitHub returned HTTP $code")
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()

        val json = JSONObject(body)
        val tag = json.optString("tag_name").removePrefix("v").trim()
        if (tag.isEmpty() || !isNewer(tag, currentVersion(context))) return@withContext null

        val assets = json.optJSONArray("assets") ?: return@withContext null
        var apkUrl: String? = null
        var size = 0L
        var sha: String? = null
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name")
            // Prefer the universal APK (FocusGuard-vX.Y.Z.apk), not ABI splits.
            val isUniversal = name.equals("FocusGuard-v$tag.apk", ignoreCase = true)
            if (name.endsWith(".apk", ignoreCase = true) &&
                (apkUrl == null || isUniversal)
            ) {
                apkUrl = asset.optString("browser_download_url")
                size = asset.optLong("size", 0L)
                // GitHub asset digest looks like "sha256:<hex>".
                sha = asset.optString("digest")
                    .removePrefix("sha256:")
                    .takeIf { it.length == 64 }
            }
        }
        val url = apkUrl ?: return@withContext null
        UpdateInfo(tag, url, size, sha, json.optString("body"))
    }

    /** github.com/.../releases/latest redirects to .../releases/tag/vX.Y.Z */
    private fun checkViaRedirect(context: Context): UpdateInfo? {
        val conn = (URL("https://github.com/siraanabin/FocusGuard/releases/latest")
            .openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 15_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "FocusGuard-Updater")
        }
        val loc = conn.getHeaderField("Location") ?: run { conn.disconnect(); return null }
        conn.disconnect()
        val tag = loc.substringAfterLast("/tag/").removePrefix("v").trim()
        if (tag.isEmpty() || !isNewer(tag, currentVersion(context))) return null
        return UpdateInfo(
            tag,
            "https://github.com/siraanabin/FocusGuard/releases/download/v$tag/FocusGuard-v$tag.apk",
            0L, null, ""
        )
    }

    private fun isNewer(remote: String, local: String): Boolean {
        val r = remote.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val l = local.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, l.size)) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    /**
     * Downloads the APK to cacheDir/updates, reporting 0..100 progress.
     * Verifies the downloaded size against the release asset size and the
     * SHA-256 digest when available; deletes and throws on mismatch.
     */
    suspend fun download(
        context: Context,
        info: UpdateInfo,
        onProgress: (Int) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "FocusGuard-v${info.version}.apk")
        val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "FocusGuard-Updater")
        }
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            throw IllegalStateException("Download failed: HTTP ${conn.responseCode}")
        }
        val total = if (info.sizeBytes > 0) info.sizeBytes else conn.contentLengthLong
        var downloaded = 0L
        conn.inputStream.use { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    if (total > 0) {
                        withContext(Dispatchers.Main) {
                            onProgress(((downloaded * 100) / total).toInt().coerceIn(0, 100))
                        }
                    }
                }
            }
        }
        conn.disconnect()

        if (info.sizeBytes > 0 && file.length() != info.sizeBytes) {
            val actual = file.length()
            file.delete()
            throw IllegalStateException(
                "Download incomplete: got $actual of ${info.sizeBytes} bytes. Try again."
            )
        }
        if (info.sha256 != null) {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            if (!hex.equals(info.sha256, ignoreCase = true)) {
                file.delete()
                throw IllegalStateException("Download corrupted (checksum mismatch). Try again.")
            }
        }
        withContext(Dispatchers.Main) { onProgress(100) }
        file
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** Opens "Install unknown apps" settings for this app. */
    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Opens the system package installer for a downloaded APK. */
    fun openInstaller(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", apk
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
