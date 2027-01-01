package com.kakao.taxi

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.kakao.taxi.data.model.WeatherData
import kotlinx.coroutines.*
import org.json.JSONObject
import java.time.LocalDate

internal data class DailyRecord(val day: LocalDate, val text: String, val steps: Int?, val completed: Int?) {
    fun encode() = JSONObject().put("text",text).put("steps",steps).put("done",completed).toString()
    companion object {
        fun read(key: String, raw: Any?) = runCatching {
            val json = JSONObject(raw as String)
            DailyRecord(LocalDate.parse(key),json.optString("text"),json.optInt("steps",-1).takeIf { it>=0 },
                json.optInt("done",-1).takeIf { it>=0 })
        }.getOrNull()
    }
}

@Composable
internal fun rememberArchive(content: BriefContent, summary: String, tasks: List<ChecklistItem>,
                            health: Boolean, events: Boolean, communication: Boolean): List<DailyRecord> {
    if (!BriefControls.flag("history")) return emptyList()
    val prefs = LocalContext.current.getSharedPreferences("daily_archive",0)
    val day = content.agenda.date
    val record = DailyRecord(day,if (communication) summary.take(2000) else "",
        if (health) content.daily.steps else null, if (events) tasks.count { it.progress>0 && it.date == day } else null)
    var history by remember { mutableStateOf(emptyList<DailyRecord>()) }
    LaunchedEffect(record) {
        val records = prefs.all.mapNotNull { DailyRecord.read(it.key,it.value) }
        val prior = records.find { it.day == day }
        val merged = record.copy(text=record.text.ifBlank { prior?.text.orEmpty() },steps=record.steps ?: prior?.steps)
        val cutoff = day.minusDays(61)
        prefs.edit {
            records.filter { it.day < cutoff }.forEach { remove(it.day.toString()) }
            putString(day.toString(),merged.encode())
        }
        history = (records.filter { it.day >= cutoff && it.day < day } + merged).sortedByDescending { it.day }
    }
    return history
}

internal fun recapLines(days: List<DailyRecord>): List<String> = buildList {
    val steps = days.mapNotNull { it.steps }
    if (steps.isNotEmpty()) {
        add("%,d steps across %d recorded days".format(steps.sumOf { it.toLong() },steps.size))
        val best = days.maxBy { it.steps ?: -1 }
        add("Most active · ${best.day} · %,d steps".format(best.steps))
        if (steps.size > 1) add("Daily average · %,d steps".format(steps.average().toInt()))
    }
    val done = days.mapNotNull { it.completed }
    if (done.isNotEmpty()) add("${done.sum()} tasks completed")
    if (isEmpty()) add("${days.size} daily briefings")
}

@Composable
internal fun MonthlyRecap(history: List<DailyRecord>, day: LocalDate, palette: SamsungBriefPalette, compact: Boolean,
                          photos: Boolean, open: () -> Unit) {
    val month = day.withDayOfMonth(1)
    val c = LocalContext.current
    val pictures by produceState(emptyList<MomentPhoto>(),month,photos) {
        value = if (photos) c.loadTodayMoments(month,false) else emptyList()
    }
    DetailPanel(day.format(java.time.format.DateTimeFormatter.ofPattern("MMMM"))+" recap",
        recapLines(history.filter { it.day >= month }),palette,compact) {
        if (pictures.size >= 3) SamsungMemorableMomentsCollage(palette,pictures,true,{})
        TextButton(open) { Text("View briefing history") }
    }
}

@Composable
internal fun HistoryDialog(history: List<DailyRecord>, close: () -> Unit) {
    val c = LocalContext.current
    AlertDialog(onDismissRequest=close,title={ Text("Briefing history") },text={
        if (!BriefControls.flag("history")) {
            Column {
                Text("Save the last 62 days of summaries, steps and completed task counts on this device. Turn off history in Smart cards to delete them.")
                TextButton({ c.controls.edit { putBoolean("history",true) } }) { Text("Enable history") }
            }
        } else LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Last 7 days",style=MaterialTheme.typography.titleMedium)
                recapLines(history.filter { it.day >= LocalDate.now().minusDays(6) }).forEach { Text(it) }
            }
            items(history) { record ->
                HorizontalDivider()
                Text(record.day.toString(),color=MaterialTheme.colorScheme.primary)
                if (record.text.isNotBlank()) Text(record.text)
                Text(listOfNotNull(record.steps?.let { "$it steps" },record.completed?.let { "$it tasks completed" }).joinToString(" · "))
            }
        }
    },confirmButton={ TextButton(close) { Text("Done") } })
}

