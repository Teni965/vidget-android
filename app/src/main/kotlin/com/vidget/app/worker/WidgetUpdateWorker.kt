package com.vidget.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.vidget.app.data.WidgetPreferencesRepository
import java.util.concurrent.TimeUnit

class WidgetUpdateWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    WidgetPreferencesRepository(applicationContext).refreshWidgetFromSavedScript()
    return Result.success()
  }

  companion object {
    private const val PERIODIC_WORK_NAME = "vidget_periodic_widget_refresh"
    private const val REFRESH_INTERVAL_MINUTES = 30L

    fun schedulePeriodicRefresh(context: Context) {
      val request =
        PeriodicWorkRequestBuilder<WidgetUpdateWorker>(
          REFRESH_INTERVAL_MINUTES,
          TimeUnit.MINUTES,
        ).build()

      WorkManager.getInstance(context.applicationContext)
        .enqueueUniquePeriodicWork(
          PERIODIC_WORK_NAME,
          ExistingPeriodicWorkPolicy.KEEP,
          request,
        )
    }
  }
}
