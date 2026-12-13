package com.example.pulse.update

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Available(val info: ReleaseInfo) : UpdateState
    data class Downloading(val info: ReleaseInfo, val fraction: Float?) : UpdateState
    data class Downloaded(val info: ReleaseInfo, val file: File) : UpdateState
    data object Failed : UpdateState
}

/**
 * Проверка обновлений через GitHub Releases при холодном старте.
 * Debug-сборки проверку пропускают: их подпись не совпадает с релизной.
 * Отклонённая пользователем версия запоминается и больше не предлагается.
 */
class UpdateController(
    context: Context,
    private val fetchLatest: suspend () -> ReleaseInfo? = { defaultFetchLatest() },
    private val downloadApk: suspend (ReleaseInfo, File, (Float?) -> Unit) -> Boolean =
        { info, dest, onProgress -> defaultDownload(info, dest, onProgress) },
    private val debuggableOverride: Boolean? = null
) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private fun isDebuggable(): Boolean =
        debuggableOverride ?: (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)

    fun currentVersionName(): String =
        appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName ?: "0"

    suspend fun checkOnLaunch() {
        if (isDebuggable() || _state.value is UpdateState.Downloading) return
        _state.value = UpdateState.Checking
        val info = runCatching { fetchLatest() }.getOrNull()
        if (info == null || !GitHubReleases.isNewerVersion(currentVersionName(), info.tagName)) {
            _state.value = UpdateState.Idle
            return
        }
        if (prefs.getString(KEY_DISMISSED_VERSION, null) == info.tagName) {
            _state.value = UpdateState.Idle
            return
        }
        val existing = destinationFile(info)
        _state.value = if (existing.isFile && existing.length() > 0) {
            UpdateState.Downloaded(info, existing)
        } else {
            UpdateState.Available(info)
        }
    }

    fun dismiss(info: ReleaseInfo) {
        prefs.edit().putString(KEY_DISMISSED_VERSION, info.tagName).apply()
        _state.value = UpdateState.Idle
    }

    suspend fun download(info: ReleaseInfo) {
        _state.value = UpdateState.Downloading(info, null)
        val dest = destinationFile(info)
        val ok = runCatching {
            downloadApk(info, dest) { fraction ->
                _state.value = UpdateState.Downloading(info, fraction)
            }
        }.getOrDefault(false)
        _state.value = if (ok && dest.isFile) {
            UpdateState.Downloaded(info, dest)
        } else {
            dest.delete()
            UpdateState.Failed
        }
    }

    fun acknowledgeFailure() {
        _state.value = UpdateState.Idle
    }

    /**
     * Открывает установщик. Если установка из неизвестных источников запрещена,
     * открывает настройки системы и возвращает false — пользователь вернётся сам.
     */
    fun install(file: File): Boolean {
        if (Build.VERSION.SDK_INT >= 26 && !appContext.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(
                android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { appContext.startActivity(intent) }
            return false
        }
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { appContext.startActivity(intent) }.isSuccess
    }

    private fun destinationFile(info: ReleaseInfo): File {
        val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        val safeName = info.apkName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "update.apk" }
        return File(dir, safeName)
    }

    companion object {
        private const val PREFS_NAME = "pulse_settings"
        private const val KEY_DISMISSED_VERSION = "update_dismissed_version"

        suspend fun defaultFetchLatest(): ReleaseInfo? = withContext(Dispatchers.IO) {
            runCatching {
                val connection = URL(GitHubReleases.LATEST_RELEASES_URL).openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 10_000
                    connection.readTimeout = 10_000
                    connection.setRequestProperty("Accept", "application/vnd.github+json")
                    connection.setRequestProperty("User-Agent", "Ritm-Android")
                    if (connection.responseCode !in 200..299) return@runCatching null
                    val json = connection.inputStream.bufferedReader().use { it.readText() }
                    GitHubReleases.parseLatestRelease(json)
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()
        }

        suspend fun defaultDownload(
            info: ReleaseInfo,
            dest: File,
            onProgress: (Float?) -> Unit
        ): Boolean = withContext(Dispatchers.IO) {
            runCatching {
                dest.parentFile?.mkdirs()
                val connection = URL(info.apkUrl).openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 15_000
                    connection.readTimeout = 30_000
                    connection.setRequestProperty("User-Agent", "Ritm-Android")
                    if (connection.responseCode !in 200..299) return@runCatching false
                    val total = connection.contentLengthLong.takeIf { it > 0 }
                    var downloaded = 0L
                    connection.inputStream.use { input ->
                        dest.outputStream().use { out ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val n = input.read(buffer)
                                if (n == -1) break
                                out.write(buffer, 0, n)
                                downloaded += n
                                if (total != null) onProgress(downloaded.toFloat() / total)
                            }
                        }
                    }
                    dest.isFile && dest.length() > 0
                } finally {
                    connection.disconnect()
                }
            }.getOrDefault(false)
        }
    }
}
