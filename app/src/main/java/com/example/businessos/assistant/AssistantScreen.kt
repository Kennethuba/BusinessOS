package com.example.businessos.assistant

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.businessos.ui.components.Button
import com.example.businessos.ui.components.Card
import com.example.businessos.ui.components.FullScreenForm
import com.example.businessos.ui.theme.StatusRed
import com.example.businessos.ui.theme.TextMuted
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.TextSecondary

/** Chat with the business assistant. Typing box at the top, newest message first. */
@Composable
fun AssistantScreen(viewModel: AssistantViewModel, onClose: () -> Unit) {
    val state by viewModel.state.collectAsState()
    var changingKey by remember { mutableStateOf(false) }

    FullScreenForm(
        onDismissRequest = onClose,
        title = { Text("Assistant", fontWeight = FontWeight.Bold) },
        confirmButton = { Button(onClick = onClose) { Text("Close") } },
        dismissButton = if (state.ready && !changingKey) {
            { Button(onClick = { viewModel.newChat() }) { Text("New chat") } }
        } else null,
        text = {
            if (!state.ready || changingKey) {
                KeySetup(viewModel, onDone = { changingKey = false })
            } else {
                Chat(viewModel, state, onChangeKey = { changingKey = true })
            }
        }
    )
}

@Composable
private fun KeySetup(viewModel: AssistantViewModel, onDone: () -> Unit) {
    var key by remember { mutableStateOf(viewModel.savedKey()) }
    var agreed by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "The assistant answers questions and records expenses for you. It thinks on Claude's servers, so it needs internet and a Claude API key. " +
                "Everything else in the app keeps working offline.",
            color = TextSecondary
        )
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text("Claude API key") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "The key is kept only on this phone. When you ask something, your question and the business figures needed to answer it are sent to Claude. " +
                "Passwords and PINs are never sent.",
            color = TextMuted
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = agreed, onCheckedChange = { agreed = it })
            Text("I agree to this", color = TextPrimary)
        }
        Button(
            onClick = { viewModel.saveKey(key, agreed); onDone() },
            enabled = key.isNotBlank() && agreed
        ) { Text("Save and start") }
    }
}

@Composable
private fun Chat(viewModel: AssistantViewModel, state: AssistantUiState, onChangeKey: () -> Unit) {
    var input by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text("Ask or tell me what to do") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 1,
            maxLines = 4
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { viewModel.ask(input); input = "" },
                enabled = input.isNotBlank() && !state.busy && state.pending == null
            ) { Text("Send") }
            if (state.busy) Text("Working...", color = TextMuted)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onChangeKey) { Text("Change key") }
        }

        state.pending?.let { p ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Please confirm", fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(p.summary, color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { viewModel.confirm(true) }) { Text("Confirm") }
                        Button(onClick = { viewModel.confirm(false) }) { Text("Cancel") }
                    }
                }
            }
        }

        state.error?.let { Text(it, color = StatusRed) }

        if (state.lines.isEmpty() && state.pending == null) {
            Text(
                "Try: how much did I sell today? / which stock is low? / who owes me? / record an expense of 500 for transport from cash.",
                color = TextMuted
            )
        }

        state.lines.asReversed().forEach { line ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        if (line.fromOwner) "You" else "Assistant",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted
                    )
                    Text(line.text, color = TextPrimary)
                }
            }
        }
    }
}
