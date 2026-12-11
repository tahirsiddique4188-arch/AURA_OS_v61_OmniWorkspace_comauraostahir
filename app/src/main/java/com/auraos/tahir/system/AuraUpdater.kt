package com.auraos.tahir.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import com.auraos.tahir.BuildConfig
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ReleaseUpdateInfo(
    val available: Boolean,
    val versionCode: Int = 0,
    val versionName: String = "",
    val buildStamp: String = "",
    val apkUrl: String = "",
    val notes: String = "",
    val message: String = ""
)

object AuraUpdater {

    private const val OTA_PREFS = "aura_ota_state"
    private const val KEY_INSTALLED_STAMP = "installed_build_stamp"
    private const val KEY_INSTALLED_VC = "installed_version_code"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun getSavedStamp(context: Context): String {
        val prefs = context.getSharedPreferences(OTA_PREFS, Context.MODE_PRIVATE)
        val savedVc = prefs.getInt(KEY_INSTALLED_VC, 0)
        // If user already upgraded to a higher BuildConfig.VERSION_CODE, prefer the baked BuildConfig.BUILD_STAMP
        if (BuildConfig.VERSION_CODE > savedVc && BuildConfig.BUILD_STAMP.isNotBlank()) {
            saveInstalledStamp(context, BuildConfig.BUILD_STAMP, BuildConfig.VERSION_CODE)
            return BuildConfig.BUILD_STAMP
        }
        return prefs.getString(KEY_INSTALLED_STAMP, "").orEmpty()
    }

    private fun saveInstalledStamp(context: Context, stamp: String, versionCode: Int) {
        context.getSharedPreferences(OTA_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_INSTALLED_STAMP, stamp)
            .putInt(KEY_INSTALLED_VC, versionCode)
            .commit()
    }

    suspend fun checkForUpdate(context: Context, rawRepo: String): ReleaseUpdateInfo = withContext(Dispatchers.IO) {
        val repo = normalizeRepo(rawRepo)
        if (repo.isBlank() || !repo.contains("/")) {
            return@withContext ReleaseUpdateInfo(
                available = false,
                message = "Set your GitHub repository (owner/repo) first."
            )
        }

        val bakedStamp = BuildConfig.BUILD_STAMP.trim()
        val savedStamp = getSavedStamp(context).trim()
        val bust = System.currentTimeMillis()

        // 1. Primary: Check instant OTA update.json with cache-busting timestamp
        val updateJsonUrl = "https://github.com/$repo/releases/download/latest/update.json?t=$bust"
        val jsonResult = runCatching { fetchUpdateJson(updateJsonUrl, bakedStamp, savedStamp) }.getOrNull()
        if (jsonResult != null) {
            return@withContext jsonResult
        }

        // 2. Fallback: Check GitHub Releases REST API (/releases/latest)
        val apiUrl = "https://api.github.com/repos/$repo/releases/latest?t=$bust"
        val apiResult = runCatching { fetchGitHubReleaseApi(apiUrl, bakedStamp, savedStamp, isArray = false) }.getOrNull()
        if (apiResult != null) {
            return@withContext apiResult
        }

        // 3. Fallback: Check all releases (/releases?per_page=1) including pre-releases
        val listUrl = "https://api.github.com/repos/$repo/releases?per_page=1&t=$bust"
        val listResult = runCatching { fetchGitHubReleaseApi(listUrl, bakedStamp, savedStamp, isArray = true) }.getOrNull()
        if (listResult != null) {
            return@withContext listResult
        }

        ReleaseUpdateInfo(
            available = false,
            message = "No published release found for $repo. Push to main so GitHub Actions publishes the latest release."
        )
    }

