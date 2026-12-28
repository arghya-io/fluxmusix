package com.fluxmusic.app.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import com.fluxmusic.app.utils.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun UpdateInstallSection(latestVersion: String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var method by rememberPreference(InstallMethodKey, InstallMethod.SYSTEM.name)
    var progress by remember { mutableStateOf<Float?>(null) }
    var apk by remember { mutableStateOf<File?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    fun install(file: File) {
        runCatching { ApkInstallUtil.installApk(context, file, InstallMethod.valueOf(method)) }
            .onFailure { message = it.message }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Install method", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InstallMethod.values().forEach {
                FilterChip(
                    selected = method == it.name,
                    onClick = { method = it.name },
                    label = { Text(if (it == InstallMethod.SYSTEM) "System Installer" else "External Installer") },
                )
            }
        }
        progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (latestVersion != null && compareVersions(latestVersion, com.fluxmusic.app.BuildConfig.VERSION_NAME) > 0) {
            Button(
                enabled = progress == null,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val ready = apk
                    if (ready != null && ready.exists()) {
                        install(ready)
                    } else scope.launch {
                        message = null
                        progress = 0f
                        try {
                            val file = ApkInstallUtil.download(context) { progress = it }
                            apk = file
                            install(file)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            message = e.message
                        }
                        progress = null
                    }
                },
            ) { Text(if (apk == null) "Download and install" else "Install") }
            TextButton(onClick = {
                scope.launch {
                    context.dataStore.edit {
                        it[SkippedUpdateVersionsKey] = it[SkippedUpdateVersionsKey].orEmpty() + latestVersion
                    }
                    message = "Notifications off for $latestVersion"
                }
            }) { Text("Skip this version") }
        }
    }
}
