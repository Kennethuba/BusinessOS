package com.example.businessos.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ChatLine(val fromOwner: Boolean, val text: String)

data class PendingAction(val toolId: String, val name: String, val input: JSONObject, val summary: String)

data class AssistantUiState(
    val lines: List<ChatLine> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
    val pending: PendingAction? = null,
    val ready: Boolean = false
)

class AssistantViewModel(
    private val backend: AssistantBackend,
    private val keys: AssistantKeyStore,
    private val tools: AssistantTools
) : ViewModel() {

    private val _state = MutableStateFlow(AssistantUiState(ready = keys.ready))
    val state: StateFlow<AssistantUiState> = _state

    private var history = JSONArray()
    private var heldResults = JSONArray()

    fun savedKey(): String = keys.apiKey

    fun saveKey(key: String, agreed: Boolean) {
        keys.apiKey = key
        keys.agreed = agreed
        _state.update { it.copy(ready = keys.ready, error = null) }
    }

    fun newChat() {
        history = JSONArray(); heldResults = JSONArray()
        _state.update { AssistantUiState(ready = keys.ready) }
    }

    fun ask(text: String) {
        val q = text.trim()
        if (q.isEmpty() || _state.value.busy || _state.value.pending != null) return
        history.put(JSONObject().put("role", "user").put("content", q))
        _state.update { it.copy(lines = it.lines + ChatLine(true, q), busy = true, error = null) }
        viewModelScope.launch { drive() }
    }

    fun confirm(yes: Boolean) {
        val p = _state.value.pending ?: return
        _state.update { it.copy(pending = null, busy = true) }
        viewModelScope.launch {
            val result = if (yes) tools.run(p.name, p.input) else "The owner chose not to do this."
            if (yes) addLine(false, if (result == "Saved.") "Done. ${p.summary}" else result)
            heldResults.put(toolResult(p.toolId, result))
            history.put(JSONObject().put("role", "user").put("content", heldResults))
            heldResults = JSONArray()
            drive()
        }
    }

    private fun toolResult(id: String, text: String) =
        JSONObject().put("type", "tool_result").put("tool_use_id", id).put("content", text)

    private fun addLine(owner: Boolean, text: String) {
        if (text.isBlank()) return
        _state.update { it.copy(lines = it.lines + ChatLine(owner, text.trim())) }
    }

    private fun system(): String {
        val today = SimpleDateFormat("EEEE d MMMM yyyy", Locale.ENGLISH).format(Date())
        return """You are the assistant inside BusinessOS, an offline business app used by a small Kenyan business owner. Today is $today. Amounts are Kenya shillings.
Answer from the app's own data using the tools. Never guess figures: call a tool, and if no tool covers the question, say the app does not show that yet.
Use web_search only when the app cannot answer (for example a general business or tax question), and say when an answer came from the web.
To record an expense, call record_expense once you have the type, description, amount and where it was paid from; ask for what is missing. The owner confirms on screen, so do not ask again in words.
Reply in the language the owner writes in (English or Swahili). Keep answers short and plain, with no icons or emojis, and only use lists for several figures."""
    }

    private suspend fun drive() {
        repeat(8) {
            val res = backend.send(system(), history, tools.definitions()).getOrElse { e ->
                _state.update { it.copy(busy = false, error = e.message ?: "Something went wrong.") }
                // Drop a dangling owner turn so the chat can continue after an error.
                if (history.length() > 0 && history.getJSONObject(history.length() - 1).optString("role") == "user") {
                    history.remove(history.length() - 1)
                }
                return
            }
            val content = res.optJSONArray("content") ?: JSONArray()
            history.put(JSONObject().put("role", "assistant").put("content", content))
            val text = StringBuilder()
            val uses = ArrayList<JSONObject>()
            for (i in 0 until content.length()) {
                val b = content.getJSONObject(i)
                when (b.optString("type")) {
                    "text" -> text.append(b.optString("text"))
                    "tool_use" -> uses.add(b)
                }
            }
            addLine(false, text.toString())
            when (res.optString("stop_reason")) {
                "pause_turn" -> return@repeat
                "tool_use" -> {
                    if (!handleTools(uses)) return
                }
                else -> { _state.update { it.copy(busy = false) }; return }
            }
        }
        _state.update { it.copy(busy = false, error = "That took too many steps. Try asking in a simpler way.") }
    }

    /** Runs the reads; returns false when it stopped to ask the owner to confirm an action. */
    private suspend fun handleTools(uses: List<JSONObject>): Boolean {
        val results = JSONArray()
        var action: JSONObject? = null
        for (u in uses) {
            val name = u.optString("name"); val id = u.optString("id")
            val input = u.optJSONObject("input") ?: JSONObject()
            if (name in AssistantTools.ACTION_TOOLS) {
                if (action == null) action = u else results.put(toolResult(id, "Skipped. One action at a time."))
            } else {
                results.put(toolResult(id, tools.run(name, input)))
            }
        }
        if (action != null) {
            val input = action.optJSONObject("input") ?: JSONObject()
            heldResults = results
            _state.update {
                it.copy(
                    busy = false,
                    pending = PendingAction(action.optString("id"), action.optString("name"), input,
                        tools.describeAction(action.optString("name"), input))
                )
            }
            return false
        }
        history.put(JSONObject().put("role", "user").put("content", results))
        return true
    }
}
