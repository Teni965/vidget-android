package com.vidget.app.js

import app.cash.quickjs.QuickJs
import app.cash.quickjs.QuickJsException
import com.vidget.app.model.WidgetData
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

sealed interface JsExecutionResult {
  data class Success(val data: WidgetData) : JsExecutionResult

  sealed interface Error : JsExecutionResult {
    val message: String

    data class SyntaxOrRuntimeError(
      override val message: String,
      val cause: Throwable? = null,
    ) : Error

    data class TimeoutError(
      override val message: String,
      val timeoutMillis: Long,
    ) : Error

    data class InvalidOutputError(
      override val message: String,
      val rawOutput: String? = null,
      val cause: Throwable? = null,
    ) : Error
  }
}

internal fun interface JsEvaluator {
  fun evaluate(script: String, fileName: String): Any?
}

internal object QuickJsEvaluator : JsEvaluator {
  override fun evaluate(script: String, fileName: String): Any? =
    QuickJs.create().use { quickJs ->
      quickJs.evaluate(script, fileName)
    }
}

/**
 * Безопасная обертка над [QuickJs] для выполнения пользовательских JS-скриптов.
 *
 * Каждый вызов [execute] / [executeBlocking] запускает интерпретатор в изолированном
 * daemon-потоке и ограничивает время ожидания результатом [timeoutMillis] (по умолчанию 2 секунды).
 */
class JsEngine internal constructor(
  private val timeoutMillis: Long = DEFAULT_TIMEOUT_MS,
  private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val json: Json = DefaultJson,
  private val evaluator: JsEvaluator = QuickJsEvaluator,
) {
  constructor(
    timeoutMillis: Long = DEFAULT_TIMEOUT_MS,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    json: Json = DefaultJson,
  ) : this(
    timeoutMillis = timeoutMillis,
    dispatcher = dispatcher,
    json = json,
    evaluator = QuickJsEvaluator,
  )

  init {
    require(timeoutMillis > 0L) { "timeoutMillis must be positive, was $timeoutMillis" }
  }

  suspend fun execute(script: String): JsExecutionResult =
    runInterruptible(dispatcher) { executeBlocking(script) }

  fun executeBlocking(script: String): JsExecutionResult {
    if (script.isBlank()) {
      return JsExecutionResult.Error.InvalidOutputError(
        message = "Script must not be blank",
      )
    }

    val resultFuture = CompletableFuture<JsExecutionResult>()
    val workerId = workerCounter.incrementAndGet()
    val workerThread =
      Thread(
        {
          try {
            val rawResult = evaluator.evaluate(script, SCRIPT_FILE_NAME)
            resultFuture.complete(parseResult(rawResult))
          } catch (e: QuickJsException) {
            resultFuture.complete(
              JsExecutionResult.Error.SyntaxOrRuntimeError(
                message = e.message ?: "JavaScript execution failed",
                cause = e,
              )
            )
          } catch (t: Throwable) {
            resultFuture.complete(
              JsExecutionResult.Error.SyntaxOrRuntimeError(
                message = t.message ?: "Unexpected JS engine error",
                cause = t,
              )
            )
          }
        },
        "$WORKER_THREAD_PREFIX$workerId",
      ).apply {
        isDaemon = true
        start()
      }

    return try {
      resultFuture.get(timeoutMillis, TimeUnit.MILLISECONDS)
    } catch (_: TimeoutException) {
      workerThread.interrupt()
      JsExecutionResult.Error.TimeoutError(
        message = "Script execution timed out after ${timeoutMillis}ms",
        timeoutMillis = timeoutMillis,
      )
    } catch (e: InterruptedException) {
      Thread.currentThread().interrupt()
      workerThread.interrupt()
      JsExecutionResult.Error.SyntaxOrRuntimeError(
        message = "Script execution was interrupted",
        cause = e,
      )
    } catch (e: ExecutionException) {
      val cause = e.cause ?: e
      JsExecutionResult.Error.SyntaxOrRuntimeError(
        message = cause.message ?: "Script execution failed",
        cause = cause,
      )
    }
  }

  private fun parseResult(rawResult: Any?): JsExecutionResult {
    val jsonString =
      rawResult as? String
        ?: return JsExecutionResult.Error.InvalidOutputError(
          message =
            "Script must return a JSON string, but returned ${rawResult?.let { it::class.simpleName } ?: "null"}",
          rawOutput = rawResult?.toString(),
        )

    return try {
      val widgetData = json.decodeFromString<WidgetData>(jsonString)
      JsExecutionResult.Success(widgetData)
    } catch (e: SerializationException) {
      JsExecutionResult.Error.InvalidOutputError(
        message = "Failed to parse widget JSON: ${e.message}",
        rawOutput = jsonString,
        cause = e,
      )
    } catch (e: IllegalArgumentException) {
      JsExecutionResult.Error.InvalidOutputError(
        message = "Invalid widget JSON payload: ${e.message}",
        rawOutput = jsonString,
        cause = e,
      )
    }
  }

  companion object {
    const val DEFAULT_TIMEOUT_MS = 2_000L
    internal const val SCRIPT_FILE_NAME = "widget.js"
    internal const val WORKER_THREAD_PREFIX = "vidget-js-worker-"

    private val workerCounter = AtomicInteger(0)

    private val DefaultJson = Json {
      ignoreUnknownKeys = true
    }
  }
}
