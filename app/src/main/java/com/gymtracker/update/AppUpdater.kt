package com.gymtracker.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Checks GitHub Releases for a newer APK, downloads it, and hands it to Android's installer. */
object AppUpdater {

    /** "owner/repo" of the public GitHub repository that hosts the releases. */
    const val GITHUB_REPO = "TyRostTy/GymTracker"

    data class UpdateInfo(val version: String, val downloadUrl: String, val notes: String, val sizeBytes: Long)

    sealed class CheckResult {
        data class Available(val info: UpdateInfo) : CheckResult()
        object UpToDate : CheckResult()
        data class Error(val message: String) : CheckResult()
    }

    val isConfigured: Boolean get() = !GITHUB_REPO.startsWith("REPLACE_ME")

    fun installedVersion(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"

    suspend fun check(context: Context): CheckResult = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext CheckResult.Error("Update repository is not configured yet.")
        try {
            val conn = open("https://api.github.com/repos/$GITHUB_REPO/releases/latest")
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            when (conn.responseCode) {
                200 -> Unit
                404 -> return@withContext CheckResult.Error("No release found. Publish one on GitHub first.")
                else -> return@withContext CheckResult.Error("GitHub returned error ${conn.responseCode}.")
            }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val latest = json.getString("tag_name").trimStart('v', 'V')
            val assets = json.getJSONArray("assets")
            var apkUrl: String? = null
            var size = 0L
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.getString("name").endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.getString("browser_download_url")
                    size = asset.optLong("size", 0L)
                    break
                }
            }
            if (apkUrl == null) return@withContext CheckResult.Error("Latest release has no APK attached.")
            if (isNewer(latest, installedVersion(context))) {
                CheckResult.Available(UpdateInfo(latest, apkUrl, json.optString("body", ""), size))
            } else {
                CheckResult.UpToDate
            }
        } catch (e: Exception) {
            CheckResult.Error("Could not check for updates. Are you online?")
        }
    }

    /** Downloads the APK into the app cache. [onProgress] gets 0f..1f (or -1f if the size is unknown). */
    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val target = File(dir, "GymTracker-${info.version}.apk")
            val conn = open(info.downloadUrl)
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
            conn.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        onProgress(if (total > 0) done.toFloat() / total else -1f)
                    }
                }
            }
            target
        }

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Opens the system page where the user allows GymTracker to install apps. */
    fun openInstallPermissionSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "GymTracker-Updater")
        }

    /** True if [candidate] (e.g. "1.2.0") is a higher version than [current] (e.g. "1.1.3"). */
    internal fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.trimStart('v', 'V').split('.', '-').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
