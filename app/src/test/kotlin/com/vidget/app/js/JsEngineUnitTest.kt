package com.vidget.app.js

import app.cash.quickjs.QuickJsException
import com.vidget.app.model.WidgetData
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JsEngineUnitTest {

  @Test
  fun execute_validScript_runsInWorkerThreadAndReturnsWidgetData() = runTest {
    val callerThreadName = Thread.currentThread().name
    val workerThreadName = AtomicReference<String>()
    val capturedFileName = AtomicReference<String>()

    val engine =
      JsEngine(
        evaluator = { _, fileName ->
          workerThreadName.set(Thread.currentThread().name)
          capturedFileName.set(fileName)
          """{"title":"Bitcoin","text":"95,000 USD","backgroundColor":"#1E1E2E"}"""
        }
      )

    val result = engine.execute("""JSON.stringify({ title: "Bitcoin", text: "95,000 USD", backgroundColor: "#1E1E2E" });""")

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
    assertNotEquals(callerThreadName, workerThreadName.get())
    assertTrue(
      "Expected worker thread name starting with ${JsEngine.WORKER_THREAD_PREFIX}, got ${workerThreadName.get()}",
      workerThreadName.get().orEmpty().startsWith(JsEngine.WORKER_THREAD_PREFIX),
    )
    assertEquals(JsEngine.SCRIPT_FILE_NAME, capturedFileName.get())
  }

  @Test
  fun execute_extendedSchedulePayload_parsesGradientAndNextItems() = runTest {
    val engine =
      JsEngine(
        evaluator = { _, _ ->
          """
          {
            "badge": "СЕЙЧАС",
            "timer": "15 мин",
            "title": "Математика",
            "subtitle": "ауд. 101",
            "backgroundColor": "#1E293B",
            "backgroundGradient": ["#1E1B4B", "#312E81"],
            "textColor": "#FFFFFF",
            "accentColor": "#38BDF8",
            "nextTitle": "ДАЛЬШЕ",
            "nextItems": [
              { "title": "Физика", "subtitle": "ауд. 202", "time": "12:00", "accentColor": "#34D399" }
            ]
          }
          """.trimIndent()
        }
      )

    val result = engine.execute("schedule()")

    assertTrue(result is JsExecutionResult.Success)
    val data = (result as JsExecutionResult.Success).data
    assertEquals("СЕЙЧАС", data.badge)
    assertEquals("15 мин", data.timer)
    assertEquals("Математика", data.title)
    assertEquals(listOf("#1E1B4B", "#312E81"), data.backgroundGradient)
    assertEquals(1, data.nextItems.size)
    assertEquals("Физика", data.nextItems.first().title)
    assertEquals("12:00", data.nextItems.first().time)
  }

  @Test
  fun execute_syntaxError_returnsSyntaxOrRuntimeError() = runTest {
    val engine =
      JsEngine(
        evaluator = { _, _ ->
          throw QuickJsException("SyntaxError: unexpected token in expression: ';'")
        }
      )

    val result = engine.execute("const broken = ;")

    assertTrue(
      "Expected SyntaxOrRuntimeError, got $result",
      result is JsExecutionResult.Error.SyntaxOrRuntimeError,
    )
    val error = result as JsExecutionResult.Error.SyntaxOrRuntimeError
    assertTrue("Expected error message to mention SyntaxError", error.message.contains("SyntaxError"))
  }

  @Test
  fun execute_invalidJsonOutput_returnsInvalidOutputError() = runTest {
    val engine = JsEngine(evaluator = { _, _ -> "not a json" })

    val result = engine.execute("'not a json';")

    assertTrue(
      "Expected InvalidOutputError, got $result",
      result is JsExecutionResult.Error.InvalidOutputError,
    )
  }

  @Test
  fun execute_blankScript_returnsInvalidOutputError() = runTest {
    val engine = JsEngine(evaluator = { _, _ -> error("Evaluator must not be called") })

    val result = engine.execute("   ")

    assertTrue(
      "Expected InvalidOutputError, got $result",
      result is JsExecutionResult.Error.InvalidOutputError,
    )
  }

  @Test
  fun execute_infiniteLoop_triggersTimeoutAfterTwoSeconds() = runTest {
    val interruptedLatch = CountDownLatch(1)
    val engine =
      JsEngine(
        evaluator = { _, _ ->
          try {
            Thread.sleep(10_000L)
          } catch (_: InterruptedException) {
            interruptedLatch.countDown()
          }
          """{"title":"Unreachable"}"""
        }
      )

    val startMs = System.currentTimeMillis()
    val result = engine.execute("while (true) {}")
    val elapsedMs = System.currentTimeMillis() - startMs

    assertTrue(
      "Expected TimeoutError, got $result",
      result is JsExecutionResult.Error.TimeoutError,
    )
    val timeoutError = result as JsExecutionResult.Error.TimeoutError
    assertEquals(JsEngine.DEFAULT_TIMEOUT_MS, timeoutError.timeoutMillis)
    assertTrue(
      "Expected elapsed time >= ${JsEngine.DEFAULT_TIMEOUT_MS - 100}ms, was ${elapsedMs}ms",
      elapsedMs >= JsEngine.DEFAULT_TIMEOUT_MS - 100,
    )
    assertTrue(
      "Expected worker thread to be interrupted after timeout",
      interruptedLatch.await(1, TimeUnit.SECONDS),
    )
  }
}