    private fun fetchUpdateJson(url: String, bakedStamp: String, savedStamp: String): ReleaseUpdateInfo? {
        val req = Request.Builder()
            .url(url)
            .header("Cache-Control", "no-cache, no-store, max-age=0")
            .header("Pragma", "no-cache")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            val obj = JsonParser.parseString(body).asJsonObject
            val vc = obj.get("versionCode")?.asInt ?: 0
            val vn = obj.get("versionName")?.asString.orEmpty()
            val remoteStamp = obj.get("buildStamp")?.asString?.trim().orEmpty()
            val apkUrl = obj.get("apkUrl")?.asString.orEmpty()
            val notes = obj.get("notes")?.asString.orEmpty()

            if (apkUrl.isBlank()) return null

            // Bulletproof repeat-popup prevention:
            // 1. If remote versionCode is strictly higher -> update available (unless already installed via same stamp).
            // 2. If remote versionCode is lower -> NEVER show update.
            // 3. If remote versionCode == current -> ONLY show update if this APK has a baked CI buildStamp
            //    AND the remote buildStamp is genuinely different from both bakedStamp and savedStamp.
            val alreadyMatchesStamp = remoteStamp.isNotBlank() &&
                (remoteStamp == bakedStamp || remoteStamp == savedStamp)

            val isNewer = when {
                alreadyMatchesStamp -> false
                vc > BuildConfig.VERSION_CODE -> true
                vc < BuildConfig.VERSION_CODE -> false
                else -> bakedStamp.isNotBlank() && remoteStamp.isNotBlank() && remoteStamp != bakedStamp
            }

            return ReleaseUpdateInfo(
                available = isNewer,
                versionCode = vc,
                versionName = vn.ifBlank { "latest" },
                buildStamp = remoteStamp,
                apkUrl = apkUrl,
                notes = notes.ifBlank { "New signed release ready." },
                message = if (isNewer) {
                    "Update available: v$vn (${remoteStamp.take(7)})"
                } else {
                    "You are up to date (v${BuildConfig.VERSION_NAME})."
                }
            )
        }
    }

    private fun fetchGitHubReleaseApi(
        url: String,
        bakedStamp: String,
        savedStamp: String,
        isArray: Boolean
    ): ReleaseUpdateInfo? {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("Cache-Control", "no-cache, no-store, max-age=0")
            .header("User-Agent", "AURA-OS-Updater")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            val obj = if (isArray) {
                val arr = JsonParser.parseString(body).asJsonArray
                if (arr.size() == 0) return null
                arr[0].asJsonObject
            } else {
                JsonParser.parseString(body).asJsonObject
            }
            val tag = obj.get("tag_name")?.asString.orEmpty()
            val published = obj.get("published_at")?.asString.orEmpty()
            val notes = obj.get("body")?.asString.orEmpty().take(160)
            val assets = obj.getAsJsonArray("assets") ?: return null

            var apkUrl = ""
            assets.forEach { el ->
                val a = el.asJsonObject
                val name = a.get("name")?.asString.orEmpty()
                if (name.endsWith(".apk", ignoreCase = true) && apkUrl.isBlank()) {
                    apkUrl = a.get("browser_download_url")?.asString.orEmpty()
                }
            }
            if (apkUrl.isBlank()) return null

            val stamp = "$tag-$published"
            val isNewer = stamp != savedStamp && (bakedStamp.isBlank() || stamp != bakedStamp) && tag != "v${BuildConfig.VERSION_NAME}"
            return ReleaseUpdateInfo(
                available = isNewer,
                versionCode = BuildConfig.VERSION_CODE + 1,
                versionName = tag.ifBlank { "latest" },
                buildStamp = stamp,
                apkUrl = apkUrl,
                notes = notes.ifBlank { "Latest GitHub Release APK" },
                message = if (isNewer) "GitHub Release ready: $tag" else "Already on latest release (v${BuildConfig.VERSION_NAME})."
            )
        }
    }

    suspend fun downloadAndInstallApk(
        context: Context,
        update: ReleaseUpdateInfo,
        onProgress: (Float) -> Unit
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (update.apkUrl.isBlank()) return@withContext false to "Invalid APK download URL."

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return@withContext false to "Allow 'Install unknown apps' for AURA OS, then tap Update again."
        }

        try {
            val sep = if (update.apkUrl.contains("?")) "&" else "?"
            val req = Request.Builder()
                .url("${update.apkUrl}${sep}t=${System.currentTimeMillis()}")
                .header("Cache-Control", "no-cache")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext false to "Download failed (HTTP ${resp.code})."
                }
                val body = resp.body ?: return@withContext false to "Empty APK response."
                val total = body.contentLength()
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir
                val outFile = File(dir, "aura_os_update.apk")
                if (outFile.exists()) outFile.delete()

                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buf = ByteArray(16384)
                        var downloaded = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            if (total > 0) {
                                onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }

                if (outFile.length() < 100_000L) {
                    return@withContext false to "Downloaded file is too small to be a valid APK."
                }

                // Synchronously flush stamp to disk before Android PackageInstaller restarts the app
                if (update.buildStamp.isNotBlank()) {
                    saveInstalledStamp(context, update.buildStamp, update.versionCode.coerceAtLeast(BuildConfig.VERSION_CODE))
                }

                val apkUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(installIntent)
                true to "Installer launched. Tap Update to finish."
            }
        } catch (e: Exception) {
            false to "Update error: ${e.message ?: "Download failed"}"
        }
    }

    private fun normalizeRepo(input: String): String {
        return input.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix(".git")
            .trim('/')
    }
}
