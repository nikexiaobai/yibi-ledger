package com.yibi.ledger.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.yibi.ledger.BuildConfig
import com.yibi.ledger.domain.AppVersion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(
        val version: String,
        val notes: String,
        val sizeBytes: Long,
    ) : UpdateState
    data class Downloading(
        val version: String,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : UpdateState {
        val fraction: Float
            get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    }
    data class ReadyToInstall(
        val version: String,
        val apkPath: String,
    ) : UpdateState
    data class Failed(
        val message: String,
        val canRetryDownload: Boolean = false,
    ) : UpdateState
}

enum class InstallOutcome { INSTALLER_OPENED, NEED_PERMISSION, FAILED }

/**
 * Checks the latest GitHub Release, downloads the signed APK into app cache and hands it to the
 * system package installer. Only this updater touches the network; ledger data never leaves the device.
 */
class AppUpdater(context: Context) {
    private val appContext = context.applicationContext

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private data class UpdateInfo(
        val version: String,
        val notes: String,
        val downloadUrl: String,
        val sizeBytes: Long,
        val sha256: String?,
    )

    private var availableInfo: UpdateInfo? = null

    suspend fun check() {
        val current = _state.value
        if (current is UpdateState.Checking || current is UpdateState.Downloading) return
        _state.value = UpdateState.Checking
        withContext(Dispatchers.IO) {
            try {
                val info = fetchLatest()
                if (info == null) {
                    availableInfo = null
                    _state.value = UpdateState.UpToDate
                } else {
                    availableInfo = info
                    _state.value = UpdateState.Available(info.version, info.notes, info.sizeBytes)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                availableInfo = null
                _state.value = UpdateState.Failed(friendlyError(e, "检查更新失败，请稍后重试"))
            }
        }
    }

    suspend fun download() {
        val info = availableInfo ?: return
        if (_state.value is UpdateState.Downloading) return
        val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        val safeVersion = info.version.filter { it.isDigit() || it == '.' || it == '-' }.ifBlank { "latest" }
        val target = File(dir, "yibi-ledger-$safeVersion.apk")

        withContext(Dispatchers.IO) {
            try {
                dir.listFiles()?.forEach { existing ->
                    if (existing.absolutePath != target.absolutePath) existing.delete()
                }
                if (target.exists()) target.delete()

                _state.value = UpdateState.Downloading(info.version, 0L, info.sizeBytes)
                val conn = openConnection(info.downloadUrl)
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) throw IOException("HTTP $code")
                    val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
                    conn.inputStream.use { input ->
                        FileOutputStream(target).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var downloaded = 0L
                            var lastEmit = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                                downloaded += count
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 120L || (total > 0 && downloaded >= total)) {
                                    lastEmit = now
                                    _state.value = UpdateState.Downloading(info.version, downloaded, total)
                                }
                            }
                            output.flush()
                        }
                    }
                } finally {
                    conn.disconnect()
                }

                if (info.sizeBytes > 0 && target.length() != info.sizeBytes) {
                    throw IOException("incomplete_download")
                }
                if (!info.sha256.isNullOrBlank() && !sha256(target).equals(info.sha256, ignoreCase = true)) {
                    throw IOException("checksum_mismatch")
                }
                val archive = appContext.packageManager.getPackageArchiveInfo(target.absolutePath, 0)
                if (archive == null || archive.packageName != appContext.packageName) {
                    throw IOException("invalid_apk")
                }
                _state.value = UpdateState.ReadyToInstall(info.version, target.absolutePath)
            } catch (e: CancellationException) {
                target.delete()
                throw e
            } catch (e: Exception) {
                target.delete()
                _state.value = UpdateState.Failed(
                    message = friendlyError(e, "下载失败，请检查网络后重试"),
                    canRetryDownload = availableInfo != null,
                )
            }
        }
    }

    fun install(): InstallOutcome {
        val ready = _state.value as? UpdateState.ReadyToInstall ?: return InstallOutcome.FAILED
        val file = File(ready.apkPath)
        if (!file.exists()) {
            _state.value = UpdateState.Failed("安装包已不存在，请重新检查更新并下载")
            return InstallOutcome.FAILED
        }
        if (!appContext.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { appContext.startActivity(intent) }
            return InstallOutcome.NEED_PERMISSION
        }
        return try {
            val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            InstallOutcome.INSTALLER_OPENED
        } catch (e: Exception) {
            _state.value = UpdateState.Failed("无法打开系统安装程序，请重试")
            InstallOutcome.FAILED
        }
    }

    private fun fetchLatest(): UpdateInfo? {
        val conn = openConnection(LATEST_RELEASE_URL)
        try {
            val code = conn.responseCode
            if (code == 404) return null
            if (code != 200) throw IOException("HTTP $code")
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val version = AppVersion.normalize(json.optString("tag_name"))
            if (version.isBlank()) throw IOException("bad_version")
            if (!AppVersion.isNewer(version, BuildConfig.VERSION_NAME)) return null
            val notes = json.optString("body").trim()

            val assets = json.optJSONArray("assets") ?: JSONArray()
            var apkUrl = ""
            var sizeBytes = 0L
            var sha256: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                apkUrl = asset.optString("browser_download_url")
                sizeBytes = asset.optLong("size")
                val digest = asset.optString("digest")
                if (digest.startsWith("sha256:")) sha256 = digest.removePrefix("sha256:")
                break
            }
            if (apkUrl.isBlank()) throw IOException("no_apk")
            return UpdateInfo(version, notes, apkUrl, sizeBytes, sha256)
        } finally {
            conn.disconnect()
        }
    }

    private fun openConnection(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "yibi-ledger/${BuildConfig.VERSION_NAME}")
        }

    private fun friendlyError(error: Throwable, fallback: String): String {
        val message = error.message.orEmpty()
        return when {
            message.contains("no_apk") -> "新版本暂未提供安装包"
            message.contains("checksum_mismatch") || message.contains("invalid_apk") ->
                "安装包校验失败，请重新下载"
            message.contains("incomplete_download") -> "下载不完整，请重试"
            error is UnknownHostException || error is ConnectException || error is SocketTimeoutException ->
                "无法连接 GitHub，请检查网络后重试"
            message.contains("HTTP 403") || message.contains("HTTP 429") ->
                "GitHub 请求过于频繁，请稍后再试"
            else -> fallback
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/nikexiaobai/yibi-ledger/releases/latest"
    }
}
