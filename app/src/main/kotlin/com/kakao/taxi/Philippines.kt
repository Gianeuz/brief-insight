// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.kakao.taxi.data.model.NewsArticle
import kotlinx.coroutines.*
import java.net.HttpURLConnection
import java.net.URL
import java.time.*
import java.time.format.DateTimeFormatter

internal val coverageTopics = listOf("All", "Suspensions", "Weather", "Fuel")
private val coveragePatterns = listOf(
    """\b(?:class(?:es)?|work)\s+(?:suspend(?:ed)?|suspensions?)\b|\b(?:suspend(?:ed|s|ing)?|suspension)\b.*\b(?:class(?:es)?|work)\b|walang ?pasok|no classes""",
    """typhoon|heat index|pagasa|rainfall|\bflood(?:s|ing)?\b(?![ -]control)|tropical (storm|cyclone|depression)|bagyo|habagat""",
    "fuel price|pump price|oil price|diesel|gasoline|kerosene"
)
internal val localTopic = Regex(coveragePatterns.joinToString("|"), RegexOption.IGNORE_CASE)
private val topics = listOf(localTopic) + coveragePatterns.map { Regex(it, RegexOption.IGNORE_CASE) }

internal fun matchesCoverage(title: String, place: String, topic: Int): Boolean =
    topics.getOrElse(topic) { localTopic }.containsMatchIn(title) &&
        title.contains(place.trim(), ignoreCase = true)

internal data class PublicReport(val label: String?, val checked: Long, val loading: Boolean = false, val failed: Boolean = false) {
    fun fresh(now: Long) = label != null && checked > 0 && now - checked in -60_000L until 1_800_000L
    fun status(now: Long) = when {
        fresh(now) -> (if (failed) "Saved · " else "") + label
        loading -> "Checking…"
        else -> "Unavailable · open the source below"
    }
}

private const val PAGASA = "https://bagong.pagasa.dost.gov.ph"
private const val OIL = "https://doe.gov.ph/data-and-prices/liquid-fuels/oil-monitor"
private const val PCO = "https://pco.gov.ph/news_releases/pbbm-declares-2027-regular-and-special-holidays/"
private const val PCO26 = "https://pco.gov.ph/news_releases/pbbm-issues-proclamation-declaring-regular-holidays-special-non-working-days-for-2026/"

// Remaining 2026 and proclaimed 2027 national non-working dates. Variable Eid dates require separate proclamations.
internal val phHolidays = sortedMapOf(
    "2026-12-30" to "Rizal Day", "2026-12-31" to "Last day of the year",
    "2027-01-01" to "New Year’s Day", "2027-02-06" to "Chinese New Year",
    "2027-03-25" to "Maundy Thursday", "2027-03-26" to "Good Friday",
    "2027-03-27" to "Black Saturday", "2027-04-09" to "Araw ng Kagitingan",
    "2027-05-01" to "Labor Day", "2027-06-12" to "Independence Day",
    "2027-08-21" to "Ninoy Aquino Day", "2027-08-30" to "National Heroes Day",
    "2027-11-01" to "All Saints’ Day", "2027-11-02" to "All Souls’ Day",
    "2027-11-30" to "Bonifacio Day", "2027-12-08" to "Immaculate Conception",
    "2027-12-24" to "Christmas Eve", "2027-12-25" to "Christmas Day",
    "2027-12-30" to "Rizal Day", "2027-12-31" to "Last day of the year"
).mapKeys { LocalDate.parse(it.key) }

internal fun holidayBreak(day: LocalDate): Int {
    fun off(d: LocalDate) = d.dayOfWeek.value >= 6 || d in phHolidays
    if (day !in phHolidays) return 0
    var start = day
    var end = day
    while (off(start.minusDays(1))) start = start.minusDays(1)
    while (off(end.plusDays(1))) end = end.plusDays(1)
    return (end.toEpochDay() - start.toEpochDay() + 1).toInt()
}

internal fun bulletinLabel(html: String): String? {
    val body = html.substringAfter("article-content", "").substringBefore("<footer")
    if (body.contains("No Active Tropical Cyclone within the Philippine Area of Responsibility", true))
        return "PAGASA reports no active cyclone in the Philippine area of responsibility"
    return Regex("""Tropical Cyclone Bulletin\s*(?:No\.?|#)\s*\d+[a-z]?""", RegexOption.IGNORE_CASE)
        .find(body.replace(Regex("<[^>]+>"), " "))?.value
}

internal fun oilLabel(html: String) =
    Regex("""Oil Monitor (?:for )?\d{1,2} [A-Za-z]{3,9}(?: 20\d\d)?""", RegexOption.IGNORE_CASE)
        .find(html)?.value

private fun page(address: String): String {
    val connection = URL(address).also { com.kakao.taxi.BriefControls.checkNetwork() }.openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        connection.inputStream.bufferedReader().use { it.readText() }
    } catch (_: java.io.IOException) { "" }
      catch (_: SecurityException) { "" }
      finally { connection.disconnect() }
}

