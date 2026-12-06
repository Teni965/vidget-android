package com.vidget.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.vidget.app.js.JsEngine
import com.vidget.app.js.JsExecutionResult
import com.vidget.app.model.WidgetCustomization
import com.vidget.app.model.WidgetData
import com.vidget.app.model.WidgetScheduleItem
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetPreferencesRepositoryTest {

  @Test
  fun initialWidgetState_isEmpty() = runTest {
    val tempDir = Files.createTempDirectory("vidget-prefs-empty").toFile()
    try {
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = backgroundScope,
          produceFile = { File(tempDir, "test.preferences_pb") },
        )
      val repository = WidgetPreferencesRepository(dataStore = dataStore, onWidgetStateChanged = {})

      assertEquals(WidgetUiState.Empty(), repository.getWidgetState())
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun saveScriptAndRefreshWidget_updatesDataStoreWithExtendedScheduleData() = runTest {
    val tempDir = Files.createTempDirectory("vidget-prefs-update").toFile()
    try {
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = backgroundScope,
          produceFile = { File(tempDir, "test.preferences_pb") },
        )
      var widgetUpdateCount = 0
      val repository =
        WidgetPreferencesRepository(
          dataStore = dataStore,
          onWidgetStateChanged = { widgetUpdateCount++ },
          clock = { 123456L },
        )
      val fakeEngine =
        JsEngine(
          evaluator = { _, _ ->
            """
            {
              "weekType": "white",
              "badge": "СЕЙЧАС",
              "timer": "осталось 25 мин",
              "title": "Алгоритмы",
              "subtitle": "ауд. 304",
              "backgroundColor": "#1E293B",
              "backgroundGradient": ["#0F172A", "#1E3A5F"],
              "accentColor": "#38BDF8",
              "nextTitle": "ДАЛЬШЕ",
              "nextItems": [
                { "title": "БД", "subtitle": "ауд. 402", "time": "14:00" }
              ]
            }
            """.trimIndent()
          }
        )

      val result =
        repository.saveScriptAndRefreshWidget(
          script = "JSON.stringify(payload);",
          jsEngine = fakeEngine,
        )

      assertTrue(result is JsExecutionResult.Success)
      assertEquals(1, widgetUpdateCount)
      assertEquals("JSON.stringify(payload);", repository.getSavedScript())
      assertEquals(
        WidgetUiState.Ready(
          data =
            WidgetData(
              weekType = "white",
              badge = "СЕЙЧАС",
              timer = "осталось 25 мин",
              title = "Алгоритмы",
              subtitle = "ауд. 304",
              backgroundColor = "#1E293B",
              backgroundGradient = listOf("#0F172A", "#1E3A5F"),
              accentColor = "#38BDF8",
              nextTitle = "ДАЛЬШЕ",
              nextItems = listOf(WidgetScheduleItem(title = "БД", subtitle = "ауд. 402", time = "14:00")),
            ),
          updatedAtMillis = 123456L,
        ),
        repository.getWidgetState(),
      )
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun updateCustomColors_normalizesClearsInvalidAndNotifiesWidget() = runTest {
    val tempDir = Files.createTempDirectory("vidget-prefs-colors").toFile()
    try {
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = backgroundScope,
          produceFile = { File(tempDir, "test.preferences_pb") },
        )
      var widgetUpdateCount = 0
      val repository =
        WidgetPreferencesRepository(
          dataStore = dataStore,
          onWidgetStateChanged = { widgetUpdateCount++ },
        )

      repository.updateCustomColors(backgroundColorHex = "0f172a", textColorHex = "#fde047")
      assertEquals(
        WidgetCustomization(
          backgroundColorHex = "#0F172A",
          textColorHex = "#FDE047",
          backgroundImagePath = null,
        ),
        repository.getCustomization(),
      )
      assertEquals(1, widgetUpdateCount)

      repository.updateCustomColors(backgroundColorHex = "invalid", textColorHex = "")
      assertEquals(WidgetCustomization(), repository.getCustomization())
      assertEquals(2, widgetUpdateCount)
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun saveAndClearBackgroundImage_updatesDataStoreDeletesOldAndNotifies() = runTest {
    val tempDir = Files.createTempDirectory("vidget-prefs-image").toFile()
    try {
      val dataStore =
        PreferenceDataStoreFactory.create(
          scope = backgroundScope,
          produceFile = { File(tempDir, "test.preferences_pb") },
        )
      var widgetUpdateCount = 0
      val deletedPaths = mutableListOf<String?>()
      var nextImportCount = 0
      val repository =
        WidgetPreferencesRepository(
          dataStore = dataStore,
          onWidgetStateChanged = { widgetUpdateCount++ },
          imageImporter = {
            nextImportCount++
            "/tmp/bg_$nextImportCount.jpg"
          },
          imageDeleter = { deletedPaths.add(it) },
        )

      val firstPath = repository.saveBackgroundImage("content://img/1")
      assertEquals("/tmp/bg_1.jpg", firstPath)
      assertEquals("/tmp/bg_1.jpg", repository.getCustomization().backgroundImagePath)
      assertEquals(1, widgetUpdateCount)

      val secondPath = repository.saveBackgroundImage("content://img/2")
      assertEquals("/tmp/bg_2.jpg", secondPath)
      assertEquals(listOf<String?>("/tmp/bg_1.jpg"), deletedPaths)
      assertEquals(2, widgetUpdateCount)

      repository.clearBackgroundImage()
      assertNull(repository.getCustomization().backgroundImagePath)
      assertEquals(listOf<String?>("/tmp/bg_1.jpg", "/tmp/bg_2.jpg"), deletedPaths)
      assertEquals(3, widgetUpdateCount)
    } finally {
      tempDir.deleteRecursively()
    }
  }
}
