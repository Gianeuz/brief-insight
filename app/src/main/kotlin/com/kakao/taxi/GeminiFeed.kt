// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.Manifest
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kakao.taxi.data.model.NewsArticle
import com.kakao.taxi.data.model.WeatherData
import com.kakao.taxi.data.repository.HealthConnectRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.koin.core.context.GlobalContext
import java.time.LocalDateTime

// Re-read consent when returning from Settings. No automatic sharing outside the visible feed.
@Composable
internal fun rememberAiOptions(): AiOptions? {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState<AiOptions?>(null, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                value = withContext(Dispatchers.IO) {
                    if (runCatching { Gemini.mode(context) }.getOrNull() == GeminiMode.Enabled)
                        context.aiOptions() else null
                }
                awaitCancellation()
            } finally {
                value = null
            }
        }
    }.value
}

@Composable
internal fun rememberPersonalCards(
    options: AiOptions?, weather: WeatherData, refresh: Long, signals: Signals,
    daily: DailyActivity, today: List<TodayEvent>?, tomorrow: List<TodayEvent>?
): PersonalCards? {
    if (options == null || options.sharing == Sharing()) return null
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestActivity by rememberUpdatedState(daily)
    val latestSignals by rememberUpdatedState(signals)
    val latestToday by rememberUpdatedState(today)
    val latestTomorrow by rememberUpdatedState(tomorrow)
    return key(options, refresh) {
        produceState<PersonalCards?>(null, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    val sharing = options.sharing
                    val calendar = sharing.calendar && context.allowed(Manifest.permission.READ_CALENDAR)
                    // Wait for the initial snapshot once. Live sensor ticks must not trigger API calls.
                    withTimeoutOrNull(4000) {
                        snapshotFlow {
                            (!calendar || latestToday != null && latestTomorrow != null) &&
                                (!sharing.activity || latestActivity != DailyActivity())
                        }.first { it }
                    }
                    val time = LocalDateTime.now()
                    val yesterday = if (sharing.activity && latestActivity.steps != null) {
                        GlobalContext.get().get<HealthConnectRepository>().weekEnding(time.toLocalDate())
                            .get(time.toLocalDate().minusDays(1))?.first
                    } else null
                    val allowed = sharing.copy(calendar = calendar && context.allowed(Manifest.permission.READ_CALENDAR))
                    val personal = personalFacts(allowed, latestActivity, yesterday, latestSignals,
                        latestToday, latestTomorrow, System.currentTimeMillis())
                    if (personal.isEmpty()) return@repeatOnLifecycle
                    val general = weatherFacts(weather, time)
                    val prompt = insightPrompt(options.style, general, personal)
                    val result = Gemini.answer(context, Gemini.Request.Personal, prompt, options)
                    if (result != null) value = personalCards(result, general + personal)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Keep the general brief and local alerts.
                }
            }
        }.value
    }
}

@Composable
internal fun ExplainNews(article: NewsArticle, options: AiOptions) {
    val context = LocalContext.current
    var showing by remember(article) { mutableStateOf(false) }
    TextButton({ showing = true }) { Text("Explain with Gemini") }
    if (!showing) return
    var answer by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(onDismissRequest = { showing = false },
        title = {
            if (answer.isEmpty()) Text("Explain this story?")
            else Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GeminiSparkle(MaterialTheme.colorScheme.primary, 24.dp)
                Text("In plain language")
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(article.title, style = MaterialTheme.typography.titleSmall)
                when {
                    loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    answer.isNotBlank() -> {
                        Text(answer)
                        Text("Based on the headline and available excerpt from ${article.source}. Check the original for details.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    else -> {
                        Text("Send this headline and available excerpt to Google for a plain-language explanation. This can use your Gemini quota.")
                        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            if (answer.isEmpty()) TextButton({
                loading = true
                scope.launch {
                    try {
                        val result = Gemini.answer(context, Gemini.Request.News, explanationPrompt(options.style, article), options)
                        answer = result?.line("explanation", 1500).orEmpty()
                        if (answer.isEmpty()) error = "Check Gemini settings and try again."
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: GeminiFailure) {
                        error = geminiMessage(e.status)
                    } catch (_: Exception) {
                        error = "Couldn’t explain this story. Try again later."
                    } finally {
                        loading = false
                    }
                }
            }, enabled = !loading) { Text(if (error.isEmpty()) "Explain" else "Retry") }
        },
        dismissButton = { TextButton({ showing = false }) { Text("Close") } })
}
