package dev.russell.audiolimit.ui.rules

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.russell.audiolimit.AppGraph
import dev.russell.audiolimit.data.AppEntry
import dev.russell.audiolimit.data.RuleJson
import dev.russell.audiolimit.domain.Rule
import dev.russell.audiolimit.domain.RuleKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime

class EditRuleViewModel(
    private val graph: AppGraph,
    private val saved: SavedStateHandle,
    private val ruleId: Long,
    presetPackage: String?,
) : ViewModel() {
    // Mirrored into saved state, so unsaved edits survive the process being killed in the background.
    private var draftState by mutableStateOf(saved.get<String>(DRAFT)?.let(RuleJson::decode))

    /** The rule being edited. Saving still goes through LockGuard, against the stored rule. */
    var draft: Rule?
        get() = draftState
        private set(value) {
            draftState = value
            saved[DRAFT] = value?.let(RuleJson::encode)
        }
    var error by mutableStateOf<String?>(null)
        private set
    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set
    var mediaPackages by mutableStateOf<Set<String>>(emptySet())
        private set

    val isNew get() = ruleId == 0L

    /**
     * Set from a Save/Delete tap until it fails, and kept after success: the screen still takes taps
     * while it animates out, and a second save would insert a duplicate rule and pop twice.
     */
    private var busy = false

    /** Set while this rule is blocking or warning; the editor then only accepts stricter changes. */
    val lockedUntil: StateFlow<ZonedDateTime?> = graph.enforcer.evaluation
        .map { it.statusOf(ruleId)?.frozenUntil }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            if (draft == null) draft = if (isNew) {
                Rule(
                    name = presetPackage?.let { graph.apps.label(it) } ?: "",
                    kind = RuleKind.APP,
                    packages = setOfNotNull(presetPackage),
                    limitMinutes = 60,
                )
            } else {
                graph.rules.get(ruleId)
            }
            mediaPackages = graph.usage.mediaPackages()
            apps = withContext(Dispatchers.IO) { graph.apps.launchableApps() }
        }
    }

    fun label(pkg: String) = graph.apps.label(pkg)

    fun update(transform: (Rule) -> Rule) {
        draft = draft?.let(transform)
        error = null
    }

    fun save(onDone: () -> Unit) {
        val rule = draft ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            error = graph.guard.saveRule(rule)
            if (error == null) onDone() else busy = false
        }
    }

    fun delete(onDone: () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            error = graph.guard.deleteRule(ruleId)
            if (error == null) onDone() else busy = false
        }
    }

    private companion object {
        const val DRAFT = "draft"
    }
}
