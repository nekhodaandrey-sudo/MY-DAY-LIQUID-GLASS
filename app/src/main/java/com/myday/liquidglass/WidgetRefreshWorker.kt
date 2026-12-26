package com.myday.liquidglass

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        GlanceAppWidgetManager(applicationContext).getGlanceIds(MyDayWidget::class.java).forEach {
            MyDayWidget().update(applicationContext, it)
        }
        Result.success()
    } catch (_: Exception) { Result.retry() }
}