internal fun localReply(question: String, data: BriefContent, weather: WeatherData, tasks: List<ChecklistItem>): String {
    val q = question.lowercase()
    val a = data.agenda
    fun matches(vararg words: String) = words.any { it in q }
    val tomorrow = matches("tomorrow","bukas")
    return when {
        matches("rain","weather","temperature","ulan","forecast") -> if (tomorrow)
            weather.preview(a.date)?.let { "${it.condition}, ${it.low}° to ${it.high}°" } ?: "No forecast for tomorrow yet."
            else if (data.fresh) "${weather.condition} · ${weather.temperature.toInt()}°C. ${weather.rainReport(a.now)}"
            else "No recent forecast available."
        matches("task","due","todo","deadline") -> tasks.filter { it.progress==0 && (!tomorrow || it.date==a.date.plusDays(1)) }
            .sortedBy { it.date }.take(6).joinToString("\n") { "${it.date} · ${it.title}" }.ifBlank { "No matching open tasks." }
        matches("steps","activity","walk") -> data.daily.steps?.let { "$it steps so far. ${(SAMSUNG_STEPS_GOAL-it).coerceAtLeast(0)} left to your goal." } ?: "No step count available."
        matches("battery","charge") -> data.signals.battery?.let { "Battery at $it%." } ?: "Battery level unavailable."
        matches("news","headlines") -> data.news.take(3).joinToString("\n") { it.title }.ifBlank { "No saved headlines." }
        tomorrow || matches("next","schedule","class","event","calendar","today") ->
            (if (tomorrow) a.tomorrow else a.events?.filter { it.end > a.now })?.take(6)
                ?.joinToString("\n") { "${it.time ?: "All day"} · ${it.title} ${it.place}" }?.ifBlank { "No more events scheduled." }
                ?: "Calendar is unavailable."
        else -> "Try asking about your schedule, tasks, steps, battery, headlines or forecast."
    }
}

@Composable
internal fun AskDialog(content: BriefContent, weather: WeatherData, tasks: List<ChecklistItem>, close: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val messages = remember { mutableStateListOf<Pair<String,String>>() }
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun send(cloud: Boolean) {
        val question = query.trim()
        if (question.isBlank() || busy) return
        query = ""
        val local = localReply(question,content,weather,tasks)
        busy = true
        scope.launch {
            try {
                val answer = if (!cloud) local else runCatching {
                    val options = c.aiOptions()
                    val facts = c.insightSnapshot(options,weather,content.daily,content.signals,content.agenda.events,content.agenda.tomorrow)
                    val prompt = "Answer this question only from the supplied facts. Do not guess. Return JSON with one string field answer. " +
                        com.google.gson.Gson().toJson(mapOf("question" to question,"facts" to facts))
                    Gemini.answer(c,Gemini.Request.Ask,prompt,options)?.line("answer")
                }.getOrNull() ?: "Gemini unavailable. Local answer · $local"
                messages.add(question to answer)
            } finally { busy = false }
        }
    }
    LaunchedEffect(messages.size) { scroll.scrollTo(scroll.maxValue) }
    AlertDialog(onDismissRequest=close,title={ Text("Ask Now Brief") },text={
        Column(Modifier.verticalScroll(scroll),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            messages.forEach { (q,a) -> Text(q,color=MaterialTheme.colorScheme.primary); Text(a) }
            if (busy) LinearProgressIndicator()
            OutlinedTextField(query,{query=it.take(500)},label={Text("What’s next today?")},maxLines=4)
            if (content.ai != null && !BriefControls.offline) {
                Text("Ask Gemini sends your question, forecast and enabled personal insights to Google.",style=MaterialTheme.typography.bodySmall)
                TextButton({send(true)},enabled=!busy && query.isNotBlank()) { Text("Ask Gemini") }
            }
        }
    },confirmButton={ TextButton({send(false)},enabled=!busy && query.isNotBlank()) { Text("Ask locally") } },
        dismissButton={ TextButton(close) { Text("Close") } })
}
