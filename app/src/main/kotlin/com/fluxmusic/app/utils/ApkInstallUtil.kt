package com.fluxmusic.app.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

enum class InstallMethod { SYSTEM, EXTERNAL }

val InstallMethodKey = stringPreferencesKey("installMethod")

object ApkInstallUtil {
    private const val LATEST = "https://api.github.com/repos/arghya-io/fluxmusix/releases/latest"

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 30000
    }

    private fun findApkUrl(): String {
        val assets = JSONObject(open(LATEST).inputStream.bufferedReader().use { it.readText() }).getJSONArray("assets")
        val apks = (0 until assets.length()).map { assets.getJSONObject(it) }
            .filter { it.getString("name").endsWith(".apk") }
        val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
        fun named(part: String) = apks.firstOrNull { it.getString("name").contains(part, ignoreCase = true) }
        val match = (if (abi == "arm64-v8a") named("arm64") else named(abi))
            ?: named("universal") ?: named("FluxMusix.apk") ?: apks.singleOrNull()
        return requireNotNull(match) { "No compatible APK in the latest release" }.getString("browser_download_url")
    }

    suspend fun download(context: Context, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val target = File(context.cacheDir, "update.apk")
        val partial = File(context.cacheDir, "update.apk.part")
        val connection = open(findApkUrl())
        check(connection.responseCode == 200) { "Download failed: HTTP ${connection.responseCode}" }
        val total = connection.contentLengthLong
        connection.inputStream.use { input ->
            partial.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    done += read
                    if (total > 0) onProgress(done.toFloat() / total)
                }
                check(total <= 0 || done == total) { "Download incomplete" }
            }
        }
        target.delete()
        check(partial.renameTo(target)) { "Could not save the APK" }
        target
    }

    fun installApk(context: Context, file: File, method: InstallMethod) {
        check(file.exists()) { "APK is missing" }
        if (method == InstallMethod.SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val intent = if (method == InstallMethod.EXTERNAL) {
            Intent.createChooser(view, "Install with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else view
        context.startActivity(intent)
    }
}
