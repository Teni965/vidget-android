package com.vidget.app.ui.main

import app.cash.quickjs.QuickJsException
import com.vidget.app.data.ScriptWidgetStore
import com.vidget.app.data.WidgetUiState
import com.vidget.app.js.JsEngine
import com.vidget.app.js.JsExecutionResult
import com.vidget.app.model.WidgetCustomization
import com.vidget.app.model.WidgetData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainScreenViewModelTest {

  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun init_withNoSavedScript_loadsDefaultScriptAndRunsPreview() = runTest(testDispatcher) {
    val store = FakeScriptWidgetStore()
    val engine =
      JsEngine(
        dispatcher = testDispatcher,
        evaluator = { _, _ ->
          """{"title":"Vidget","text":"Hello JS","backgroundColor":"#1E293B"}"""
        },
      )

    val viewModel =
      MainScreenViewModel(
        store = store,
        jsEngine = engine,
        livePreviewDebounceMs = 0L,
      )
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(false, state.isLoading)
    assertEquals(MainScreenViewModel.DEFAULT_SCRIPT, state.script)
    assertEquals(
      WidgetData(title = "Vidget", text = "Hello JS", backgroundColor = "#1E293B"),
      state.previewData,
    )
    assertTrue(state.executionStatus is ExecutionStatus.PreviewReady)
    assertNull(store.lastSavedScript)
  }

  @Test
  fun onScriptChanged_validScript_updatesLivePreviewWithoutSavingToStore() =
    runTest(testDispatcher) {
      val store =
        FakeScriptWidgetStore(
          initialScript = "old()",
          initialWidgetState =
            WidgetUiState.Ready(
              data = WidgetData(title = "Saved", text = "Old", backgroundColor = "#000000"),
              updatedAtMillis = 100L,
            ),
        )
      val engine =
        JsEngine(
          dispatcher = testDispatcher,
          evaluator = { script, _ ->
            if (script.contains("NewTitle")) {
              """{"title":"NewTitle","text":"Live","backgroundColor":"#224466"}"""
            } else {
              """{"title":"Saved","text":"Old","backgroundColor":"#000000"}"""
            }
          },
        )

      val viewModel =
        MainScreenViewModel(
          store = store,
          jsEngine = engine,
          livePreviewDebounceMs = 0L,
        )
      advanceUntilIdle()

      viewModel.onScriptChanged("""JSON.stringify({ title: "NewTitle" });""")
      advanceUntilIdle()

      val state = viewModel.uiState.value
      assertEquals(
        WidgetData(title = "NewTitle", text = "Live", backgroundColor = "#224466"),
        state.previewData,
      )
      assertTrue(state.executionStatus is ExecutionStatus.PreviewReady)
      assertEquals("old()", store.lastSavedScript)
    }

  @Test
  fun onSaveAndApply_validScript_savesToStoreUpdatesWidgetAndSchedulesWork() =
    runTest(testDispatcher) {
      val store = FakeScriptWidgetStore(initialScript = "initial")
      var periodicScheduled = false
      val engine =
        JsEngine(
          dispatcher = testDispatcher,
          evaluator = { _, _ ->
            """{"title":"BTC","text":"96,000 USD","backgroundColor":"#0F172A"}"""
          },
        )

      val viewModel =
        MainScreenViewModel(
          store = store,
          jsEngine = engine,
          onSchedulePeriodicWork = { periodicScheduled = true },
          livePreviewDebounceMs = 0L,
        )
      advanceUntilIdle()

      viewModel.onScriptChanged("""JSON.stringify({ title: "BTC" });""")
      viewModel.onSaveAndApply()
      advanceUntilIdle()

      val state = viewModel.uiState.value
      val expectedData = WidgetData(title = "BTC", text = "96,000 USD", backgroundColor = "#0F172A")
      assertEquals(expectedData, state.previewData)
      assertEquals(ExecutionStatus.Applied(expectedData), state.executionStatus)
      assertEquals(false, state.isApplying)
      assertEquals("""JSON.stringify({ title: "BTC" });""", store.lastSavedScript)
      assertEquals(1, store.refreshCount)
      assertTrue(periodicScheduled)
    }

  @Test
  fun onSaveAndApply_syntaxError_displaysErrorStatus() = runTest(testDispatcher) {
    val store = FakeScriptWidgetStore(initialScript = "initial")
    val engine =
      JsEngine(
        dispatcher = testDispatcher,
        evaluator = { _, _ ->
          throw QuickJsException("SyntaxError: unexpected token in expression: ';'")
        },
      )

    val viewModel =
      MainScreenViewModel(
        store = store,
        jsEngine = engine,
        livePreviewDebounceMs = 0L,
      )
    advanceUntilIdle()

    viewModel.onScriptChanged("const broken = ;")
    viewModel.onSaveAndApply()
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertTrue(state.executionStatus is ExecutionStatus.Error)
    val error = state.executionStatus as ExecutionStatus.Error
    assertTrue(error.message.contains("SyntaxError"))
  }

  @Test
  fun customizationColors_presetsAndHexInput_persistToStore() = runTest(testDispatcher) {
    val store = FakeScriptWidgetStore(initialScript = "saved()")
    val engine =
      JsEngine(
        dispatcher = testDispatcher,
        evaluator = { _, _ -> """{"title":"Demo"}""" },
      )
    val viewModel =
      MainScreenViewModel(
        store = store,
        jsEngine = engine,
        livePreviewDebounceMs = 0L,
      )
    advanceUntilIdle()

    viewModel.onBackgroundColorPresetSelected("#064e3b")
    advanceUntilIdle()
    assertEquals("#064E3B", viewModel.uiState.value.customization.backgroundColorHex)
    assertEquals("#064E3B", viewModel.uiState.value.backgroundColorInput)
    assertEquals("#064E3B", store.currentCustomization.backgroundColorHex)

    // Invalid partial HEX keeps input text without wiping valid persisted color
    viewModel.onTextColorInputChanged("#ZZ")
    advanceUntilIdle()
    assertEquals("#ZZ", viewModel.uiState.value.textColorInput)
    assertNull(store.currentCustomization.textColorHex)

    // Valid HEX without '#' normalizes and persists
    viewModel.onTextColorInputChanged("38bdf8")
    advanceUntilIdle()
    assertEquals("#38BDF8", viewModel.uiState.value.customization.textColorHex)
    assertEquals("#38BDF8", store.currentCustomization.textColorHex)

    // Blank clears the custom color
    viewModel.onBackgroundColorInputChanged("")
    advanceUntilIdle()
    assertNull(viewModel.uiState.value.customization.backgroundColorHex)
    assertNull(store.currentCustomization.backgroundColorHex)
  }

  @Test
  fun backgroundImageSelectionAndClear_updatesStateAndHandlesError() = runTest(testDispatcher) {
    val store =
      FakeScriptWidgetStore(
        initialScript = "saved()",
        importResult = "/tmp/widget_bg_1.jpg",
      )
    val engine =
      JsEngine(
        dispatcher = testDispatcher,
        evaluator = { _, _ -> """{"title":"Demo"}""" },
      )
    val viewModel =
      MainScreenViewModel(
        store = store,
        jsEngine = engine,
        livePreviewDebounceMs = 0L,
      )
    advanceUntilIdle()

    viewModel.onBackgroundImageSelected("content://media/external/images/1")
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isImportingImage)
    assertFalse(viewModel.uiState.value.imageError)
    assertEquals("/tmp/widget_bg_1.jpg", viewModel.uiState.value.customization.backgroundImagePath)

    viewModel.onClearBackgroundImage()
    advanceUntilIdle()
    assertNull(viewModel.uiState.value.customization.backgroundImagePath)
    assertNull(store.currentCustomization.backgroundImagePath)

    store.importResult = null
    viewModel.onBackgroundImageSelected("content://broken/uri")
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isImportingImage)
    assertTrue(viewModel.uiState.value.imageError)
  }
}

