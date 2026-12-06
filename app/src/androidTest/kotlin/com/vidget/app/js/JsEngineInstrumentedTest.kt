package com.vidget.app.js

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vidget.app.model.WidgetData
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JsEngineInstrumentedTest {

  private val engine = JsEngine()

  @Test
  fun execute_validScript_returnsWidgetData() = runTest {
    val script =
      """
      const payload = {
        title: "Bitcoin",
        text: "95,000 USD",
        backgroundColor: "#1E1E2E"
      };
      JSON.stringify(payload);
      """.trimIndent()

    val result = engine.execute(script)

    assertEquals(
      JsExecutionResult.Success(
        WidgetData(
          title = "Bitcoin",
          text = "95,000 USD",
          backgroundColor = "#1E1E2E",
        )
      ),
      result,
    )
  }

  @Test
  fun execute_syntaxError_returnsSyntaxOrRuntimeError() = runTest {
    val result = engine.execute("const broken = ;")

    assertTrue(
      "Expected SyntaxOrRuntimeError, got $result",
      result is JsExecutionResult.Error.SyntaxOrRuntimeError,
    )
  }

  @Test
  fun execute_infiniteLoop_triggersTimeoutError() = runTest {
    val result = engine.execute("while (true) {}")

    assertTrue(
      "Expected TimeoutError, got $result",
      result is JsExecutionResult.Error.TimeoutError,
    )
  }
}
