package com.vidget.app.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.vidget.app.model.WidgetData
import com.vidget.app.ui.theme.VidgetTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** UI tests for [com.vidget.app.ui.main.MainScreen]. */
class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Before
  fun setup() {
    composeTestRule.setContent {
      VidgetTheme {
        MainScreen(
          uiState =
            MainScreenUiState(
              isLoading = false,
              script = "JSON.stringify({ title: 'Demo', text: 'OK', backgroundColor: '#1E293B' });",
              previewData =
                WidgetData(
                  title = "Demo",
                  text = "Sample Widget Body",
                  backgroundColor = "#1E293B",
                ),
              executionStatus =
                ExecutionStatus.Applied(
                  WidgetData(
                    title = "Demo",
                    text = "Sample Widget Body",
                    backgroundColor = "#1E293B",
                  )
                ),
            ),
          onScriptChanged = {},
          onTestClick = {},
          onResetSampleClick = {},
          onSaveAndApplyClick = {},
        )
      }
    }
  }

  @Test
  fun previewAndSaveButton_areDisplayed() {
    composeTestRule.onNodeWithText("Demo").assertExists()
    composeTestRule.onNodeWithText("Sample Widget Body").assertExists()
    composeTestRule.onNodeWithText("Сохранить и применить к виджету").assertExists()
  }
}
