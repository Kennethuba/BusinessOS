package com.example.businessos.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.businessos.data.local.entity.ItemEntity
import com.example.businessos.data.local.entity.ItemSizeEntity
import com.example.businessos.ui.theme.StatusRed
import com.example.businessos.ui.theme.TextMuted
import com.example.businessos.util.ListScanner
import com.example.businessos.util.ScannedLine
import com.example.businessos.ui.util.AppLanguageManager.tr
import kotlinx.coroutines.launch
import java.io.File

/**
 * "Scan a list": take a photo of a handwritten or printed list, or pick one from the gallery. The phone reads it
 * (no internet needed), matches the names and sizes to the shop's own stock, and hands the lines back.
 */
@Composable
fun ScanListButtons(
    items: List<ItemEntity>,
    sizesByItem: Map<String, List<ItemSizeEntity>>,
    onScanned: (List<ScannedLine>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }

    fun read(uri: Uri) {
        busy = true; problem = null
        scope.launch {
            try {
                val lines = ListScanner.readLines(context, uri)
                if (lines.isEmpty()) problem = tr("Could not read any writing. Try again in good light, with the page flat.", "Haikusoma maandishi. Jaribu tena penye mwanga, karatasi ikiwa tambarare.")
                else onScanned(ListScanner.match(lines, items, sizesByItem))
            } catch (e: Exception) {
                problem = tr("Could not read the photo.", "Imeshindwa kusoma picha.")
            }
            busy = false
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = photoUri
        if (ok && uri != null) read(uri)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) read(uri) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                enabled = !busy, modifier = Modifier.weight(1f),
                onClick = {
                    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                    val file = File(dir, "scan-${System.currentTimeMillis()}.jpg")
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    photoUri = uri
                    camera.launch(uri)
                }
            ) { Text(if (busy) tr("Reading…", "Inasoma…") else tr("Scan a list", "Piga picha orodha"), fontSize = 14.sp) }
            OutlinedButton(enabled = !busy, modifier = Modifier.weight(1f), onClick = { gallery.launch("image/*") }) {
                Text(tr("From gallery", "Kutoka galari"), fontSize = 14.sp)
            }
        }
        problem?.let { Text(it, color = StatusRed, fontSize = 13.sp) }
    }
}

/** Lines the scan could not match to stock, each with a button to create that item. */
@Composable
fun UnmatchedNote(lines: List<ScannedLine>, onCreate: (String) -> Unit = {}) {
    val missing = lines.filter { it.item == null }.map { it.text }
    if (missing.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(tr("Not found in your stock:", "Hazipo kwenye akiba:"), color = TextMuted, fontSize = 12.sp)
        missing.forEach { text ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(text, modifier = Modifier.weight(1f), fontSize = 14.sp)
                androidx.compose.material3.TextButton(onClick = { onCreate(text.filter { !it.isDigit() }.trim()) }) { Text(tr("Create item", "Unda bidhaa")) }
            }
        }
    }
}
