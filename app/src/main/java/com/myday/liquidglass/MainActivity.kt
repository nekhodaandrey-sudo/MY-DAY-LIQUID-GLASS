
package com.myday.liquidglass

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.text.FontWeight
import androidx.glance.text.TextAlign
import androidx.glance.unit.ColorProvider
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Task(
    val start: String,
    val end: String,
    val title: String
)

private val dayNames = arrayOf(
    "Воскресенье",
    "Понедельник",
    "Вторник",
    "Среда",
    "Четверг",
    "Пятница",
    "Суббота"
)

private fun glassColor(value: Long): ColorProvider {
    return ColorProvider(Color(value.toInt()))
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        finish()
    }
}

class MyDayWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = MyDayWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)

        val request =
            PeriodicWorkRequestBuilder<WidgetRefreshWorker>(
                15,
                TimeUnit.MINUTES
            ).build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "my_day_refresh",
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)

        WorkManager.getInstance(context)
            .cancelUniqueWork("my_day_refresh")
    }
}

class MyDayWidget : GlanceAppWidget() {

    override val stateDefinition =
        PreferencesGlanceStateDefinition

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId
    ) {
        val tasks = loadTasks(context)

        provideContent {
            val state = currentState<Preferences>()
            val now = Calendar.getInstance()

            // До 00:30 продолжаем показывать предыдущий день.
            val effective = (now.clone() as Calendar).apply {
                if (
                    get(Calendar.HOUR_OF_DAY) == 0 &&
                    get(Calendar.MINUTE) < 30
                ) {
                    add(Calendar.DAY_OF_MONTH, -1)
                }
            }

            val day =
                dayNames[effective.get(Calendar.DAY_OF_WEEK) - 1]

            val weekday = day in listOf(
                "Понедельник",
                "Вторник",
                "Среда",
                "Четверг",
                "Пятница"
            )

            val list = tasks[day] ?: emptyList()

            val currentMinute =
                now.get(Calendar.HOUR_OF_DAY) * 60 +
                now.get(Calendar.MINUTE) +
                if (
                    now.get(Calendar.HOUR_OF_DAY) == 0 &&
                    now.get(Calendar.MINUTE) < 30
                ) 1440 else 0

            val progress = (
                (currentMinute - 510).toFloat() / 960f
            ).coerceIn(0f, 1f)

            val date = SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.US
            ).format(effective.time)

            val currentIndex = list.indexOfFirst { task ->
                currentMinute >= minutes(task.start) &&
                currentMinute < minutes(task.end)
            }

            val completed = list.indices.count { index ->
                state[booleanPreferencesKey(checkKey(date, index))] == true
            }

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(glassColor(0xB91B2D49L))
                    .cornerRadius(28.dp)
                    .padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {

                // Верхняя часть: название, день и часы.
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = GlanceModifier.defaultWeight()
                    ) {
                        Text(
                            "MY DAY · LIQUID GLASS",
                            style = TextStyle(
                                color = glassColor(0xFF9FD3FFL),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )

                        Text(
                            day,
                            style = TextStyle(
                                color = glassColor(0xFFFFFFFFL),
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )

                        Text(
                            SimpleDateFormat(
                                "dd.MM.yyyy",
                                Locale("ru")
                            ).format(effective.time),
                            style = TextStyle(
                                color = glassColor(0xBFE5F2FFL),
                                fontSize = 10.sp
                            )
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            SimpleDateFormat(
                                "HH:mm",
                                Locale.getDefault()
                            ).format(Date()),
                            style = TextStyle(
                                color = glassColor(0xFFFFFFFFL),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )

                        Text(
                            if (weekday) "ПЛАН НА ДЕНЬ" else "ОТДЫХ",
                            style = TextStyle(
                                color = glassColor(0xBFE5F2FFL),
                                fontSize = 9.sp
                            )
                        )
                    }
                }

                Spacer(GlanceModifier.height(9.dp))

                // Прогресс времени дня.
                LinearProgressIndicator(
                    progress = progress,
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(5.dp),
                    color = glassColor(0xFF75C8FFL),
                    backgroundColor = glassColor(0x44FFFFFFL)
                )

                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        "$completed/${list.size} выполнено",
                        style = TextStyle(
                            color = glassColor(0xCFE5F2FFL),
                            fontSize = 9.sp
                        )
                    )
                }

                Spacer(GlanceModifier.height(5.dp))

                if (!weekday) {

                    // Выходной.
                    Box(
                        modifier = GlanceModifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Выходной 💙\nБудние планы вернутся в понедельник",
                            style = TextStyle(
                                color = glassColor(0xFFFFFFFFL),
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        )
                    }

                } else {

                    // Разбиваем задачи на группы, чтобы не создавать
                    // слишком длинную колонку элементов.
                    Column(
                        modifier = GlanceModifier.fillMaxWidth()
                    ) {
                        list.chunked(6).forEachIndexed { groupIndex, group ->

                            Column(
                                modifier = GlanceModifier.fillMaxWidth()
                            ) {
                                group.forEachIndexed { itemIndex, task ->

                                    val index = groupIndex * 6 + itemIndex

                                    val key = booleanPreferencesKey(
                                        checkKey(date, index)
                                    )

                                    val checked = state[key] == true
                                    val isCurrent = index == currentIndex

                                    Row(
                                        modifier = GlanceModifier
                                            .fillMaxWidth()
                                            .padding(
                                                vertical = 2.dp,
                                                horizontal = 5.dp
                                            )
                                            .background(
                                                if (isCurrent) {
                                                    glassColor(0x5548AFFF)
                                                } else {
                                                    glassColor(0x18FFFFFFL)
                                                }
                                            )
                                            .cornerRadius(9.dp)
                                            .clickable(
                                                actionRunCallback<CompleteTaskAction>(
                                                    actionParametersOf(
                                                        TaskIndexKey to index,
                                                        DateKey to date,
                                                        CheckedKey to !checked
                                                    )
                                                )
                                            ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            if (checked) "✓" else "○",
                                            style = TextStyle(
                                                color = if (checked) {
                                                    glassColor(0xFF7BE0B5L)
                                                } else {
                                                    glassColor(0xBFE5F2FFL)
                                                },
                                                fontSize = 14.sp
                                            )
                                        )

                                        Spacer(GlanceModifier.width(6.dp))

                                        Text(
                                            "${task.start}–${task.end}",
                                            style = TextStyle(
                                                color = glassColor(0xFF9FC7F0L),
                                                fontSize = 9.sp
                                            )
                                        )

                                        Spacer(GlanceModifier.width(6.dp))

                                        Text(
                                            task.title,
                                            modifier = GlanceModifier.defaultWeight(),
                                            maxLines = 1,
                                            style = TextStyle(
                                                color = if (checked) {
                                                    glassColor(0xFF8DA4BCL)
                                                } else {
                                                    glassColor(0xFFFFFFFFL)
                                                },
                                                fontSize = 10.sp,
                                                fontWeight = if (isCurrent) {
                                                    FontWeight.Bold
                                                } else {
                                                    FontWeight.Normal
                                                }
                                            )
                                        )

                                        if (isCurrent) {
                                            Text(
                                                "●",
                                                style = TextStyle(
                                                    color = glassColor(0xFF7BD0FFL),
                                                    fontSize = 8.sp
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(GlanceModifier.defaultWeight())

                // Нижняя строка.
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "08:30 — 00:30",
                        style = TextStyle(
                            color = glassColor(0x99E5F2FFL),
                            fontSize = 9.sp
                        )
                    )

                    Spacer(GlanceModifier.defaultWeight())

                    Text(
                        "LIQUID GLASS",
                        style = TextStyle(
                            color = glassColor(0x99E5F2FFL),
                            fontSize = 9.sp
                        )
                    )
                }
            }
        }
    }

    private fun minutes(time: String): Int {
        val parts = time.split(":")
        val hour = parts[0].toInt()

        return (if (hour == 0) 1440 else hour * 60) +
            parts[1].toInt()
    }

    private fun checkKey(date: String, index: Int): String {
        return "done_${date}_$index"
    }

    private suspend fun loadTasks(
        context: Context
    ): Map<String, List<Task>> = withContext(Dispatchers.IO) {

        val raw = context.assets
            .open("schedule.json")
            .bufferedReader()
            .use { it.readText() }

        val obj = JSONObject(raw)
        val result = mutableMapOf<String, List<Task>>()

        obj.keys().forEach { day ->
            val array = obj.getJSONArray(day)
            val rows = mutableListOf<Task>()

            for (i in 0 until array.length()) {
                val item = array.getJSONArray(i)

                rows.add(
                    Task(
                        item.getString(0),
                        item.getString(1),
                        item.getString(2)
                    )
                )
            }

            result[day] = rows
        }

        result
    }
}

private val TaskIndexKey =
    ActionParameters.Key<Int>("task_index")

private val DateKey =
    ActionParameters.Key<String>("date_key")

private val CheckedKey =
    ActionParameters.Key<Boolean>("checked")

class CompleteTaskAction : ActionCallback {

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val index = parameters[TaskIndexKey] ?: return
        val date = parameters[DateKey] ?: return
        val checked = parameters[CheckedKey] ?: false

        updateAppWidgetState(context, glanceId) { prefs ->
            prefs[
                booleanPreferencesKey("done_${date}_$index")
            ] = checked
        }

        MyDayWidget().update(context, glanceId)
    }
}
