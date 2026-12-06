package com.vidget.app.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vidget.app.data.ScriptWidgetStore
import com.vidget.app.data.WidgetPreferencesRepository
import com.vidget.app.data.WidgetUiState
import com.vidget.app.js.JsEngine
import com.vidget.app.js.JsExecutionResult
import com.vidget.app.model.WidgetCustomization
import com.vidget.app.model.WidgetData
import com.vidget.app.widget.WidgetColorUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ExecutionStatus {
  data object Idle : ExecutionStatus

  data object Running : ExecutionStatus

  data class PreviewReady(val data: WidgetData) : ExecutionStatus

  data class Applied(val data: WidgetData) : ExecutionStatus

  data class Error(val message: String) : ExecutionStatus
}

data class MainScreenUiState(
  val isLoading: Boolean = true,
  val script: String = MainScreenViewModel.DEFAULT_SCRIPT,
  val previewData: WidgetData? = null,
  val customization: WidgetCustomization = WidgetCustomization(),
  val backgroundColorInput: String = "",
  val textColorInput: String = "",
  val isImportingImage: Boolean = false,
  val imageError: Boolean = false,
  val executionStatus: ExecutionStatus = ExecutionStatus.Idle,
  val isApplying: Boolean = false,
)

class MainScreenViewModel(
  private val store: ScriptWidgetStore,
  private val jsEngine: JsEngine = JsEngine(),
  private val onSchedulePeriodicWork: () -> Unit = {},
  private val livePreviewDebounceMs: Long = DEFAULT_DEBOUNCE_MS,
) : ViewModel() {

  private val _uiState = MutableStateFlow(MainScreenUiState())
  val uiState: StateFlow<MainScreenUiState> = _uiState.asStateFlow()

  private var previewJob: Job? = null

  init {
    loadInitialState()
  }

  private fun loadInitialState() {
    viewModelScope.launch {
      val savedScript = store.getSavedScript()
      val savedWidgetState = store.getWidgetState()
      val customization = savedWidgetState.customization
      val initialScript = savedScript ?: DEFAULT_SCRIPT
      val initialPreviewData =
        when (savedWidgetState) {
          is WidgetUiState.Empty -> null
          is WidgetUiState.Ready -> savedWidgetState.data
          is WidgetUiState.Error -> savedWidgetState.lastData
        }
      val initialStatus =
        when (savedWidgetState) {
          is WidgetUiState.Empty -> ExecutionStatus.Idle
          is WidgetUiState.Ready -> ExecutionStatus.Applied(savedWidgetState.data)
          is WidgetUiState.Error -> ExecutionStatus.Error(savedWidgetState.message)
        }

      _uiState.value =
        MainScreenUiState(
          isLoading = false,
          script = initialScript,
          previewData = initialPreviewData,
          customization = customization,
          backgroundColorInput = customization.backgroundColorHex.orEmpty(),
          textColorInput = customization.textColorHex.orEmpty(),
          executionStatus = initialStatus,
          isApplying = false,
        )

      if (savedScript == null) {
        executePreview(initialScript)
      }
    }
  }

  fun onScriptChanged(newScript: String) {
    _uiState.update { it.copy(script = newScript) }
    previewJob?.cancel()
    previewJob =
      viewModelScope.launch {
        if (livePreviewDebounceMs > 0L) {
          delay(livePreviewDebounceMs)
        }
        executePreview(newScript)
      }
  }

  fun onTestScript() {
    previewJob?.cancel()
    val script = _uiState.value.script
    previewJob =
      viewModelScope.launch {
        executePreview(script)
      }
  }

  fun onResetSample() {
    previewJob?.cancel()
    _uiState.update { it.copy(script = DEFAULT_SCRIPT) }
    previewJob =
      viewModelScope.launch {
        executePreview(DEFAULT_SCRIPT)
      }
  }

  fun onBackgroundColorPresetSelected(hex: String?) {
    val normalized = WidgetColorUtils.normalizeHexOrNull(hex)
    _uiState.update { state ->
      state.copy(
        backgroundColorInput = normalized.orEmpty(),
        customization = state.customization.copy(backgroundColorHex = normalized),
      )
    }
    persistColors()
  }

  fun onBackgroundColorInputChanged(rawInput: String) {
    val normalized = WidgetColorUtils.normalizeHexOrNull(rawInput)
    _uiState.update { state ->
      val updatedBg =
        when {
          rawInput.isBlank() -> null
          normalized != null -> normalized
          else -> state.customization.backgroundColorHex
        }
      state.copy(
        backgroundColorInput = rawInput,
        customization = state.customization.copy(backgroundColorHex = updatedBg),
      )
    }
    if (rawInput.isBlank() || normalized != null) {
      persistColors()
    }
  }

  fun onTextColorPresetSelected(hex: String?) {
    val normalized = WidgetColorUtils.normalizeHexOrNull(hex)
    _uiState.update { state ->
      state.copy(
        textColorInput = normalized.orEmpty(),
        customization = state.customization.copy(textColorHex = normalized),
      )
    }
    persistColors()
  }

  fun onTextColorInputChanged(rawInput: String) {
    val normalized = WidgetColorUtils.normalizeHexOrNull(rawInput)
    _uiState.update { state ->
      val updatedText =
        when {
          rawInput.isBlank() -> null
          normalized != null -> normalized
          else -> state.customization.textColorHex
        }
      state.copy(
        textColorInput = rawInput,
        customization = state.customization.copy(textColorHex = updatedText),
      )
    }
    if (rawInput.isBlank() || normalized != null) {
      persistColors()
    }
  }

  fun onBackgroundImageSelected(uriString: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isImportingImage = true, imageError = false) }
      val savedPath = store.saveBackgroundImage(uriString)
      _uiState.update { state ->
        if (savedPath != null) {
          state.copy(
            isImportingImage = false,
            imageError = false,
            customization = state.customization.copy(backgroundImagePath = savedPath),
          )
        } else {
          state.copy(
            isImportingImage = false,
            imageError = true,
          )
        }
      }
    }
  }

  fun onClearBackgroundImage() {
    viewModelScope.launch {
      store.clearBackgroundImage()
      _uiState.update { state ->
        state.copy(
          imageError = false,
          customization = state.customization.copy(backgroundImagePath = null),
        )
      }
    }
  }

  fun onSaveAndApply() {
    previewJob?.cancel()
    val script = _uiState.value.script
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isApplying = true,
          executionStatus = ExecutionStatus.Running,
        )
      }
      when (val result = store.saveScriptAndRefreshWidget(script = script, jsEngine = jsEngine)) {
        is JsExecutionResult.Success -> {
          onSchedulePeriodicWork()
          _uiState.update {
            it.copy(
              isApplying = false,
              previewData = result.data,
              executionStatus = ExecutionStatus.Applied(result.data),
            )
          }
        }
        is JsExecutionResult.Error -> {
          _uiState.update {
            it.copy(
              isApplying = false,
              executionStatus = ExecutionStatus.Error(result.message),
            )
          }
        }
      }
    }
  }

  private fun persistColors() {
    val current = _uiState.value.customization
    viewModelScope.launch {
      store.updateCustomColors(
        backgroundColorHex = current.backgroundColorHex,
        textColorHex = current.textColorHex,
      )
    }
  }

  private suspend fun executePreview(script: String) {
    _uiState.update { it.copy(executionStatus = ExecutionStatus.Running) }
    when (val result = jsEngine.execute(script)) {
      is JsExecutionResult.Success -> {
        _uiState.update {
          it.copy(
            previewData = result.data,
            executionStatus = ExecutionStatus.PreviewReady(result.data),
          )
        }
      }
      is JsExecutionResult.Error -> {
        _uiState.update {
          it.copy(
            executionStatus = ExecutionStatus.Error(result.message),
          )
        }
      }
    }
  }

  class Factory(
    private val repository: WidgetPreferencesRepository,
    private val jsEngine: JsEngine = JsEngine(),
    private val onSchedulePeriodicWork: () -> Unit,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
      MainScreenViewModel(
        store = repository,
        jsEngine = jsEngine,
        onSchedulePeriodicWork = onSchedulePeriodicWork,
      ) as T
  }

  companion object {
    const val DEFAULT_DEBOUNCE_MS = 450L

    val BACKGROUND_PRESETS =
      listOf("#0F172A", "#1E1B4B", "#064E3B", "#3F1D38", "#18181B", "#F8FAFC")

    val TEXT_PRESETS =
      listOf("#FFFFFF", "#E2E8F0", "#38BDF8", "#FDE047", "#1E293B")

    val DEFAULT_SCRIPT =
      """
      const now = new Date();
      const pad = (n) => String(n).padStart(2, "0");
      const time = pad(now.getHours()) + ":" + pad(now.getMinutes());
      const startOfYear = new Date(now.getFullYear(), 0, 1);
      const weekNum = Math.ceil((((now - startOfYear) / 86400000) + startOfYear.getDay() + 1) / 7);
      const isWhiteWeek = weekNum % 2 === 0;

      JSON.stringify({
        weekType: isWhiteWeek ? "white" : "grey",
        badge: (isWhiteWeek ? "БЕЛАЯ НЕДЕЛЯ" : "СЕРАЯ НЕДЕЛЯ") + " • " + time,
        timer: "осталось 25 мин",
        title: "Алгоритмы и структуры данных",
        subtitle: "ауд. 304 • Лекция",
        backgroundColor: "#1E293B",
        backgroundGradient: ["#0F172A", "#1E3A5F"],
        accentColor: "#38BDF8",
        nextTitle: "ДАЛЬШЕ",
        nextItems: [
          { title: "Операционные системы", subtitle: "ауд. 215", time: "12:15", accentColor: "#A78BFA" },
          { title: "Базы данных", subtitle: "ауд. 402", time: "14:00", accentColor: "#34D399" },
          { title: "Английский язык", subtitle: "ауд. 110", time: "15:45", accentColor: "#FBBF24" }
        ]
      });
      """.trimIndent()
  }
}
