// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.data.repository

import com.kakao.taxi.service.BriefArt
import android.Manifest
import com.kakao.taxi.routinePrefs
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.CancellationSignal
import android.os.SystemClock
import android.location.LocationManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.kakao.taxi.data.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.kakao.taxi.Gemini
import com.kakao.taxi.aiOptions
import com.kakao.taxi.line
import com.kakao.taxi.periodAt
import com.kakao.taxi.weatherFacts
import com.google.gson.Gson
import java.time.LocalDateTime
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import kotlin.coroutines.resume

class NowBriefRepository(
    private val context: Context,
    private val dataStore: DataStoreRepository
) {
    companion object {
        private const val TAG = "NowBriefRepository"
        // The news edition is independent of the phone locale and weather coordinates.
        private val PH_FEEDS = listOf(
            Triple("National", "GMA News", "https://data.gmanetwork.com/gno/rss/news/nation/feed.xml"),
            Triple("National", "Rappler", "https://www.rappler.com/philippines/feed/"),
            Triple("National", "The Manila Times", "https://www.manilatimes.net/news/national/feed/"),
            Triple("Business", "GMA News", "https://data.gmanetwork.com/gno/rss/money/feed.xml"),
            Triple("Metro Manila", "GMA News", "https://data.gmanetwork.com/gno/rss/news/metro/feed.xml"),
            Triple("Regions", "GMA News", "https://data.gmanetwork.com/gno/rss/news/regions/feed.xml")
        )
    }

    private val _briefState = MutableStateFlow(BriefState(isLoading = false))
    val briefState: StateFlow<BriefState> = _briefState.asStateFlow()


    private var quoteIndex = (0..99).random()
    private val quotePool = listOf(
        // Motivation & success
        "The best way to predict the future is to create it. — Abraham Lincoln",
        "It always seems impossible until it's done. — Nelson Mandela",
        "Do what you can, with what you have, where you are. — Theodore Roosevelt",
        "In the middle of difficulty lies opportunity. — Albert Einstein",
        "The journey of a thousand miles begins with one step. — Lao Tzu",
        "That which does not kill us makes us stronger. — Friedrich Nietzsche",
        "You miss 100% of the shots you don't take. — Wayne Gretzky",
        "Whether you think you can or you think you can't, you're right. — Henry Ford",
        "The only way to do great work is to love what you do. — Steve Jobs",
        "Simplicity is the ultimate sophistication. — Leonardo da Vinci",
        "Stay hungry, stay foolish. — Steve Jobs",
        "Be yourself; everyone else is already taken. — Oscar Wilde",
        "I have not failed. I've just found 10,000 ways that won't work. — Thomas Edison",
        "You only live once, but if you do it right, once is enough. — Mae West",
        "Live as if you were to die tomorrow. Learn as if you were to live forever. — Mahatma Gandhi",
        "Without music, life would be a mistake. — Friedrich Nietzsche",
        "The secret of getting ahead is getting started. — Mark Twain",
        "It does not matter how slowly you go as long as you do not stop. — Confucius",
        "Our greatest glory is not in never falling, but in rising every time we fall. — Confucius",
        "Everything you've ever wanted is on the other side of fear. — George Addair",
        "Dream big and dare to fail. — Norman Vaughan",
        "You must be the change you wish to see in the world. — Mahatma Gandhi",
        "When we strive to become better than we are, everything around us becomes better too. — Paulo Coelho",
        "Happiness is not something ready made. It comes from your own actions. — Dalai Lama",
        "It is during our darkest moments that we must focus to see the light. — Aristotle",
        "Try to be a rainbow in someone's cloud. — Maya Angelou",
        "Do not go where the path may lead; go instead where there is no path and leave a trail. — Ralph Waldo Emerson",
        "Not how long, but how well you have lived is the main thing. — Seneca",
        "Your time is limited, so don't waste it living someone else's life. — Steve Jobs",
        "Get busy living or get busy dying. — Stephen King",
        // Wisdom & philosophy
        "Knowing yourself is the beginning of all wisdom. — Aristotle",
        "The unexamined life is not worth living. — Socrates",
        "We are what we repeatedly do. Excellence is not an act, but a habit. — Aristotle",
        "Count your age by friends, not years. Count your life by smiles, not tears. — John Lennon",
        "In three words I can sum up everything I've learned about life: it goes on. — Robert Frost",
        "No act of kindness, no matter how small, is ever wasted. — Aesop",
        "To live is the rarest thing in the world. Most people exist, that is all. — Oscar Wilde",
        "Yesterday is history, tomorrow is a mystery, today is a gift — that's why it's called the present. — Eleanor Roosevelt",
        "A friend is someone who knows all about you and still loves you. — Elbert Hubbard",
        "To handle yourself, use your head; to handle others, use your heart. — Eleanor Roosevelt",
        // Perseverance
        "Fall seven times, stand up eight. — Japanese Proverb",
        "Hard times never last, but hard people do. — Robert H. Schuller",
        "Tough times never last, but tough people do. — Dr. Robert Schuller",
        "The gem cannot be polished without friction, nor man perfected without trials. — Chinese Proverb",
        "Character cannot be developed in ease and quiet. — Helen Keller",
        "You are never too old to set another goal or to dream a new dream. — C.S. Lewis",
        "The difference between ordinary and extraordinary is that little extra. — Jimmy Johnson",
        "Don't watch the clock; do what it does. Keep going. — Sam Levenson",
        "Energy and persistence conquer all things. — Benjamin Franklin",
        "Perseverance is not a long race; it is many short races one after the other. — Walter Elliot",
        // Creativity & learning
        "Creativity is intelligence having fun. — Albert Einstein",
        "An investment in knowledge pays the best interest. — Benjamin Franklin",
        "Education is the most powerful weapon which you can use to change the world. — Nelson Mandela",
        "The more that you read, the more things you will know. — Dr. Seuss",
        "Logic will get you from A to B. Imagination will take you everywhere. — Albert Einstein",
        "The greatest discovery of all time is that a person can change his future by merely changing his attitude. — Oprah Winfrey",
        "Once you stop learning, you start dying. — Albert Einstein",
        "The beautiful thing about learning is that no one can take it away from you. — B.B. King",
        // Courage & action
        "Courage is not the absence of fear, but the triumph over it. — Nelson Mandela",
        "It takes courage to grow up and become who you really are. — E.E. Cummings",
        "The most courageous act is still to think for yourself. Aloud. — Coco Chanel",
        "Life shrinks or expands in proportion to one's courage. — Anais Nin",
        "Twenty years from now you will be more disappointed by the things you didn't do than by the ones you did. — Mark Twain",
        "A ship in harbor is safe, but that is not what ships are built for. — John A. Shedd",
        "Do one thing every day that scares you. — Eleanor Roosevelt",
        "You don't have to be great to start, but you have to start to be great. — Zig Ziglar",
        // Happiness & peace
        "Happiness depends upon ourselves. — Aristotle",
        "The purpose of our lives is to be happy. — Dalai Lama",
        "Very little is needed to make a happy life; it is all within yourself. — Marcus Aurelius",
        "Whoever is happy will make others happy too. — Anne Frank",
        "Happiness is not a destination, it is a way of life. — Burton Hills",
        "The happiest people don't have the best of everything, they make the best of everything. — Anonymous",
        "Joy is not in things; it is in us. — Richard Wagner",
        "Be happy for this moment. This moment is your life. — Omar Khayyam",
        // Indian wisdom
        "Strength does not come from physical capacity. It comes from an indomitable will. — Mahatma Gandhi",
        "You have power over your mind — not outside events. Realize this, and you will find strength. — Marcus Aurelius",
        "First they ignore you, then they laugh at you, then they fight you, then you win. — Mahatma Gandhi",
        "A man is but the product of his thoughts. What he thinks, he becomes. — Mahatma Gandhi",
        "The best way to find yourself is to lose yourself in the service of others. — Mahatma Gandhi",
        "Arise, awake, and stop not until the goal is achieved. — Swami Vivekananda",
        "Take up one idea. Make that one idea your life. — Swami Vivekananda",
        "Talk to yourself once in a day, otherwise you may miss meeting an excellent person. — Swami Vivekananda",
        "In a gentle way, you can shake the world. — Mahatma Gandhi",
        "The future depends on what you do today. — Mahatma Gandhi",
        // Tech & modern
        "Move fast and break things. — Mark Zuckerberg",
        "Make something people want. — Paul Graham",
        "The best way to not feel hopeless is to get up and do something. — Barack Obama",
        "We cannot solve our problems with the same thinking we used when we created them. — Albert Einstein",
        "Innovation distinguishes between a leader and a follower. — Steve Jobs",
        "The people who are crazy enough to think they can change the world are the ones who do. — Steve Jobs",
        "Technology is best when it brings people together. — Matt Mullenweg",
        "Any sufficiently advanced technology is indistinguishable from magic. — Arthur C. Clarke",
        // Short punchy
        "Just do it. — Nike",
        "Think different. — Apple",
        "Less is more. — Ludwig Mies van der Rohe",
        "Progress, not perfection. — Anonymous",
        "Done is better than perfect. — Sheryl Sandberg",
        "Work hard, be kind, and amazing things will happen. — Conan O'Brien",
        "Act as if what you do makes a difference. It does. — William James",
        "Nothing is impossible. The word itself says 'I'm possible.' — Audrey Hepburn",
        "If not us, who? If not now, when? — John F. Kennedy",
        "Be the change. — Mahatma Gandhi"
    ).shuffled().toMutableList()

    fun getNextQuote(): String = quotePool[quoteIndex++ % quotePool.size]

    // An in-flight refresh must never repopulate the previous city's cards.
    @Volatile private var selectionVersion = 0L
    @Synchronized internal fun chooseCity(city: WeatherPlace?) {
        context.chooseWeatherPlace(city)
        selectionVersion++
        _briefState.update { it.forLocation(city?.cityId, context.canShowForecast()) }
        com.kakao.taxi.BriefHomeWidget.refresh(context)
        com.kakao.taxi.BriefWidget.refresh(context, false)
    }

    @Synchronized private fun publishWeather(version: Long, weather: WeatherData): Boolean {
        if (selectionVersion != version || !context.canShowForecast()) return false
        _briefState.update { it.copy(weather = weather, weatherAt = System.currentTimeMillis()) }
        com.kakao.taxi.BriefWidget.cacheWeather(context, weather)
        com.kakao.taxi.BriefWidget.refresh(context, false)
        return true
    }

    fun getContextualGreeting(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greetings = when {
            hour < 4  -> listOf("Still up? Rest well", "Burning the midnight oil", "Late night, take care")
            hour < 12 -> listOf("Good morning", "Rise and shine", "Morning! Let's make it great", "Good morning! Ready for today?")
            hour < 17 -> listOf("Good afternoon", "Hope your day's going well", "Afternoon! Keep the momentum")
            hour < BriefArt.NIGHT_START -> listOf("Good evening", "Evening! Time to unwind", "Good evening! How was your day?")
            else      -> listOf("Time to relax", "Good night! Rest up", "Winding down for the night")
        }
        return greetings.random()
    }

    private val refreshLock = Mutex()
    private val cache = BriefCache(context.noBackupFilesDir)
    private var restored = false

    private fun offline() = com.kakao.taxi.BriefControls.offline || context.getSystemService(android.net.ConnectivityManager::class.java).activeNetwork == null

    suspend fun refreshAll(force: Boolean = true) = withContext(Dispatchers.IO) {
        refreshLock.withLock {
            val saved = if (restored) null else cache.read()
            restored = true
            val version = selectionVersion
            val city = context.manualCity()
            val enabled = context.canShowForecast()
            _briefState.update {
                if (selectionVersion != version) it else (saved ?: it).forLocation(city?.cityId, enabled)
            }
            if (offline()) {
                _briefState.update {
                    val message = if (it.weatherAt > 0 || it.newsAt > 0) "Offline · Showing saved content"
                        else "Offline · No saved brief yet"
                    it.copy(isLoading = false, error = "$message. Tap to retry.")
                }
                return@withLock
            }
            val existing = _briefState.value
            val nowMs = System.currentTimeMillis()
            fun due(key: String, at: Long) = force || nowMs - at !in 0 until com.kakao.taxi.BriefControls.refreshMs(key)
            val needNews = due("newsRefresh", existing.newsAt)
            val needWeather = enabled && due("weatherRefresh",existing.weatherAt)
            val needSummary = due("summaryRefresh",existing.summaryAt)
            if (!needWeather && !needNews && !needSummary) {
                _briefState.update { it.copy(error = null,isLoading = false) }
                return@withLock
            }
            _briefState.update { it.copy(isLoading = true, error = null) }
            try {
                val newsRequest = async {
                    if (!needNews) return@async existing.news
                    val articles = try { fetchNews() }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { emptyList<NewsArticle>() }
                    if (articles.isNotEmpty()) {
                        _briefState.update { it.copy(news = articles, newsAt = System.currentTimeMillis()) }
                    }
                    articles
                }
                val place = if (needWeather) city ?: devicePlace() else null
                val weather = if (!needWeather && enabled) existing.weather else if (place != null && version == selectionVersion) fetchWeather(place) else WeatherData()
                val received = weather.forecast.isNotEmpty() && (!needWeather || publishWeather(version, weather))
                val news = newsRequest.await()
                if (version != selectionVersion) return@withLock
                val missing = listOfNotNull(
                    "weather".takeIf { enabled && !received },
                    "news".takeIf { news.isEmpty() }
                ).joinToString(" and ")
                // Build a local summary from this refresh's successes only.
                val summary = when {
                    !needSummary -> null
                    received && news.isNotEmpty() -> fetchGeminiSummary(weather, news)
                    received || news.isNotEmpty() -> localSummary(if (received) weather else WeatherData(), news,
                        context.routinePrefs.getString("language", null))
                    else -> null
                }
                val now = System.currentTimeMillis()
                _briefState.update {
                    if (selectionVersion != version) it else it.copy(
                        summary = summary ?: it.summary,
                        summaryAt = if (summary != null) now else it.summaryAt,
                        lastUpdated = if (missing.isEmpty()) now else it.lastUpdated,
                        error = if (missing.isEmpty()) null else "Couldn’t refresh $missing. Tap to retry.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Brief refresh failed")
                _briefState.update { it.copy(error = "Couldn’t refresh the brief. Tap to retry.") }
            } finally {
                _briefState.update { it.copy(isLoading = false) }
                cache.write(_briefState.value)
            }
        }
    }

    // Frequent widget refreshes should never use the user's API quota.
    suspend fun refreshQuoteAndMusic() = withContext(Dispatchers.IO) {
        val current = _briefState.value
        if (!current.isLoading && current.summaryAt > 0) {
            _briefState.compareAndSet(current, current.copy(summary = current.summary.copy(quote = getNextQuote())))
        }
        Unit
    }

    // ── LOCATION ────────────────────────────────────────────────────

    private suspend fun devicePlace(): WeatherPlace? {
        if (!context.canShowForecast() || context.manualCity() != null) return null
        val saved = try { dataStore.loadLocation() } catch (_: java.io.IOException) { null }
        if (saved != null && saved.recent(System.currentTimeMillis(), FIX_LIFETIME)) return saved
        val fix = try { tryGetFreshLocation() }
            catch (_: SecurityException) { null }
            catch (_: IllegalArgumentException) { null }
        if (fix == null) return saved?.takeIf { it.recent(System.currentTimeMillis(), SAVED_LIFETIME) }
        if (!context.canShowForecast() || context.manualCity() != null) return null
        val time = System.currentTimeMillis() - fix.ageMillis()
        val place = WeatherPlace(reverseGeocode(fix.latitude, fix.longitude), fix.latitude, fix.longitude,
            fixedAt = time)
        try { dataStore.saveLocation(place) } catch (_: java.io.IOException) { }
        return place
    }

    private fun Location.ageMillis() = (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000L

    private suspend fun tryGetFreshLocation(): Location? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) return null
        val manager = context.getSystemService(LocationManager::class.java)
        val providers = manager.getProviders(true)
        // Filter by age before ranking. An old accurate fix must not beat a fresh coarse fix.
        providers.mapNotNull { manager.getLastKnownLocation(it) }
            .filter { it.ageMillis() in 0 until FIX_LIFETIME }
            .minByOrNull { it.ageMillis() }?.let { return it }
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER).firstOrNull { it in providers } ?: return null
        return withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<Location?> { continuation ->
                val signal = CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                manager.getCurrentLocation(provider, signal, context.mainExecutor) { location ->
                    continuation.resume(location?.takeIf { it.ageMillis() in 0 until FIX_LIFETIME })
                }
            }
        }
    }

    private fun reverseGeocode(lat: Double, lon: Double): String {
        return try {
            val url = "https://nominatim.openstreetmap.org/reverse?lat=$lat&lon=$lon&format=json&zoom=10&accept-language=en"
            val conn = URL(url).also { com.kakao.taxi.BriefControls.checkNetwork() }.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "BriefInsight/1.3 (https://github.com/Gianeuz/brief-insight)")
            conn.setRequestProperty("Accept-Language", "en")
            val body = try {
                if (conn.responseCode !in 200..299) return "Device location"
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
            val json = JSONObject(body)
            val addr = json.optJSONObject("address")

            // English city name — try progressively broader fields
            addr?.optString("city")?.takeIf       { it.isNotBlank() }
                ?: addr?.optString("town")?.takeIf    { it.isNotBlank() }
                ?: addr?.optString("municipality")?.takeIf { it.isNotBlank() }
                ?: addr?.optString("village")?.takeIf  { it.isNotBlank() }
                ?: addr?.optString("suburb")?.takeIf   { it.isNotBlank() }
                ?: addr?.optString("district")?.takeIf { it.isNotBlank() }
                ?: addr?.optString("county")?.takeIf   { it.isNotBlank() }
                ?: addr?.optString("state")?.takeIf    { it.isNotBlank() }
                ?: json.optString("display_name").split(",").firstOrNull()?.trim()
                ?: "Device location"
        } catch (e: Exception) {
            Log.e(TAG, "reverseGeocode error")
            "Device location"
        }
    }

    // ── WEATHER ─────────────────────────────────────────────────────

    internal suspend fun widgetWeather(): WeatherData? {
        if (offline() || !context.canShowForecast()) return null
        val saved = context.manualCity() ?: dataStore.loadLocation()?.takeIf {
            it.recent(System.currentTimeMillis(), SAVED_LIFETIME)
        } ?: return null
        return fetchWeather(saved, widget = true)
    }

    private suspend fun fetchWeather(place: WeatherPlace, widget: Boolean = false): WeatherData = withContext(Dispatchers.IO) {
        try {
            val (city, lat, lon) = place
            val url = "https://api.open-meteo.com/v1/forecast?" +
                      "latitude=$lat&longitude=$lon" +
                      "&current=temperature_2m,relative_humidity_2m,apparent_temperature," +
                      "weather_code,wind_speed_10m,precipitation_probability,uv_index,visibility" +
                      "&hourly=temperature_2m,weather_code,is_day&daily=weather_code,precipitation_probability_max,sunrise,sunset,temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=2"
            val json    = JSONObject(httpGet(url, timeout = if (widget) 2000 else 10000))
            val current = json.getJSONObject("current")
            val daily   = json.getJSONObject("daily")
            val currentCode = current.getInt("weather_code")
            val condition = wmoToCondition(currentCode)

            // Fetch Air Quality Index from Open-Meteo AQI endpoint (free, no key needed)
            var aqiValue = 0
            var aqiLabel = ""
            if (!widget) try {
                val aqiUrl = "https://air-quality-api.open-meteo.com/v1/air-quality?" +
                    "latitude=$lat&longitude=$lon&current=european_aqi"
                val aqiJson = JSONObject(httpGet(aqiUrl))
                aqiValue = aqiJson.getJSONObject("current").getInt("european_aqi")
                require(aqiValue >= 0)
                aqiLabel = when {
                    aqiValue <= 20  -> "Good"
                    aqiValue <= 40  -> "Fair"
                    aqiValue <= 60  -> "Moderate"
                    aqiValue <= 80  -> "Poor"
                    aqiValue <= 100 -> "Very Poor"
                    else            -> "Hazardous"
                }
            } catch (e: Exception) {
                Log.w(TAG, "AQI fetch failed (non-critical): ${e.javaClass.simpleName}")
            }

            val hourly = json.getJSONObject("hourly")
            val times = hourly.getJSONArray("time")
            val now = current.getString("time")
            val start = (0 until times.length()).indexOfLast { times.getString(it) <= now }.coerceAtLeast(0)
            val forecast = (start until minOf(start + 6, times.length())).map { i ->
                com.kakao.taxi.data.model.ForecastHour(
                    formatTime(times.getString(i)).replace(":00", ""),
                    kotlin.math.round(hourly.getJSONArray("temperature_2m").getDouble(i)).toInt(),
                    hourly.getJSONArray("weather_code").getInt(i),
                    hourly.getJSONArray("is_day").getInt(i) == 1,
                    runCatching {
                        java.time.LocalDateTime.parse(times.getString(i))
                            .atZone(java.time.ZoneId.of(json.getString("timezone"))).toInstant().toEpochMilli()
                    }.getOrDefault(0L))
            }
            val nextSun = listOf("sunrise" to 0, "sunset" to 0, "sunrise" to 1)
                .firstOrNull { (event, day) -> daily.getJSONArray(event).optString(day) > now }
            fun solarTime(key: String) = runCatching {
                java.time.LocalDateTime.parse(daily.getJSONArray(key).getString(0))
                    .atZone(java.time.ZoneId.of(json.getString("timezone"))).toInstant().toEpochMilli()
            }.getOrDefault(0L)
            WeatherData(
                currentCode = currentCode,
                sunriseAt = solarTime("sunrise"),
                sunsetAt = solarTime("sunset"),
                tomorrow = daily.optJSONArray("time")?.optString(1)?.takeIf { it.isNotBlank() }?.let { date ->
                    val high = daily.getJSONArray("temperature_2m_max").optDouble(1)
                    val low = daily.getJSONArray("temperature_2m_min").optDouble(1)
                    val code = daily.optJSONArray("weather_code")?.optInt(1, -1) ?: -1
                    if (high.isFinite() && low.isFinite() && code >= 0)
                        DayForecast(date, wmoToCondition(code), kotlin.math.round(high).toInt(),
                            kotlin.math.round(low).toInt(), daily.optJSONArray("precipitation_probability_max")
                                ?.optInt(1, -1)?.takeIf { it in 0..100 })
                    else null
                },
                cityId = place.cityId,
                lastKnown = place.cityId == null && !place.recent(System.currentTimeMillis(), FIX_LIFETIME),
                forecast = forecast,
                high = kotlin.math.round(daily.getJSONArray("temperature_2m_max").getDouble(0)).toInt(),
                low = kotlin.math.round(daily.getJSONArray("temperature_2m_min").getDouble(0)).toInt(),
                nextSunEvent = nextSun?.let { (event, day) ->
                    event.replaceFirstChar { it.uppercaseChar() } + " at " + formatTime(daily.getJSONArray(event).getString(day))
                }.orEmpty(),
                condition         = condition,
                temperature       = current.getDouble("temperature_2m"),
                feelsLike         = current.getDouble("apparent_temperature"),
                humidity          = current.getInt("relative_humidity_2m"),
                windSpeed         = current.getDouble("wind_speed_10m"),
                cityName          = city,
                uvIndex           = current.optInt("uv_index", 0),
                visibility        = current.optDouble("visibility", 10000.0) / 1000,
                rainChance        = current.optInt("precipitation_probability", 0),
                sunrise           = formatTime(daily.getJSONArray("sunrise").getString(0)),
                sunset            = formatTime(daily.getJSONArray("sunset").getString(0)),
                airQualityIndex   = aqiValue,
                airQualityLabel   = aqiLabel,
            )
        } catch (e: Exception) {
            Log.e(TAG, "fetchWeather error")
            WeatherData()
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // RSS PARSER — no external library, pure XML string parsing
    // ══════════════════════════════════════════════════════════════════

    private data class RssItem(
        val title: String,
        val description: String,
        val link: String,
        val pubDate: String,
        val source: String,
        val category: String,
        val image: String?
    )

    /** Fetch one RSS URL and return parsed items. Tolerates malformed XML. */
    private fun fetchRss(url: String, defaultCategory: String, sourceName: String): List<RssItem> {
        return try {
            val xml  = httpGetSafe(url, mapOf("User-Agent" to "NowBriefApp/2.0 RSS reader"))
            parseRssXml(xml, defaultCategory, sourceName)
        } catch (e: Exception) {
            Log.w(TAG, "RSS fetch failed $url: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    /** Regex-based RSS/Atom XML parser — works without Android XML parser quirks */
    private fun parseRssXml(xml: String, defaultCategory: String, sourceName: String): List<RssItem> {
        val items = mutableListOf<RssItem>()
        // Match <item>...</item> or <entry>...</entry> (Atom)
        val itemPattern = Regex("""<(?:item|entry)[^>]*>(.*?)</(?:item|entry)>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        fun tag(block: String, name: String): String {
            val pattern = Regex("""<$name[^>]*>(?:<!\[CDATA\[)?(.*?)(?:]]>)?</$name>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            return pattern.find(block)?.groupValues?.get(1)?.trim()
                ?.replace("&amp;", "&")?.replace("&lt;", "<")?.replace("&gt;", ">")
                ?.replace("&quot;", "\"")?.replace("&#39;", "'")
                ?.replace(Regex("<[^>]+>"), "")  // strip inner tags
                ?.trim() ?: ""
        }
        fun attrOrTag(block: String, tag: String, attr: String): String {
            val attrVal = Regex("""<$tag[^>]*$attr=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1) ?: ""
            return attrVal.ifBlank { tag(block, tag) }
        }

        for (match in itemPattern.findAll(xml)) {
            val block = match.groupValues[1]
            val title = android.text.Html.fromHtml(tag(block, "title"), 0).toString().trim().take(200).ifBlank { continue }
            val link  = attrOrTag(block, "link", "href").ifBlank { tag(block, "guid") }
            if (!link.startsWith("https://") && !link.startsWith("http://")) continue
            val desc  = tag(block, "description").ifBlank { tag(block, "summary") }.ifBlank { tag(block, "content") }.take(300)
            val date  = tag(block, "pubDate").ifBlank { tag(block, "published") }.ifBlank { tag(block, "updated") }
            val cat   = defaultCategory
            val src   = sourceName.ifBlank {
                try { java.net.URL(link).host.removePrefix("www.") } catch (_: Exception) { "rss" }
            }
            val image = Regex("""<(?:media:thumbnail|media:content|enclosure|img)\b[^>]*?(?:url|src)=["'](https://[^"']+)""", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.get(1)?.replace("&amp;", "&")
            items.add(RssItem(title, desc, link, date, src, cat.replaceFirstChar { it.uppercaseChar() }, image))
            if (items.size >= 8) break
        }
        return items
    }

    private fun RssItem.toArticle() = NewsArticle(
        title       = title,
        description = description,
        source      = source,
        url         = link,
        publishedAt = formatNewsDate(pubDate),
        category    = category,
        imageUrl    = image
    )

    private suspend fun fetchNews(): List<NewsArticle> = withContext(Dispatchers.IO) {
        val articles = coroutineScope {
            PH_FEEDS.map { (section, publisher, url) ->
                async { fetchRss(url, section, publisher) }
            }.flatMap { it.await() }
        }.sortedByDescending { parseRssDateMs(it.pubDate) }
            .distinctBy { it.link.substringBefore('?') }
            .distinctBy { it.title.lowercase().take(65) }

        // Give each publisher a lead slot, then fill the rest in time order.
        val leads = articles.filter { it.category == "National" }
            .distinctBy { it.source }
        val localUpdates = articles.filter { com.kakao.taxi.localTopic.containsMatchIn(it.title) }.take(3)
        val domestic = (leads + localUpdates + articles).distinctBy { it.link }.take(30).map { it.toArticle() }
        domestic
    }

    /** Parse RSS pubDate or ISO date to epoch ms for sorting */
    private fun parseRssDateMs(raw: String): Long {
        if (raw.isBlank()) return 0L
        return try {
            listOf(
                "EEE, dd MMM yyyy HH:mm:ss Z",
                "EEE, dd MMM yyyy HH:mm:ss zzz",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ssZ",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd HH:mm:ss"
            ).firstNotNullOfOrNull { fmt ->
                try { SimpleDateFormat(fmt, Locale.US).also { it.timeZone = TimeZone.getTimeZone("UTC") }.parse(raw)?.time }
                catch (_: Exception) { null }
            } ?: 0L
        } catch (_: Exception) { 0L }
    }

    /** Each news source can fail independently. */
    private fun httpGetSafe(urlStr: String, headers: Map<String, String> = emptyMap()): String {
        val conn = java.net.URL(urlStr).also { com.kakao.taxi.BriefControls.checkNetwork() }.openConnection() as HttpURLConnection
        conn.requestMethod  = "GET"
        conn.connectTimeout = 12000
        conn.readTimeout    = 12000
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw java.io.IOException("News request HTTP $code")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    // ── GEMINI SUMMARY ──────────────────────────────────────────────

    private suspend fun fetchGeminiSummary(
        weather: WeatherData,
        news: List<NewsArticle>
    ): NowBriefSummary = withContext(Dispatchers.IO) {
        try {
            val options = context.aiOptions()
            val time = LocalDateTime.now()
            val facts = weatherFacts(weather, time) + ("headlines" to news.take(5).map { it.title.take(400) })
            val prompt = """
                ${options.style.instruction}
                Write a Now Brief for the supplied date and hour. Return the following fields.
                Keep song titles and artist names unchanged. Use empty strings for missing facts.
                greeting (2-4 words), newsSummary (two top headlines), daySummary (overview),
                weatherSummary, weatherAdvice (one specific outfit suggestion for these conditions),
                highlightTitle (max 5 words), highlight (one practical sentence, prioritize forecast alerts),
                plan (follow the edition: morning priorities, afternoon plan or evening recap of known facts),
                tomorrow (one preparation tip only if tomorrow's forecast exists),
                goal (one focus, max 8 words), steps (two small actions separated by a period),
                quote (short inspirational thought), tips (array of three short practical tips),
                musicMood, musicTitle, musicArtist, musicReason (max 8 words). All except tips are strings.
                Input: ${Gson().toJson(facts)}
            """.trimIndent()
            val data = Gemini.answer(context, Gemini.Request.Summary, prompt, options) ?: throw LocalBrief()
            val tips = data.get("tips")?.takeIf { it.isJsonArray }?.asJsonArray
                ?.filter { it.isJsonPrimitive && it.asJsonPrimitive.isString }
                ?.take(3)?.map { it.asString.take(250) }.orEmpty()
            val outfit = data.line("weatherAdvice").takeIf { "weather" in facts }.orEmpty()
            NowBriefSummary(
                greeting = data.line("greeting").ifBlank { getContextualGreeting() },
                weatherSummary = data.line("weatherSummary"), weatherAdvice = outfit,
                daySummary = data.line("daySummary"), newsSummary = data.line("newsSummary"),
                quote = data.line("quote").ifBlank { getNextQuote() },
                tips = tips, tip = tips.firstOrNull().orEmpty(), musicMood = data.line("musicMood"),
                music = data.line("musicTitle").takeIf { it.isNotBlank() }?.let {
                    MusicRecommendation(it, data.line("musicArtist"), data.line("musicMood"), data.line("musicReason"))
                },
                focus = DailyFocus(data.line("goal"), data.line("steps")),
                generated = GeneratedBrief(
                    data.line("highlightTitle", 70), data.line("highlight", 240), data.line("plan"), outfit,
                    data.line("tomorrow").takeIf { "tomorrow" in facts }.orEmpty(), periodAt(time.hour,time.minute)
                )
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val fallbackMusic = when {
                hour < 6  -> MusicRecommendation("Clair de Lune", "Claude Debussy", "Peaceful · Calm", reason = "Perfect for late nights")
                hour < 12 -> MusicRecommendation("Here Comes the Sun", "The Beatles", "Uplifting · Morning", reason = "A sunny start to the day")
                hour < 17 -> MusicRecommendation("Lovely Day", "Bill Withers", "Happy · Bright", reason = "Keep your afternoon bright")
                hour < BriefArt.NIGHT_START -> MusicRecommendation("Golden Hour", "JVKE", "Warm · Evening", reason = "Wind down with warm vibes")
                else      -> MusicRecommendation("Night Owl", "Galimatias", "Mellow · Night", reason = "Ease into a restful night")
            }
            val choice = context.routinePrefs.getString("language", "English")
            if (choice == "Taglish" || choice == "Filipino") {
                val taglish = choice == "Taglish"
                val temperature = "${weather.temperature.toInt()}°C"
                val conditions = if (taglish) "Sa ${weather.cityName}, $temperature ang temperature ngayon."
                    else "Nasa $temperature ang temperatura sa ${weather.cityName}."
                val tip = if (weather.rainChance > 50) "Magdala ng payong bago lumabas."
                    else if (taglish) "Check mo ang hourly forecast bago umalis."
                    else "Tingnan ang taya ng panahon bago umalis."
                return@withContext NowBriefSummary(
                    greeting = if (taglish) "Hello, kumusta?" else "Kumusta ka?",
                    daySummary = "$conditions $tip", weatherSummary = conditions, weatherAdvice = tip,
                    newsSummary = (if (taglish) "Top stories ngayon: " else "Mga pangunahing balita: ") +
                        news.take(2).joinToString(" · ") { it.title },
                    tip = tip, music = fallbackMusic)
            }
            val weatherLine = "It's ${weather.temperature.toInt()}°C and ${weather.condition.lowercase()} in ${weather.cityName}."
            val adviceLine = when {
                weather.rainChance > 50 -> "Carry an umbrella — rain is likely today."
                weather.uvIndex >= 7    -> "Apply sunscreen before heading out."
                weather.temperature > 35 -> "Stay hydrated and avoid peak afternoon heat."
                weather.temperature < 15 -> "Layer up — it's chilly outside."
                else                    -> "Great conditions today — enjoy!"
            }
            val newsSummaryFallback = if (news.isNotEmpty())
                "Today's top story: ${news[0].title}." +
                if (news.size > 1) " Also: ${news[1].title.take(80)}." else ""
            else "Check the News tab for today's top stories."

            NowBriefSummary(
                greeting       = getContextualGreeting(),
                weatherSummary = weatherLine,
                weatherAdvice  = adviceLine,
                daySummary     = localSummary(weather, news, choice).daySummary,
                newsSummary    = newsSummaryFallback,
                quote          = getNextQuote(),
                tips           = listOf("Start your day with a glass of water.", "Take short breaks to recharge.", "Focus on one task at a time."),
                tip            = "Stay hydrated and take breaks.",
                musicMood      = "calm",
                music          = fallbackMusic
            )
        }
    }

    // ── HELPERS ─────────────────────────────────────────────────────

    private fun httpGet(urlStr: String, headers: Map<String, String> = emptyMap(), timeout: Int = 10000): String {
        val conn = URL(urlStr).also { com.kakao.taxi.BriefControls.checkNetwork() }.openConnection() as HttpURLConnection
        conn.requestMethod  = "GET"
        conn.connectTimeout = timeout
        conn.readTimeout    = timeout
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        return try { conn.inputStream.bufferedReader().use { it.readText() } } finally { conn.disconnect() }
    }

    private class LocalBrief : Exception()

    private fun wmoToCondition(code: Int): String = when (code) {
        0        -> "Clear Sky"
        1, 2     -> "Partly Cloudy"
        3        -> "Overcast"
        45, 48   -> "Foggy"
        51,53,55,56,57 -> "Drizzle"
        61,63,65,66,67 -> "Rainy"
        71,73,75,77,85,86 -> "Snowy"
        80,81,82 -> "Rain Showers"
        95       -> "Thunderstorm"
        96,99    -> "Heavy Storm"
        else     -> "Clear"
    }

    private fun formatTime(isoTime: String): String {
        return try {
            val sdf  = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.getDefault())
            val date = sdf.parse(isoTime) ?: return isoTime
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
        } catch (e: Exception) { isoTime }
    }

    /**
     * newsdata.io pubDate is always UTC, e.g. "2025-05-10 06:30:00".
     * Parse strictly as UTC and diff against System.currentTimeMillis() (absolute).
     */
    private fun formatNewsDate(raw: String): String {
        if (raw.isBlank()) return ""
        return try {
            val utc = TimeZone.getTimeZone("UTC")
            val date: Date = listOf(
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd HH:mm",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ssZ",
                "yyyy-MM-dd'T'HH:mm:ss",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "EEE, dd MMM yyyy HH:mm:ss Z"
            ).firstNotNullOfOrNull { fmt ->
                try { SimpleDateFormat(fmt, Locale.US).also { it.timeZone = utc }.parse(raw) }
                catch (_: Exception) { null }
            } ?: return raw.take(16)  // last resort: trim to readable length

            val diffMin = (System.currentTimeMillis() - date.time) / 60_000L
            when {
                diffMin < 1    -> "Just now"
                diffMin < 60   -> "${diffMin}m ago"
                diffMin < 1440 -> "${diffMin / 60}h ago"
                diffMin < 2880 -> "Yesterday"
                else           -> SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
            }
        } catch (e: Exception) { raw.take(16) }
    }
}