@Composable
internal fun PhilippinesCard(news: List<NewsArticle>, now: Long, open: (NewsArticle) -> Unit) {
    val context = LocalContext.current
    val date = Instant.ofEpochMilli(now).atZone(ZoneId.of("Asia/Manila")).toLocalDate()
    val holidays = phHolidays.entries.filter { it.key >= date }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var place by rememberSaveable { mutableStateOf("") }
    var topic by rememberSaveable { mutableIntStateOf(0) }
    var refresh by remember { mutableIntStateOf(0) }
    val prefs = context.getSharedPreferences("public_updates", 0)
    @Composable
    fun report(key: String, url: String, parse: (String) -> String?): PublicReport {
        val saved = PublicReport(prefs.getString(key, null), prefs.getLong("$key.checked", 0))
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        return produceState(saved, refresh, lifecycle) {
            var force = refresh > 0
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (isActive) {
                    val current = System.currentTimeMillis()
                    if (!force && value.fresh(current)) {
                        delay((value.checked + 1_800_000L - current).coerceIn(1L, 1_800_000L))
                        continue
                    }
                    force = false
                    value = value.copy(loading = true, failed = false)
                    val label = withContext(Dispatchers.IO) { parse(page(url)) }
                    val checked = System.currentTimeMillis()
                    if (label != null) {
                        prefs.edit {
                            putString(key, label)
                            putLong("$key.checked", checked)
                        }
                        value = PublicReport(label, checked)
                    } else {
                        value = value.copy(loading = false, failed = true)
                        delay(1_800_000L)
                    }
                }
            }
        }.value
    }
    val bulletin = report("bulletin", "$PAGASA/tropical-cyclone-bulletin-iframe", ::bulletinLabel)
    val oil = report("oil", OIL, ::oilLabel)
    fun visit(url: String) {
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (_: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(context, "No browser installed", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val related = news.filter { matchesCoverage(it.title, place, topic) }.take(5)
    InsightPanel {
        Text("Across the Philippines", fontWeight = FontWeight.Bold, fontSize = 19.sp)
        if (holidays.isNotEmpty()) {
            Text("National holidays · Manila time", style = MaterialTheme.typography.titleSmall)
            holidays.take(if (expanded) holidays.size else 1).forEach { holiday ->
                val length = holidayBreak(holiday.key)
                val label = holiday.key.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy"))
                Text("$label · ${holiday.value}" + if (length >= 3) "\n$length days off on a Monday–Friday schedule" else "",
                    Modifier.fillMaxWidth().clickable { visit(if (holiday.key.year == 2026) PCO26 else PCO) }
                        .padding(vertical = 5.dp), fontWeight = FontWeight.Medium)
            }
            if (holidays.size > 1) TextButton({ expanded = !expanded }) {
                Text(if (expanded) "Show fewer" else "See upcoming holidays")
            }
            if (expanded) Text("Listed dates through 2027. Tap a date for the proclamation. Additional dates may be announced.",
                style = MaterialTheme.typography.bodySmall)
        }
        HorizontalDivider()
        Text("Official sources", style = MaterialTheme.typography.titleMedium)
        listOf("PAGASA" to bulletin, "DOE" to oil).forEach { (name, item) ->
            Text("$name · ${item.status(now)}", fontSize = 14.sp)
            if (item.label != null && item.fresh(now)) {
                val stamp = Instant.ofEpochMilli(item.checked).atZone(ZoneId.of("Asia/Manila"))
                    .format(DateTimeFormatter.ofPattern("MMM d, h:mm a"))
                Text("Checked $stamp Manila time", style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("National updates only. Check official sources for current local advisories.", fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton({ visit("$PAGASA/tropical-cyclone/severe-weather-bulletin") }) { Text("Cyclone bulletin") }
            OutlinedButton({ visit("$PAGASA/weather/weather-advisory") }) { Text("Weather advisory") }
            OutlinedButton({ visit("$PAGASA/flood") }) { Text("Flood updates") }
            OutlinedButton({ visit("$PAGASA/weather/heat-index") }) { Text("Heat index") }
            OutlinedButton({ visit(OIL) }) { Text("DOE Oil Monitor") }
            TextButton({ refresh++ }, enabled = !bulletin.loading && !oil.loading) { Text("Check again") }
        }
        HorizontalDivider()
        Text("Related headlines", style = MaterialTheme.typography.titleMedium)
        BriefChoices(coverageTopics, coverageTopics[topic]) { topic = it }
        OutlinedTextField(place, { place = it.take(60) }, Modifier.fillMaxWidth(),
            singleLine = true, label = { Text("City or province in headline") },
            trailingIcon = { if (place.isNotEmpty()) TextButton({ place = "" }) { Text("Clear") } })
        Text("Filters loaded headlines only. Confirm suspensions with your school or local government.",
            style = MaterialTheme.typography.bodySmall)
        if (related.isEmpty()) Text("No matching headlines in this brief.", fontSize = 14.sp)
        related.forEach { story ->
            Text("${story.source} · ${story.title}", Modifier.fillMaxWidth().clickable { open(story) }
                .padding(vertical = 6.dp), fontSize = 14.sp)
        }
    }
}
