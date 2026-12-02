package com.eldermedia.editor.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.eldermedia.editor.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val latestVersion: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: ReleaseInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object AppUpdater {

    suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val repo = BuildConfig.GITHUB_REPO.trim()
        if (repo.isEmpty()) {
            return@withContext UpdateCheckResult.Error("尚未配置 GitHub 仓库地址")
        }

        val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "JianJianAssistant-Android")
            }

            val code = connection.responseCode
            if (code == 404) {
                return@withContext UpdateCheckResult.UpToDate
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("检查更新失败 (状态码 $code)")
            }

            val bodyText = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(bodyText)
            val tagName = json.optString("tag_name", "").removePrefix("v").trim()
            if (tagName.isEmpty()) {
                return@withContext UpdateCheckResult.UpToDate
            }

            if (!isNewerVersion(tagName, BuildConfig.VERSION_NAME)) {
                return@withContext UpdateCheckResult.UpToDate
            }

            val assets = json.optJSONArray("assets")
            var apkUrl = ""
            var apkName = "update.apk"
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        apkName = name
                        break
                    }
                }
            }

            if (apkUrl.isEmpty()) {
                return@withContext UpdateCheckResult.Error("发现新版本 v$tagName，但未找到 APK 安装包")
            }

            val notes = json.optString("body", "").ifBlank { "优化体验与稳定性" }
            UpdateCheckResult.UpdateAvailable(
                ReleaseInfo(
                    latestVersion = tagName,
                    releaseNotes = notes,
                    apkDownloadUrl = apkUrl,
                    apkFileName = apkName
                )
            )
        } catch (e: Exception) {
            UpdateCheckResult.Error("网络连接失败，请稍后再试")
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        info: ReleaseInfo,
        onProgress: (Int) -> Unit,
        onError: (String) -> Unit
    ) {
        val apkFile = withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                updatesDir.listFiles()?.forEach { it.delete() }
                val targetFile = File(updatesDir, info.apkFileName)

                connection = (URL(info.apkDownloadUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "JianJianAssistant-Android")
                }

                if (connection.responseCode !in 200..299) {
                    return@withContext null
                }

                val totalBytes = connection.contentLengthLong
                var downloaded = 0L
                connection.inputStream.use { input ->
                    targetFile.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                val pct = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                                withContext(Dispatchers.Main) { onProgress(pct) }
                            }
                        }
                    }
                }
                targetFile
            } catch (_: Exception) {
                null
            } finally {
                connection?.disconnect()
            }
        }

        if (apkFile == null || !apkFile.exists()) {
            onError("下载安装包失败，请检查网络")
            return
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }

    internal fun isNewerVersion(remote: String, local: String): Boolean {
        val rParts = remote.removePrefix("v").split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val lParts = local.removePrefix("v").split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }
}
