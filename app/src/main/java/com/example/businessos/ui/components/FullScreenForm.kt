package com.example.businessos.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.businessos.ui.theme.DarkBackground
import com.example.businessos.ui.theme.TextPrimary

/**
 * A full-screen form. Same shape as AlertDialog (title, body, confirm, dismiss) so any
 * pop-up can become a full screen form: a close button and title on top, the fields in a
 * scrolling middle, and the buttons pinned to the bottom above the keyboard.
 */
@Composable
fun FullScreenForm(
    onDismissRequest: () -> Unit,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    confirmButton: @Composable () -> Unit = {},
    dismissButton: (@Composable () -> Unit)? = null,
    containerColor: Color = DarkBackground
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = DarkBackground, contentColor = TextPrimary) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                // Dark strip behind the status bar so its icons stay readable
                Spacer(
                    Modifier.fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars)
                        .background(com.example.businessos.ui.theme.BurgundyDark)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismissRequest) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = TextPrimary)
                    }
                    androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { title?.invoke() }
                    // The action sits at the top, like a Save in a full-screen dialog: the bottom of a
                    // dialog window can end up under the phone's navigation bar on some phones.
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
                        confirmButton()
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    text?.invoke()
                    // Room at the end so the last field is never stuck under the phone's buttons.
                    Spacer(Modifier.fillMaxWidth().height(120.dp))
                }
            }
        }
    }
}
