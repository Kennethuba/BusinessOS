package com.example.businessos.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import com.example.businessos.ui.components.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.businessos.ui.util.AppLanguageManager.tr
import com.example.businessos.util.AppUpdater
import kotlinx.coroutines.launch

private enum class UpdateState { CHECKING, UP_TO_DATE, AVAILABLE, OFFLINE, DOWNLOADING, FAILED, NEEDS_PERMISSION }

/** "App update": checks for a newer build, downloads it and opens the Android installer. */
@Composable
fun UpdateForm(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(UpdateState.CHECKING) }
    var info by remember { mutableStateOf<AppUpdater.Info?>(null) }
    var progress by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        val latest = AppUpdater.latest()
        info = latest
        state = when {
            latest == null -> UpdateState.OFFLINE
            latest.versionCode > AppUpdater.installedVersion(context) -> UpdateState.AVAILABLE
            else -> UpdateState.UP_TO_DATE
        }
    }

    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(tr("App update", "Sasisho la programu"), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${tr("Installed version", "Toleo lililosakinishwa")}: ${AppUpdater.installedName(context)} (${AppUpdater.installedVersion(context)})")
                when (state) {
                    UpdateState.CHECKING -> Text(tr("Checking for a new version...", "Inatafuta toleo jipya..."))
                    UpdateState.UP_TO_DATE -> Text(tr("You have the newest version.", "Una toleo jipya zaidi."))
                    UpdateState.OFFLINE -> Text(tr("Could not reach the update server. Check your internet and try again.", "Imeshindwa kufikia seva. Angalia intaneti kisha jaribu tena."))
                    UpdateState.AVAILABLE -> {
                        Text(tr("A new version is ready: build ${info?.versionCode}.", "Toleo jipya liko tayari: build ${info?.versionCode}."), fontWeight = FontWeight.Bold)
                        info?.notes?.takeIf { it.isNotBlank() }?.let { Text(it) }
                        Text(tr("Your data stays on the phone. It is a good idea to make a backup first (More > Backup).", "Data yako inabaki kwenye simu. Ni vizuri kuhifadhi nakala kwanza (Zaidi > Hifadhi nakala)."))
                        Button(onClick = {
                            val i = info ?: return@Button
                            state = UpdateState.DOWNLOADING
                            scope.launch {
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { BackupRestoreHelper.autoBackup(context) }
                                val file = AppUpdater.download(context, i) { progress = it }
                                state = if (file == null) UpdateState.FAILED
                                else if (AppUpdater.install(context, file)) UpdateState.AVAILABLE else UpdateState.NEEDS_PERMISSION
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text(tr("Download and install", "Pakua na usakinishe")) }
                    }
                    UpdateState.DOWNLOADING -> {
                        Text(tr("Downloading... $progress%", "Inapakua... $progress%"))
                        LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                    UpdateState.FAILED -> Text(tr("The download failed. Check your internet and try again.", "Kupakua kumeshindwa. Angalia intaneti kisha jaribu tena."))
                    UpdateState.NEEDS_PERMISSION -> Text(tr(
                        "Android needs your permission first. Allow \"Install unknown apps\" for this app on the screen that opened, go back, then tap Download and install again.",
                        "Android inahitaji ruhusa yako kwanza. Ruhusu \"Sakinisha programu zisizojulikana\" kwa programu hii kwenye skrini iliyofunguka, rudi, kisha gusa Pakua na usakinishe tena."
                    ))
                }
                if (state == UpdateState.NEEDS_PERMISSION) {
                    Button(onClick = { state = UpdateState.AVAILABLE }, modifier = Modifier.fillMaxWidth()) { Text(tr("Back", "Rudi")) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(tr("Close", "Funga")) } }
    )
}
