package app.wadatefixer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.wadatefixer.core.Plan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UiState {
    data object NeedsPermission : UiState
    data class Scanning(val directories: Int, val matches: Int) : UiState
    data class Preview(val plan: Plan) : UiState
    data class Applying(val phase: Phase, val done: Int, val total: Int) : UiState {
        enum class Phase { CHANGING_DATES, UPDATING_INDEX }
    }
    data class Done(val run: DateFixPipeline.RunResult, val wasTest: Boolean) : UiState
    data class Failed(val message: String) : UiState
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val pipeline = DateFixPipeline(app)
    private val _state = MutableStateFlow<UiState>(UiState.NeedsPermission)
    val state: StateFlow<UiState> = _state.asStateFlow()

    companion object {
        const val TEST_RUN_SIZE = 5

        /** Limits UI updates to roughly every 25 files. */
        private fun shouldReport(done: Int, total: Int) = done == total || done % 25 == 0
    }

    /** Called on every resume: the user may have just granted (or revoked) All files access. */
    fun onResume(hasPermission: Boolean) {
        val current = _state.value
        when {
            !hasPermission -> if (current !is UiState.Applying) _state.value = UiState.NeedsPermission
            current is UiState.NeedsPermission -> scan()
        }
    }

    fun scan() {
        _state.value = UiState.Scanning(0, 0)
        viewModelScope.launch {
            _state.value = try {
                val plan = withContext(Dispatchers.IO) {
                    pipeline.scan { p -> _state.value = UiState.Scanning(p.directoriesScanned, p.matchesFound) }
                }
                UiState.Preview(plan)
            } catch (e: Exception) {
                UiState.Failed("Scan failed: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun applyTest() = apply(limit = TEST_RUN_SIZE)

    fun applyAll() = apply(limit = null)

    private fun apply(limit: Int?) {
        val preview = _state.value as? UiState.Preview ?: return
        val changes = preview.plan.toChange
        if (changes.isEmpty()) return
        val total = limit?.coerceAtMost(changes.size) ?: changes.size
        _state.value = UiState.Applying(UiState.Applying.Phase.CHANGING_DATES, 0, total)
        viewModelScope.launch {
            _state.value = try {
                val run = withContext(Dispatchers.IO) {
                    pipeline.apply(
                        changes,
                        limit,
                        onApplyProgress = { d, t -> if (shouldReport(d, t)) _state.value = UiState.Applying(UiState.Applying.Phase.CHANGING_DATES, d, t) },
                        onIndexProgress = { d, t -> if (shouldReport(d, t)) _state.value = UiState.Applying(UiState.Applying.Phase.UPDATING_INDEX, d, t) },
                    )
                }
                UiState.Done(run, wasTest = limit != null)
            } catch (e: Exception) {
                UiState.Failed("Applying changes failed: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }
}
