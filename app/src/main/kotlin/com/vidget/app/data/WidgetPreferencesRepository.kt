package com.vidget.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.glance.appwidget.updateAll
import com.vidget.app.js.JsEngine
import com.vidget.app.js.JsExecutionResult
import com.vidget.app.model.WidgetCustomization
import com.vidget.app.model.WidgetData
import com.vidget.app.widget.JsGlanceWidget
import com.vidget.app.widget.WidgetBitmapUtils
import com.vidget.app.widget.WidgetColorUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.widgetDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "vidget_widget_prefs"
)

sealed interface WidgetUiState {
  val customization: WidgetCustomization

  data class Empty(
    override val customization: WidgetCustomization = WidgetCustomization(),
  ) : WidgetUiState

  data class Ready(
    val data: WidgetData,
    val updatedAtMillis: Long,
    override val customization: WidgetCustomization = WidgetCustomization(),
  ) : WidgetUiState

  data class Error(
    val message: String,
    val lastData: WidgetData? = null,
    val updatedAtMillis: Long,
    override val customization: WidgetCustomization = WidgetCustomization(),
  ) : WidgetUiState
}

interface ScriptWidgetStore {
  val widgetState: Flow<WidgetUiState>
  val savedScript: Flow<String?>
  val customization: Flow<WidgetCustomization>

  suspend fun getWidgetState(): WidgetUiState

  suspend fun getSavedScript(): String?

  suspend fun getCustomization(): WidgetCustomization

  suspend fun saveScriptAndApplyResult(script: String, result: JsExecutionResult)

  suspend fun saveScriptAndRefreshWidget(
    script: String,
    jsEngine: JsEngine = JsEngine(),
  ): JsExecutionResult

  suspend fun updateCustomColors(
    backgroundColorHex: String?,
    textColorHex: String?,
  )

  suspend fun saveBackgroundImage(uriString: String): String?

  suspend fun clearBackgroundImage()
}

/**
 * Репозиторий хранения пользовательского JS-скрипта, кастомизации и последнего состояния
 * виджета в DataStore. После изменения данных инициирует обновление [JsGlanceWidget].
 */
