package com.example.businessos.ui.components

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.businessos.BusinessOsApplication
import com.example.businessos.ui.theme.StatusRed
import com.example.businessos.ui.util.AppLanguageManager.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun PasswordField(label: String, value: String, onChange: (String) -> Unit) = OutlinedTextField(
    value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    modifier = Modifier.fillMaxWidth()
)

/** Make a backup file, locked with a password unless it is left empty. */
@Composable
fun BackupForm(onClose: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as BusinessOsApplication
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text(tr("Back up", "Hifadhi nakala"), fontWeight = FontWeight.Bold) },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                if (password != again) { error = tr("The two passwords are different", "Nywila hazifanani"); return@TextButton }
                if (password.isNotEmpty() && password.length < 6) { error = tr("Use at least 6 characters", "Tumia herufi 6 au zaidi"); return@TextButton }
                busy = true
                scope.launch {
                    val problem = withContext(Dispatchers.IO) { BackupRestoreHelper.exportDatabaseBackup(context, app.database, password) }
                    busy = false
                    if (problem == null) onClose() else error = problem
                }
            }) { Text(tr("Back up", "Hifadhi")) }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                error?.let { Text(it, color = StatusRed, fontWeight = FontWeight.Bold) }
                Text(tr(
                    "Your records and pictures go into one file. Send it somewhere off this phone, such as your own email or Drive.",
                    "Rekodi na picha zako zinawekwa kwenye faili moja. Itume nje ya simu hii, kwa mfano barua pepe au Drive."
                ))
                PasswordField(tr("Password", "Nywila"), password) { password = it }
                PasswordField(tr("Password again", "Nywila tena"), again) { again = it }
                Text(tr(
                    "Without a password anyone who gets the file can read your customers' details. If you forget the password the file cannot be opened.",
                    "Bila nywila yeyote anayepata faili anaweza kusoma maelezo ya wateja. Ukisahau nywila faili haiwezi kufunguliwa."
                ))
            }
        }
    )
}

/** Confirm and restore the chosen backup, asking for its password if it is locked. */
@Composable
fun RestoreForm(uri: Uri, onClose: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as BusinessOsApplication
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var locked by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun restarted(context: Context) = BackupRestoreHelper.restartApp(context)

    FullScreenForm(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(tr("Restore a backup", "Rudisha nakala"), fontWeight = FontWeight.Bold) },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                error = null
                scope.launch {
                    // Copying a database can take seconds: do it off the main thread so the app never freezes.
                    val result = withContext(Dispatchers.IO) { BackupRestoreHelper.restoreDatabaseFromUri(context, uri, password) }
                    busy = false
                    when (result) {
                        is BackupRestoreHelper.RestoreResult.Success -> { app.authRepository.logout(); restarted(context) }
                        // The database was closed to try the restore, so start fresh with the old data.
                        is BackupRestoreHelper.RestoreResult.RolledBack -> {
                            android.widget.Toast.makeText(context, result.reason, android.widget.Toast.LENGTH_LONG).show()
                            restarted(context)
                        }
                        is BackupRestoreHelper.RestoreResult.NeedsPassword -> {
                            locked = true
                            if (result.wrong) error = tr("That password does not open this file", "Nywila hiyo haifungui faili hii")
                        }
                        is BackupRestoreHelper.RestoreResult.Failure -> error = result.reason
                    }
                }
            }) { Text(tr("Restore", "Rudisha")) }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                error?.let { Text(it, color = StatusRed, fontWeight = FontWeight.Bold) }
                Text(tr(
                    "This replaces all data on this phone with the backup. The file is checked first, and your current data is kept if anything goes wrong. The app will restart.",
                    "Hii inabadilisha data yote kwenye simu hii na nakala. Faili hukaguliwa kwanza, na data yako ya sasa hubaki ikiwa kuna tatizo. Programu itaanza upya."
                ))
                if (locked) PasswordField(tr("This file is locked. Password", "Faili imefungwa. Nywila"), password) { password = it }
            }
        }
    )
}
