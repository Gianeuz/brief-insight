// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi

import android.Manifest
import android.net.ConnectivityManager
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
import com.kakao.taxi.data.model.BriefState
import com.kakao.taxi.data.model.NewsArticle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

// Re-read consent when returning from Settings. No automatic sharing outside the visible feed.
@Composable
internal fun rememberAiOptions(): AiOptions? {
    if (BriefControls.offline) return null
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

internal data class PersonalInsights(
    val cards: PersonalCards? = null, val message: String? = null, val retry: (() -> Unit)? = null
)

internal fun Sharing.readingsReady(calendarPending: Boolean, activity: ActivityReading) =
    (!calendar || !calendarPending) && (!(this.activity || Insight.Trends in extra) || activity.loaded)

@Composable
internal fun rememberPersonalCards(
    request: PersonalBriefRequest?, state: BriefState, signals: Signals, activity: ActivityReading, agenda: Agenda
): PersonalInsights {
    if (request == null) return PersonalInsights()
    val options = request.options
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (Insight.Media in options.sharing.extra) ObservePlayback()
    val latestBrief by rememberUpdatedState(state)
    val latestActivity by rememberUpdatedState(activity)
    val latestSignals by rememberUpdatedState(signals)
    val latestAgenda by rememberUpdatedState(agenda)
    var attempt by remember { mutableIntStateOf(0) }
    fun unavailable(message: String) = PersonalInsights(message = message, retry = { attempt++ })
    return key(request, attempt) {
        produceState(PersonalInsights(message = "Getting personal insights from Gemini…"), lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    if (context.getSystemService(ConnectivityManager::class.java).activeNetwork == null) {
                        value = unavailable("Gemini is offline. Check your connection.")
                        return@repeatOnLifecycle
                    }
                    val sharing = options.sharing
                    val calendar = sharing.calendar && context.allowed(Manifest.permission.READ_CALENDAR)
                    // Wait for the initial snapshot once. Live sensor ticks must not trigger API calls.
                    withTimeoutOrNull(4000) {
                        snapshotFlow {
                            sharing.readingsReady(calendar && latestAgenda.events == null && !latestAgenda.failed,
                                latestActivity)
                        }.first { it }
                    }
                    val weather = latestBrief.insightWeather(System.currentTimeMillis())
                    val snapshot = context.insightSnapshot(options, weather, latestActivity.daily, latestSignals,
                        latestAgenda.events, latestAgenda.tomorrow)
                    if (snapshot.personal.isEmpty()) {
                        value = unavailable("No readings available for Gemini. Check Personal insights and app permissions.")
                        return@repeatOnLifecycle
                    }
                    val facts = snapshot.general + snapshot.personal
                    val result = Gemini.answer(context, Gemini.Request.Personal, snapshot.prompt(options), options, facts)
                    value = if (result != null) PersonalInsights(cards = personalCards(result, facts))
                        else unavailable("Check your Gemini settings and try again.")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: GeminiFailure) {
                    value = unavailable(geminiMessage(e.status))
                } catch (_: Exception) {
                    value = unavailable("Couldn’t load personal insights from Gemini.")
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