class WidgetPreferencesRepository internal constructor(
  private val dataStore: DataStore<Preferences>,
  private val onWidgetStateChanged: suspend () -> Unit,
  private val imageImporter: suspend (String) -> String? = { null },
  private val imageDeleter: (String?) -> Unit = {},
  private val clock: () -> Long = System::currentTimeMillis,
  private val json: Json = DefaultJson,
) : ScriptWidgetStore {
  constructor(context: Context) : this(
    dataStore = context.applicationContext.widgetDataStore,
    onWidgetStateChanged = {
      JsGlanceWidget().updateAll(context.applicationContext)
    },
    imageImporter = { uriString ->
      withContext(Dispatchers.IO) {
        WidgetBitmapUtils.saveGalleryImageToLocalStorage(context.applicationContext, uriString)
      }
    },
    imageDeleter = { path ->
      WidgetBitmapUtils.deleteLocalBackgroundImage(path)
    },
  )

  override val widgetState: Flow<WidgetUiState> =
    dataStore.data.map { prefs -> prefs.toWidgetUiState() }

  override val savedScript: Flow<String?> =
    dataStore.data.map { prefs -> prefs[KEY_SCRIPT] }

  override val customization: Flow<WidgetCustomization> =
    dataStore.data.map { prefs -> prefs.toCustomization() }

  override suspend fun getWidgetState(): WidgetUiState =
    widgetState.first()

  override suspend fun getSavedScript(): String? =
    savedScript.first()

  override suspend fun getCustomization(): WidgetCustomization =
    customization.first()

  suspend fun saveScript(script: String) {
    dataStore.edit { prefs ->
      prefs[KEY_SCRIPT] = script
    }
  }

  suspend fun saveWidgetData(data: WidgetData) {
    val now = clock()
    dataStore.edit { prefs ->
      prefs[KEY_HAS_DATA] = true
      prefs[KEY_TITLE] = data.title
      prefs[KEY_TEXT] = data.text
      prefs[KEY_BACKGROUND_COLOR] = data.backgroundColor
      prefs[KEY_WIDGET_DATA_JSON] = json.encodeToString(data)
      prefs[KEY_UPDATED_AT] = now
      prefs.remove(KEY_ERROR_MESSAGE)
    }
    onWidgetStateChanged()
  }

  override suspend fun saveScriptAndApplyResult(
    script: String,
    result: JsExecutionResult,
  ) {
    val now = clock()
    dataStore.edit { prefs ->
      prefs[KEY_SCRIPT] = script
      prefs[KEY_UPDATED_AT] = now
      when (result) {
        is JsExecutionResult.Success -> {
          prefs[KEY_HAS_DATA] = true
          prefs[KEY_TITLE] = result.data.title
          prefs[KEY_TEXT] = result.data.text
          prefs[KEY_BACKGROUND_COLOR] = result.data.backgroundColor
          prefs[KEY_WIDGET_DATA_JSON] = json.encodeToString(result.data)
          prefs.remove(KEY_ERROR_MESSAGE)
        }
        is JsExecutionResult.Error -> {
          prefs[KEY_ERROR_MESSAGE] = result.message
        }
      }
    }
    onWidgetStateChanged()
  }

  override suspend fun saveScriptAndRefreshWidget(
    script: String,
    jsEngine: JsEngine,
  ): JsExecutionResult {
    val result = jsEngine.execute(script)
    saveScriptAndApplyResult(script = script, result = result)
    return result
  }

  override suspend fun updateCustomColors(
    backgroundColorHex: String?,
    textColorHex: String?,
  ) {
    val normalizedBg = WidgetColorUtils.normalizeHexOrNull(backgroundColorHex)
    val normalizedText = WidgetColorUtils.normalizeHexOrNull(textColorHex)
    val now = clock()
    dataStore.edit { prefs ->
      prefs[KEY_UPDATED_AT] = now
      if (normalizedBg != null) {
        prefs[KEY_CUSTOM_BG_COLOR] = normalizedBg
      } else {
        prefs.remove(KEY_CUSTOM_BG_COLOR)
      }
      if (normalizedText != null) {
        prefs[KEY_CUSTOM_TEXT_COLOR] = normalizedText
      } else {
        prefs.remove(KEY_CUSTOM_TEXT_COLOR)
      }
    }
    onWidgetStateChanged()
  }

  override suspend fun saveBackgroundImage(uriString: String): String? {
    val oldPath = getCustomization().backgroundImagePath
    val savedPath = imageImporter(uriString) ?: return null
    val now = clock()
    dataStore.edit { prefs ->
      prefs[KEY_CUSTOM_BG_IMAGE_PATH] = savedPath
      prefs[KEY_UPDATED_AT] = now
    }
    if (!oldPath.isNullOrBlank() && oldPath != savedPath) {
      imageDeleter(oldPath)
    }
    onWidgetStateChanged()
    return savedPath
  }

  override suspend fun clearBackgroundImage() {
    val oldPath = getCustomization().backgroundImagePath
    val now = clock()
    dataStore.edit { prefs ->
      prefs.remove(KEY_CUSTOM_BG_IMAGE_PATH)
      prefs[KEY_UPDATED_AT] = now
    }
    imageDeleter(oldPath)
    onWidgetStateChanged()
  }

  suspend fun refreshWidgetFromSavedScript(
    jsEngine: JsEngine = JsEngine(),
  ): JsExecutionResult? {
    val script = getSavedScript() ?: return null
    return saveScriptAndRefreshWidget(script = script, jsEngine = jsEngine)
  }

  suspend fun clear() {
    val oldPath = getCustomization().backgroundImagePath
    dataStore.edit { it.clear() }
    imageDeleter(oldPath)
    onWidgetStateChanged()
  }

  private fun Preferences.toCustomization(): WidgetCustomization =
    WidgetCustomization(
      backgroundColorHex = this[KEY_CUSTOM_BG_COLOR],
      textColorHex = this[KEY_CUSTOM_TEXT_COLOR],
      backgroundImagePath = this[KEY_CUSTOM_BG_IMAGE_PATH],
    )

  private fun Preferences.toWidgetUiState(): WidgetUiState {
    val updatedAt = this[KEY_UPDATED_AT] ?: 0L
    val customization = toCustomization()
    val hasData = this[KEY_HAS_DATA] ?: false
    val lastData =
      if (hasData) {
        val rawJson = this[KEY_WIDGET_DATA_JSON]
        val decoded =
          if (!rawJson.isNullOrBlank()) {
            try {
              json.decodeFromString<WidgetData>(rawJson)
            } catch (_: SerializationException) {
              null
            }
          } else {
            null
          }
        decoded
          ?: WidgetData(
            title = this[KEY_TITLE].orEmpty(),
            text = this[KEY_TEXT].orEmpty(),
            backgroundColor = this[KEY_BACKGROUND_COLOR] ?: WidgetData.DEFAULT_BACKGROUND_COLOR,
          )
      } else {
        null
      }

    val errorMessage = this[KEY_ERROR_MESSAGE]
    if (!errorMessage.isNullOrBlank()) {
      return WidgetUiState.Error(
        message = errorMessage,
        lastData = lastData,
        updatedAtMillis = updatedAt,
        customization = customization,
      )
    }

    return if (lastData != null) {
      WidgetUiState.Ready(
        data = lastData,
        updatedAtMillis = updatedAt,
        customization = customization,
      )
    } else {
      WidgetUiState.Empty(customization = customization)
    }
  }

  companion object {
    val KEY_SCRIPT = stringPreferencesKey("js_script")
    val KEY_HAS_DATA = booleanPreferencesKey("widget_has_data")
    val KEY_TITLE = stringPreferencesKey("widget_title")
    val KEY_TEXT = stringPreferencesKey("widget_text")
    val KEY_BACKGROUND_COLOR = stringPreferencesKey("widget_background_color")
    val KEY_WIDGET_DATA_JSON = stringPreferencesKey("widget_data_json")
    val KEY_ERROR_MESSAGE = stringPreferencesKey("widget_error_message")
    val KEY_UPDATED_AT = longPreferencesKey("widget_updated_at")
    val KEY_CUSTOM_BG_COLOR = stringPreferencesKey("custom_bg_color")
    val KEY_CUSTOM_TEXT_COLOR = stringPreferencesKey("custom_text_color")
    val KEY_CUSTOM_BG_IMAGE_PATH = stringPreferencesKey("custom_bg_image_path")

    private val DefaultJson = Json {
      ignoreUnknownKeys = true
    }
  }
}