private class FakeScriptWidgetStore(
  initialScript: String? = null,
  initialWidgetState: WidgetUiState = WidgetUiState.Empty(),
  var importResult: String? = "/tmp/imported.jpg",
) : ScriptWidgetStore {

  private val _widgetState = MutableStateFlow(initialWidgetState)
  private val _savedScript = MutableStateFlow(initialScript)
  private val _customization = MutableStateFlow(initialWidgetState.customization)

  var lastSavedScript: String? = initialScript
  var refreshCount: Int = 0
  val currentCustomization: WidgetCustomization
    get() = _customization.value

  override val widgetState: Flow<WidgetUiState> = _widgetState
  override val savedScript: Flow<String?> = _savedScript
  override val customization: Flow<WidgetCustomization> = _customization

  override suspend fun getWidgetState(): WidgetUiState = _widgetState.value

  override suspend fun getSavedScript(): String? = _savedScript.value

  override suspend fun getCustomization(): WidgetCustomization = _customization.value

  override suspend fun saveScriptAndApplyResult(script: String, result: JsExecutionResult) {
    lastSavedScript = script
    _savedScript.value = script
    when (result) {
      is JsExecutionResult.Success -> {
        _widgetState.value =
          WidgetUiState.Ready(
            data = result.data,
            updatedAtMillis = 1L,
            customization = _customization.value,
          )
      }
      is JsExecutionResult.Error -> {
        val lastData = (_widgetState.value as? WidgetUiState.Ready)?.data
        _widgetState.value =
          WidgetUiState.Error(
            message = result.message,
            lastData = lastData,
            updatedAtMillis = 1L,
            customization = _customization.value,
          )
      }
    }
  }

  override suspend fun saveScriptAndRefreshWidget(
    script: String,
    jsEngine: JsEngine,
  ): JsExecutionResult {
    refreshCount++
    val result = jsEngine.execute(script)
    saveScriptAndApplyResult(script, result)
    return result
  }

  override suspend fun updateCustomColors(backgroundColorHex: String?, textColorHex: String?) {
    _customization.value =
      _customization.value.copy(
        backgroundColorHex = backgroundColorHex,
        textColorHex = textColorHex,
      )
  }

  override suspend fun saveBackgroundImage(uriString: String): String? {
    val saved = importResult ?: return null
    _customization.value = _customization.value.copy(backgroundImagePath = saved)
    return saved
  }

  override suspend fun clearBackgroundImage() {
    _customization.value = _customization.value.copy(backgroundImagePath = null)
  }
}
