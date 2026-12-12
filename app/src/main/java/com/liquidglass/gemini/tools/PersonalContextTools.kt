package com.liquidglass.gemini.tools

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Geocoder
import android.media.AudioManager
import android.media.ExifInterface
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.liquidglass.gemini.model.GeminiWidgetType
import com.liquidglass.gemini.model.OverlayPreferences
import com.liquidglass.gemini.model.OverlayRuntimeBus
import com.liquidglass.gemini.model.RichWidgetData
import com.liquidglass.gemini.photos.MatchedPhotoVisual
import com.liquidglass.gemini.photos.PhotoEmbeddingIndexStore
import com.liquidglass.gemini.photos.PhotoEmbeddingIndexer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Implements Gemini Live & Flash function-calling tools:
 *  - `cross_reference_screen_with_photos` & `search_user_photos` (personal gallery recall)
 *  - `render_rich_widget` (all 13 Liquid Glass widget templates)
 *  - `get_calendar_events` (real Android CalendarContract Instances query)
 *  - `get_live_weather` (live Open-Meteo Geocoding + Forecast lookup)
 *  - `manage_timer` (live interactive overlay countdown & system Clock intent)
 *  - `control_media` (real Android AudioManager media key & stream volume dispatch)
 *  - `get_device_status` (real battery, connectivity & volume telemetry)
 *  - `open_maps_or_link` (Android Maps geo: & HTTPS link launcher + Navigation widget)
 *  - `calculate_or_convert` (deterministic math & unit converter + Action Result widget)
 */
class PersonalContextTools(
    private val context: Context,
    private val onRenderRichWidget: (RichWidgetData) -> Unit,
    private val apiKeyProvider: () -> String = { OverlayPreferences(context).getApiKey() },
    private val liveScreenJpegProvider: () -> ByteArray? = { null },
    private val liveScreenContextProvider: () -> String? = {
        OverlayRuntimeBus.state.value.screenContextSummary.takeIf { it.isNotBlank() }
    },
    private val onMatchedVisuals: (List<MatchedPhotoVisual>) -> Unit = {}
) {

    private val photoIndexer by lazy { PhotoEmbeddingIndexer(context.applicationContext) }
    private val photoStore by lazy { PhotoEmbeddingIndexStore.getInstance(context.applicationContext) }
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    suspend fun executeTool(name: String, args: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        when (name) {
            TOOL_SEARCH_USER_PHOTOS -> executeSearchUserPhotos(args)
            TOOL_CROSS_REFERENCE_SCREEN_PHOTOS -> executeCrossReferenceScreenWithPhotos(args)
            TOOL_RENDER_RICH_WIDGET -> executeRenderRichWidget(args)
            TOOL_GET_CALENDAR_EVENTS -> executeGetCalendarEvents(args)
            TOOL_GET_LIVE_WEATHER -> executeGetLiveWeather(args)
            TOOL_MANAGE_TIMER -> executeManageTimer(args)
            TOOL_CONTROL_MEDIA -> executeControlMedia(args)
            TOOL_GET_DEVICE_STATUS -> executeGetDeviceStatus(args)
            TOOL_OPEN_MAPS_OR_LINK -> executeOpenMapsOrLink(args)
            TOOL_CALCULATE_OR_CONVERT -> executeCalculateOrConvert(args)
            else -> JSONObject().put("error", "Unknown tool: $name")
        }
    }

    private fun executeRenderRichWidget(args: JSONObject): JSONObject {
        val leftCode = args.optString("leftCode", "").take(10)
        val leftScore = args.optString("leftScore", "").take(18)
        val centerLabel = args.optString("centerLabel", "").take(24)
        val centerSubLabel = args.optString("centerSubLabel", "").take(64)
        val rightCode = args.optString("rightCode", "").take(10)
        val rightScore = args.optString("rightScore", "").take(18)

        val explicitType = GeminiWidgetType.fromWireName(args.optString("widgetType", ""))
        val resolvedType = explicitType
            ?: GeminiWidgetType.inferFromLegacyFields(leftCode, centerLabel, centerSubLabel)

        val sparklineJson = args.optJSONArray("sparkline")
        val sparklineList = if (sparklineJson != null) {
            buildList {
                for (i in 0 until sparklineJson.length().coerceAtMost(24)) {
                    val v = sparklineJson.optDouble(i, Double.NaN)
                    if (!v.isNaN() && v.isFinite()) add(v.toFloat())
                }
            }
        } else {
            emptyList()
        }

        val progress = if (args.has("progress") && !args.isNull("progress")) {
            args.optDouble("progress", Double.NaN).takeIf { !it.isNaN() }?.toFloat()?.coerceIn(0f, 1f)
        } else {
            null
        }
        val isPositive = if (args.has("isPositive") && !args.isNull("isPositive")) {
            args.optBoolean("isPositive")
        } else {
            null
        }

        val widget = RichWidgetData(
            leftCode = leftCode.ifBlank { resolvedType.name.take(3) },
            leftScore = leftScore.ifBlank { args.optString("primaryValue", "--").take(14) },
            centerLabel = centerLabel.ifBlank { args.optString("badge", "Live").take(20) },
            centerSubLabel = centerSubLabel.ifBlank { args.optString("subtitle", "").take(64) },
            rightCode = rightCode,
            rightScore = rightScore,
            type = resolvedType,
            title = args.optString("title", "").take(48),
            subtitle = args.optString("subtitle", "").take(80),
            badge = args.optString("badge", "").take(24),
            primaryValue = args.optString("primaryValue", "").take(24),
            secondaryValue = args.optString("secondaryValue", "").take(32),
            isPositive = isPositive,
            progress = progress,
            durationSeconds = args.optInt("durationSeconds", 0).coerceAtLeast(0),
            isActive = args.optBoolean("isActive", resolvedType == GeminiWidgetType.TIMER || resolvedType == GeminiWidgetType.MEDIA),
            sparkline = sparklineList,
            actionLabel = args.optString("actionLabel", "").take(16),
            actionUri = args.optString("actionUri", "").take(200)
        )
        onRenderRichWidget(widget)
        return JSONObject()
            .put("status", "rendered")
            .put("widgetType", widget.type.name)
            .put("title", widget.title.ifBlank { "${widget.leftCode} ${widget.leftScore} | ${widget.centerLabel} | ${widget.rightCode} ${widget.rightScore}" })
    }

    private fun executeGetCalendarEvents(args: JSONObject): JSONObject {
        val hasCalendarPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasCalendarPerm) {
            return JSONObject()
                .put("error", "READ_CALENDAR permission is not granted. Ask the user to grant Calendar permission in LiquidGlassGemini.")
                .put("events", JSONArray())
        }

        val hoursAhead = args.optInt("hours_ahead", 48).coerceIn(1, 336)
        val limit = args.optInt("limit", 5).coerceIn(1, 12)
        val renderWidget = args.optBoolean("render_widget", true)

        val nowMs = System.currentTimeMillis()
        val endMs = nowMs + TimeUnit.HOURS.toMillis(hoursAhead.toLong())
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, nowMs)
        ContentUris.appendId(builder, endMs)

        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.ALL_DAY
        )

        val events = JSONArray()
        var firstEventTitle = ""
        var firstBeginMs = 0L
        var firstEndMs = 0L
        var firstLocation = ""

        val timeFmt = SimpleDateFormat("EEE h:mm a", Locale.getDefault())
        val shortHourFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

        try {
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val titleCol = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val beginCol = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val endCol = cursor.getColumnIndex(CalendarContract.Instances.END)
                val locCol = cursor.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
                val allDayCol = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)

                while (cursor.moveToNext() && events.length() < limit) {
                    val title = if (titleCol >= 0) cursor.getString(titleCol).orEmpty().trim() else ""
                    val beginMs = if (beginCol >= 0) cursor.getLong(beginCol) else 0L
                    val eventEndMs = if (endCol >= 0) cursor.getLong(endCol) else beginMs
                    val location = if (locCol >= 0) cursor.getString(locCol).orEmpty().trim() else ""
                    val allDay = if (allDayCol >= 0) cursor.getInt(allDayCol) == 1 else false
                    if (title.isEmpty()) continue

                    if (firstEventTitle.isEmpty()) {
                        firstEventTitle = title
                        firstBeginMs = beginMs
                        firstEndMs = eventEndMs
                        firstLocation = location
                    }

                    val minsUntil = ((beginMs - nowMs) / 60_000L).coerceAtLeast(0L)
                    events.put(
                        JSONObject()
                            .put("title", title)
                            .put("startTime", timeFmt.format(Date(beginMs)))
                            .put("endTime", timeFmt.format(Date(eventEndMs)))
                            .put("minutesUntil", minsUntil)
                            .put("allDay", allDay)
                            .put("location", location)
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Calendar query failed", e)
            return JSONObject()
                .put("error", "Unable to read calendar: ${e.localizedMessage}")
                .put("events", JSONArray())
        }

        if (renderWidget && firstEventTitle.isNotEmpty()) {
            val minsUntil = ((firstBeginMs - nowMs) / 60_000L).coerceAtLeast(0L)
            val durMins = ((firstEndMs - firstBeginMs) / 60_000L).coerceAtLeast(15L)
            val badge = when {
                minsUntil <= 1 -> "Now"
                minsUntil < 60 -> "In ${minsUntil}m"
                else -> "In ${minsUntil / 60}h"
            }
            val startText = shortHourFmt.format(Date(firstBeginMs))
            val sub = if (firstLocation.isNotBlank()) {
                "${timeFmt.format(Date(firstBeginMs))} · $firstLocation"
            } else {
                "${timeFmt.format(Date(firstBeginMs))} · ${durMins}m"
            }
            onRenderRichWidget(
                RichWidgetData(
                    leftCode = "CAL",
                    leftScore = startText,
                    centerLabel = badge,
                    centerSubLabel = firstEventTitle,
                    rightCode = "DUR",
                    rightScore = "${durMins}m",
                    type = GeminiWidgetType.CALENDAR,
                    title = firstEventTitle,
                    subtitle = sub,
                    badge = badge,
                    primaryValue = startText,
                    actionLabel = "Calendar",
                    actionUri = "content://com.android.calendar/time/$firstBeginMs"
                )
            )
        }

        return JSONObject()
            .put("eventCount", events.length())
            .put("hoursAhead", hoursAhead)
            .put("events", events)
    }

    private fun executeGetLiveWeather(args: JSONObject): JSONObject {
        val location = args.optString("location", "").trim().ifBlank { "San Francisco" }
        val unitPref = args.optString("unit", "fahrenheit").lowercase(Locale.US)
        val useCelsius = unitPref.startsWith("c")
        val renderWidget = args.optBoolean("render_widget", true)

        return try {
            val encodedLoc = URLEncoder.encode(location, "UTF-8")
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=$encodedLoc&count=1&language=en&format=json"
            val geoJson = fetchJson(geoUrl)
                ?: return JSONObject().put("error", "Weather geocoding failed for $location")
            val place = geoJson.optJSONArray("results")?.optJSONObject(0)
                ?: return JSONObject().put("error", "Location not found: $location")

            val lat = place.optDouble("latitude")
            val lon = place.optDouble("longitude")
            val cityName = place.optString("name", location)
            val admin = place.optString("admin1", "")
            val country = place.optString("country_code", "")

            val tempUnitParam = if (useCelsius) "celsius" else "fahrenheit"
            val windUnitParam = if (useCelsius) "kmh" else "mph"
            val unitSymbol = if (useCelsius) "°C" else "°F"
            val windSymbol = if (useCelsius) "km/h" else "mph"

            val forecastUrl = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m" +
                "&daily=temperature_2m_max,temperature_2m_min,uv_index_max" +
                "&temperature_unit=$tempUnitParam&wind_speed_unit=$windUnitParam&timezone=auto&forecast_days=1"

            val weatherJson = fetchJson(forecastUrl)
                ?: return JSONObject().put("error", "Forecast unavailable for $cityName")
            val current = weatherJson.optJSONObject("current")
                ?: return JSONObject().put("error", "Missing current weather payload")
            val daily = weatherJson.optJSONObject("daily")

            val temp = current.optDouble("temperature_2m", 0.0).roundToInt()
            val feelsLike = current.optDouble("apparent_temperature", temp.toDouble()).roundToInt()
            val humidity = current.optInt("relative_humidity_2m", 0)
            val wind = current.optDouble("wind_speed_10m", 0.0).roundToInt()
            val wmoCode = current.optInt("weather_code", 0)
            val condition = describeWmoWeatherCode(wmoCode)

            val highTemp = daily?.optJSONArray("temperature_2m_max")?.optDouble(0, temp.toDouble())?.roundToInt() ?: temp
            val lowTemp = daily?.optJSONArray("temperature_2m_min")?.optDouble(0, temp.toDouble())?.roundToInt() ?: temp
            val uvMax = daily?.optJSONArray("uv_index_max")?.optDouble(0, 0.0)?.roundToInt() ?: 0

            val locationDisplay = listOf(cityName, admin.ifBlank { country })
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(", ")

            if (renderWidget) {
                onRenderRichWidget(
                    RichWidgetData(
                        leftCode = cityName.take(3).uppercase(Locale.US),
                        leftScore = "${temp}°",
                        centerLabel = condition,
                        centerSubLabel = "H ${highTemp}° · L ${lowTemp}° · Wind $wind $windSymbol",
                        rightCode = "UV",
                        rightScore = uvMax.toString(),
                        type = GeminiWidgetType.WEATHER,
                        title = cityName,
                        subtitle = "Feels ${feelsLike}° · Humidity ${humidity}% · Wind $wind $windSymbol",
                        badge = condition,
                        primaryValue = "${temp}$unitSymbol",
                        secondaryValue = "H ${highTemp}° · L ${lowTemp}°"
                    )
                )
            }

            JSONObject()
                .put("location", locationDisplay)
                .put("temperature", temp)
                .put("feelsLike", feelsLike)
                .put("unit", unitSymbol)
                .put("condition", condition)
                .put("high", highTemp)
                .put("low", lowTemp)
                .put("humidityPercent", humidity)
                .put("windSpeed", "$wind $windSymbol")
                .put("uvIndexMax", uvMax)
        } catch (e: Exception) {
            Log.w(TAG, "Live weather fetch failed", e)
            JSONObject().put("error", "Weather lookup failed: ${e.localizedMessage}")
        }
    }

    private fun executeManageTimer(args: JSONObject): JSONObject {
        val action = args.optString("action", "start").lowercase(Locale.US)
        val secondsArg = args.optInt("seconds", 300).coerceIn(5, 86_400)
        val label = args.optString("label", "Timer").trim().ifBlank { "Timer" }.take(32)
        val currentWidget = OverlayRuntimeBus.state.value.richWidget

        when (action) {
            "open_clock" -> {
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, secondsArg)
                    putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val launched = runCatching { context.startActivity(intent) }.isSuccess
                val formatted = formatDurationMmSs(secondsArg)
                onRenderRichWidget(
                    RichWidgetData(
                        leftCode = "TMR",
                        leftScore = formatted,
                        centerLabel = "Active",
                        centerSubLabel = label,
                        rightCode = "SET",
                        rightScore = formatted,
                        type = GeminiWidgetType.TIMER,
                        title = label,
                        badge = "Clock",
                        primaryValue = formatted,
                        secondaryValue = "$formatted total",
                        durationSeconds = secondsArg,
                        isActive = true,
                        progress = 1f
                    )
                )
                return JSONObject()
                    .put("status", if (launched) "clock_opened" else "overlay_timer_started")
                    .put("label", label)
                    .put("seconds", secondsArg)
            }

            "pause" -> {
                val existing = currentWidget?.takeIf { it.type == GeminiWidgetType.TIMER }
                val secs = existing?.durationSeconds?.takeIf { it > 0 } ?: secondsArg
                val formatted = formatDurationMmSs(secs)
                onRenderRichWidget(
                    (existing ?: RichWidgetData(type = GeminiWidgetType.TIMER, title = label)).copy(
                        type = GeminiWidgetType.TIMER,
                        leftCode = "TMR",
                        leftScore = formatted,
                        centerLabel = "Paused",
                        centerSubLabel = existing?.title?.ifBlank { label } ?: label,
                        badge = "Paused",
                        primaryValue = formatted,
                        durationSeconds = secs,
                        isActive = false
                    )
                )
                return JSONObject().put("status", "paused").put("remainingSeconds", secs)
            }

            "resume" -> {
                val existing = currentWidget?.takeIf { it.type == GeminiWidgetType.TIMER }
                val secs = existing?.durationSeconds?.takeIf { it > 0 } ?: secondsArg
                val formatted = formatDurationMmSs(secs)
                onRenderRichWidget(
                    (existing ?: RichWidgetData(type = GeminiWidgetType.TIMER, title = label)).copy(
                        type = GeminiWidgetType.TIMER,
                        leftCode = "TMR",
                        leftScore = formatted,
                        centerLabel = "Active",
                        centerSubLabel = existing?.title?.ifBlank { label } ?: label,
                        badge = "Running",
                        primaryValue = formatted,
                        durationSeconds = secs,
                        isActive = true
                    )
                )
                return JSONObject().put("status", "resumed").put("remainingSeconds", secs)
            }

            "add_minute" -> {
                val existing = currentWidget?.takeIf { it.type == GeminiWidgetType.TIMER }
                val secs = ((existing?.durationSeconds ?: 0) + 60).coerceAtLeast(60)
                val formatted = formatDurationMmSs(secs)
                onRenderRichWidget(
                    RichWidgetData(
                        leftCode = "TMR",
                        leftScore = formatted,
                        centerLabel = "Active",
                        centerSubLabel = existing?.title?.ifBlank { label } ?: label,
                        rightCode = "SET",
                        rightScore = formatted,
                        type = GeminiWidgetType.TIMER,
                        title = existing?.title?.ifBlank { label } ?: label,
                        badge = "Running",
                        primaryValue = formatted,
                        secondaryValue = "$formatted total",
                        durationSeconds = secs,
                        isActive = true,
                        progress = 1f
                    )
                )
                return JSONObject().put("status", "added_60s").put("remainingSeconds", secs)
            }

            "reset" -> {
                val resetFormatted = formatDurationMmSs(secondsArg)
                onRenderRichWidget(
                    RichWidgetData(
                        leftCode = "TMR",
                        leftScore = resetFormatted,
                        centerLabel = "Paused",
                        centerSubLabel = label,
                        rightCode = "SET",
                        rightScore = resetFormatted,
                        type = GeminiWidgetType.TIMER,
                        title = label,
                        badge = "Reset",
                        primaryValue = resetFormatted,
                        secondaryValue = "$resetFormatted total",
                        durationSeconds = secondsArg,
                        isActive = false,
                        progress = 1f
                    )
                )
                return JSONObject().put("status", "reset").put("seconds", secondsArg)
            }

            else -> {
                val formatted = formatDurationMmSs(secondsArg)
                onRenderRichWidget(
                    RichWidgetData(
                        leftCode = "TMR",
                        leftScore = formatted,
                        centerLabel = "Active",
                        centerSubLabel = label,
                        rightCode = "SET",
                        rightScore = formatted,
                        type = GeminiWidgetType.TIMER,
                        title = label,
                        badge = "Running",
                        primaryValue = formatted,
                        secondaryValue = "$formatted total",
                        durationSeconds = secondsArg,
                        isActive = true,
                        progress = 1f
                    )
                )
                return JSONObject()
                    .put("status", "started")
                    .put("label", label)
                    .put("durationFormatted", formatted)
                    .put("seconds", secondsArg)
            }
        }
    }

    private fun executeControlMedia(args: JSONObject): JSONObject {
        val action = args.optString("action", "play_pause").lowercase(Locale.US)
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return JSONObject().put("error", "AudioManager unavailable")

        var resultAction = action
        var isPlayingNow = audioManager.isMusicActive

        when (action) {
            "play", "pause", "play_pause" -> {
                val keyCode = when (action) {
                    "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
                    "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
                    else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                }
                dispatchMediaKey(audioManager, keyCode)
                isPlayingNow = when (action) {
                    "play" -> true
                    "pause" -> false
                    else -> !isPlayingNow
                }
            }
            "next", "skip" -> {
                dispatchMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_NEXT)
                isPlayingNow = true
            }
            "previous", "prev" -> {
                dispatchMediaKey(audioManager, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                isPlayingNow = true
            }
            "volume_up" -> {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
            }
            "volume_down" -> {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
            }
            "mute" -> {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0)
            }
            else -> {
                resultAction = "status"
            }
        }

        val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val volPct = ((currentVol * 100f) / maxVol).roundToInt()

        onRenderRichWidget(
            RichWidgetData(
                leftCode = "PLY",
                leftScore = "$volPct%",
                centerLabel = if (isPlayingNow) "Playing" else "Paused",
                centerSubLabel = "Media Control · Vol $volPct%",
                rightCode = "VOL",
                rightScore = "$volPct%",
                type = GeminiWidgetType.MEDIA,
                title = args.optString("track_title", "").ifBlank { "System Media" },
                subtitle = "Action: $resultAction · Volume $volPct%",
                badge = if (isPlayingNow) "Playing" else "Paused",
                isActive = isPlayingNow
            )
        )

        return JSONObject()
            .put("status", "executed")
            .put("action", resultAction)
            .put("isMusicActive", isPlayingNow)
            .put("mediaVolumePercent", volPct)
    }

    private fun executeGetDeviceStatus(args: JSONObject): JSONObject {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val batteryPct = if (level >= 0) ((level * 100f) / scale).roundToInt() else -1
        val statusInt = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = statusInt == BatteryManager.BATTERY_STATUS_CHARGING ||
            statusInt == BatteryManager.BATTERY_STATUS_FULL

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val mediaVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        val mediaMax = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 1
        val mediaPct = ((mediaVol * 100f) / mediaMax).roundToInt()
        val ringerLabel = when (audioManager?.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "Silent"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
            else -> "Normal"
        }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val networkLabel = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }

        val showWidget = args.optBoolean("render_widget", true)
        if (showWidget) {
            val batStr = if (batteryPct >= 0) "$batteryPct%" else "--"
            onRenderRichWidget(
                RichWidgetData(
                    leftCode = "DEV",
                    leftScore = batStr,
                    centerLabel = networkLabel,
                    centerSubLabel = "Vol $mediaPct% · Ringer $ringerLabel",
                    rightCode = "VOL",
                    rightScore = "$mediaPct%",
                    type = GeminiWidgetType.ACTION_RESULT,
                    title = "Battery $batStr ${if (isCharging) "(Charging)" else ""}".trim(),
                    subtitle = "$networkLabel · Media $mediaPct% · $ringerLabel",
                    badge = networkLabel,
                    primaryValue = batStr
                )
            )
        }

        return JSONObject()
            .put("batteryPercent", batteryPct)
            .put("isCharging", isCharging)
            .put("network", networkLabel)
            .put("mediaVolumePercent", mediaPct)
            .put("ringerMode", ringerLabel)
            .put("deviceModel", "${Build.MANUFACTURER} ${Build.MODEL}")
    }

    private fun executeOpenMapsOrLink(args: JSONObject): JSONObject {
        val rawUrl = args.optString("url", "").trim()
        val query = args.optString("query", "").trim()
        val label = args.optString("label", query.ifBlank { "Open" }).take(24)
        val launchNow = args.optBoolean("launch_now", false)

        val targetUri = when {
            rawUrl.startsWith("https://") || rawUrl.startsWith("http://") || rawUrl.startsWith("geo:") -> rawUrl
            query.isNotEmpty() -> "geo:0,0?q=${URLEncoder.encode(query, "UTF-8")}"
            else -> return JSONObject().put("error", "Provide a destination query or https URL.")
        }

        val isNav = targetUri.startsWith("geo:") || query.isNotEmpty()
        onRenderRichWidget(
            RichWidgetData(
                leftCode = if (isNav) "NAV" else "WEB",
                leftScore = if (isNav) "Maps" else "Link",
                centerLabel = "Ready",
                centerSubLabel = query.ifBlank { targetUri }.take(44),
                rightCode = "GO",
                rightScore = "Tap",
                type = if (isNav) GeminiWidgetType.NAVIGATION else GeminiWidgetType.ACTION_RESULT,
                title = query.ifBlank { label },
                subtitle = if (isNav) "Tap Go to launch Android Maps" else targetUri,
                badge = if (isNav) "Maps" else "Link",
                primaryValue = if (isNav) "Maps" else "Open",
                secondaryValue = "",
                actionLabel = if (isNav) "Go" else "Open",
                actionUri = targetUri
            )
        )

        var launched = false
        if (launchNow) {
            launched = runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUri)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }

        return JSONObject()
            .put("status", if (launched) "launched" else "ready")
            .put("uri", targetUri)
            .put("label", label)
    }

    private fun executeCalculateOrConvert(args: JSONObject): JSONObject {
        val expression = args.optString("expression", "").trim()
        val value = args.optDouble("value", Double.NaN)
        val fromUnit = args.optString("from_unit", "").trim()
        val toUnit = args.optString("to_unit", "").trim()

        if (fromUnit.isNotEmpty() && toUnit.isNotEmpty() && !value.isNaN()) {
            val converted = convertUnits(value, fromUnit, toUnit)
                ?: return JSONObject().put("error", "Unsupported unit conversion: $fromUnit -> $toUnit")
            val formattedIn = formatNumberClean(value)
            val formattedOut = formatNumberClean(converted)
            onRenderRichWidget(
                RichWidgetData(
                    leftCode = fromUnit.uppercase(Locale.US).take(6),
                    leftScore = formattedIn,
                    centerLabel = "Convert",
                    centerSubLabel = "$formattedIn $fromUnit = $formattedOut $toUnit",
                    rightCode = toUnit.uppercase(Locale.US).take(6),
                    rightScore = formattedOut,
                    type = GeminiWidgetType.ACTION_RESULT,
                    title = "$formattedOut $toUnit",
                    subtitle = "$formattedIn $fromUnit converted to $toUnit",
                    badge = "Unit",
                    primaryValue = "$formattedOut $toUnit"
                )
            )
            return JSONObject()
                .put("input", "$formattedIn $fromUnit")
                .put("result", converted)
                .put("formattedResult", "$formattedOut $toUnit")
        }

        if (expression.isNotEmpty()) {
            val evaluated = evaluateMathExpression(expression)
                ?: return JSONObject().put("error", "Unable to evaluate expression: $expression")
            val formatted = formatNumberClean(evaluated)
            onRenderRichWidget(
                RichWidgetData(
                    leftCode = "CALC",
                    leftScore = formatted,
                    centerLabel = "Result",
                    centerSubLabel = expression.take(40),
                    rightCode = "=",
                    rightScore = formatted,
                    type = GeminiWidgetType.ACTION_RESULT,
                    title = formatted,
                    subtitle = "$expression = $formatted",
                    badge = "Math",
                    primaryValue = formatted
                )
            )
            return JSONObject()
                .put("expression", expression)
                .put("result", evaluated)
                .put("formattedResult", formatted)
        }

        return JSONObject().put("error", "Provide either an arithmetic expression or value + from_unit + to_unit.")
    }

    private fun dispatchMediaKey(audioManager: AudioManager, keyCode: Int) {
        val now = android.os.SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }

    private fun fetchJson(url: String): JSONObject? {
        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val raw = resp.body?.string().orEmpty()
            if (raw.isBlank()) return null
            return JSONObject(raw)
        }
    }

    private suspend fun executeCrossReferenceScreenWithPhotos(args: JSONObject): JSONObject {
        val focusQuery = args.optString("focus_query", "").trim()
        val limit = args.optInt("limit", 4).coerceIn(1, 8)
        val attachVisuals = args.optBoolean("attach_visuals", true)

        val apiKey = apiKeyProvider().trim()
        if (photoStore.getAllRecords().isEmpty()) {
            val hasMediaAccess = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_IMAGES
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMediaAccess) {
                photoIndexer.indexFromMediaStore(apiKey = apiKey, maxPhotos = 12, daysBack = 365)
            }
        }

        val recordsCount = photoStore.getAllRecords().size
        if (recordsCount == 0) {
            return JSONObject()
                .put("matchedCount", 0)
                .put("indexedPhotoCount", 0)
                .put("note", "No personal photos are indexed yet. Ask the user to tap Index Gallery or Pick Photos in LiquidGlassGemini.")
                .put("matches", JSONArray())
        }

        val crossRef = photoIndexer.crossReferenceWithScreen(
            apiKey = apiKey,
            focusQuery = focusQuery,
            screenJpeg = liveScreenJpegProvider(),
            screenContextSummary = liveScreenContextProvider(),
            topK = limit,
            includeVisualThumbnails = attachVisuals
        )

        if (crossRef.matchedVisuals.isNotEmpty()) {
            onMatchedVisuals(crossRef.matchedVisuals)
        }

        val matchesArray = JSONArray()
        for (match in crossRef.matches) {
            val r = match.record
            val item = JSONObject()
                .put("displayName", r.displayName)
                .put("album", r.album)
                .put("dateTaken", r.formattedDate)
                .put("similarityScore", (match.score * 100f).toInt() / 100.0)
                .put("semanticScore", (match.semanticScore * 100f).toInt() / 100.0)
                .put("visualFrameScore", (match.visualScore * 100f).toInt() / 100.0)
                .put("matchReason", match.matchReason)
            if (r.locationLabel.isNotEmpty()) item.put("location", r.locationLabel)
            if (r.cameraModel.isNotEmpty()) item.put("camera", r.cameraModel)
            if (r.visualDescription.isNotEmpty()) item.put("visualSummary", r.visualDescription)
            matchesArray.put(item)
        }

        crossRef.matches.firstOrNull()?.let { top ->
            onRenderRichWidget(
                RichWidgetData(
                    leftCode = "IMG",
                    leftScore = crossRef.matches.size.toString(),
                    centerLabel = top.record.locationLabel.ifBlank { top.record.album }.ifBlank { "Photos" },
                    centerSubLabel = "${top.record.formattedDate} · ${top.record.displayName}",
                    rightCode = "SIM",
                    rightScore = "${(top.score * 100f).roundToInt()}%",
                    type = GeminiWidgetType.PHOTO_RECALL,
                    title = top.record.locationLabel.ifBlank { top.record.displayName },
                    subtitle = "${crossRef.matches.size} matched · ${top.record.formattedDate}",
                    badge = "${(top.score * 100f).roundToInt()}% Match"
                )
            )
        }

        return JSONObject()
            .put("matchedCount", crossRef.matches.size)
            .put("indexedPhotoCount", recordsCount)
            .put("embeddingModel", crossRef.queryModelUsed)
            .put("attachedVisualThumbnails", crossRef.matchedVisuals.size)
            .put("matches", matchesArray)
    }

    private suspend fun executeSearchUserPhotos(args: JSONObject): JSONObject {
        val query = args.optString("query", "").trim()
        val daysBack = args.optInt("days_back", 180).coerceIn(1, 3650)
        val limit = args.optInt("limit", 12).coerceIn(1, 30)
        val includeVisuals = args.optBoolean("include_visuals", false)

        val apiKey = apiKeyProvider().trim()
        val results = JSONArray()
        val seenNamesAndDates = HashSet<String>()

        val indexedRecords = photoStore.getAllRecords()
        if (indexedRecords.isNotEmpty()) {
            val embResult = photoIndexer.crossReferenceWithScreen(
                apiKey = apiKey,
                focusQuery = query,
                screenJpeg = if (includeVisuals) liveScreenJpegProvider() else null,
                screenContextSummary = null,
                topK = limit.coerceAtMost(8),
                includeVisualThumbnails = includeVisuals
            )
            if (embResult.matchedVisuals.isNotEmpty()) {
                onMatchedVisuals(embResult.matchedVisuals)
            }
            for (match in embResult.matches) {
                val r = match.record
                val dedupKey = "${r.displayName}|${r.formattedDate}"
                if (!seenNamesAndDates.add(dedupKey)) continue
                val entry = JSONObject()
                    .put("displayName", r.displayName)
                    .put("album", r.album)
                    .put("dateTaken", r.formattedDate)
                    .put("timestampMs", r.dateTakenMs)
                    .put("similarityScore", (match.score * 100f).toInt() / 100.0)
                    .put("source", "photo_embedding_index")
                if (r.latitude != null && r.longitude != null) {
                    entry.put("latitude", r.latitude)
                    entry.put("longitude", r.longitude)
                }
                if (r.locationLabel.isNotEmpty()) entry.put("location", r.locationLabel)
                if (r.cameraModel.isNotEmpty()) entry.put("camera", r.cameraModel)
                if (r.visualDescription.isNotEmpty()) entry.put("visualSummary", r.visualDescription)
                results.put(entry)
            }
        }

        val hasPhotosPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_IMAGES
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPhotosPermission) {
            return if (results.length() > 0) {
                JSONObject()
                    .put("matchedCount", results.length())
                    .put("indexedPhotoCount", indexedRecords.size)
                    .put("photos", results)
            } else {
                JSONObject()
                    .put("error", "READ_MEDIA_IMAGES permission is not granted and no matching indexed photos were found. Ask the user to enable Photos access or pick photos in LiquidGlassGemini.")
                    .put("photos", JSONArray())
            }
        }

        val hasMediaLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_MEDIA_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val lowerQuery = query.lowercase(Locale.US)
        val cutoffMillis = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(daysBack.toLong())
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED
        )

        val selection = "${MediaStore.Images.Media.DATE_TAKEN} >= ? OR ${MediaStore.Images.Media.DATE_ADDED} >= ?"
        val selectionArgs = arrayOf(cutoffMillis.toString(), (cutoffMillis / 1000L).toString())
        val sortOrder = "${MediaStore.Images.Media.DATE_TAKEN} DESC, ${MediaStore.Images.Media.DATE_ADDED} DESC"

        val dateFormatter = SimpleDateFormat("EEE, MMM d yyyy HH:mm", Locale.US)
        var scannedCount = 0

        try {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val dateTakenCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)

                while (cursor.moveToNext() && results.length() < limit && scannedCount < 120) {
                    scannedCount++
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol).orEmpty()
                    val bucket = cursor.getString(bucketCol).orEmpty()
                    val rawDateTaken = cursor.getLong(dateTakenCol)
                    val dateAddedSec = cursor.getLong(dateAddedCol)
                    val timestampMs = if (rawDateTaken > 0L) rawDateTaken else dateAddedSec * 1000L
                    val formattedDate = dateFormatter.format(Date(timestampMs))

                    val dedupKey = "$displayName|$formattedDate"
                    if (dedupKey in seenNamesAndDates) continue

                    var contentUri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    if (hasMediaLocation) {
                        contentUri = MediaStore.setRequireOriginal(contentUri)
                    }

                    val exifMeta = readExifMetadata(contentUri)
                    val searchableBlob = buildString {
                        append(displayName).append(' ')
                        append(bucket).append(' ')
                        append(formattedDate).append(' ')
                        append(exifMeta.locationLabel).append(' ')
                        append(exifMeta.cameraModel)
                    }.lowercase(Locale.US)

                    if (lowerQuery.isEmpty() || searchableBlob.contains(lowerQuery)) {
                        seenNamesAndDates.add(dedupKey)
                        val entry = JSONObject()
                            .put("displayName", displayName)
                            .put("album", bucket)
                            .put("dateTaken", formattedDate)
                            .put("timestampMs", timestampMs)
                            .put("source", "mediastore_exif")

                        if (exifMeta.latitude != null && exifMeta.longitude != null) {
                            entry.put("latitude", exifMeta.latitude)
                            entry.put("longitude", exifMeta.longitude)
                        }
                        if (exifMeta.locationLabel.isNotEmpty()) {
                            entry.put("location", exifMeta.locationLabel)
                        }
                        if (exifMeta.cameraModel.isNotEmpty()) {
                            entry.put("camera", exifMeta.cameraModel)
                        }
                        results.put(entry)
                    }
                }
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Photo query security exception", se)
            if (results.length() == 0) {
                return JSONObject().put("error", "Permission denied while querying photos.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed querying MediaStore photos", e)
            if (results.length() == 0) {
                return JSONObject().put("error", "Photo query failed: ${e.localizedMessage}")
            }
        }

        return JSONObject()
            .put("matchedCount", results.length())
            .put("scannedCount", scannedCount)
            .put("indexedPhotoCount", indexedRecords.size)
            .put("hasExifLocationAccess", hasMediaLocation)
            .put("photos", results)
    }

    private data class PhotoExifMeta(
        val latitude: Double? = null,
        val longitude: Double? = null,
        val locationLabel: String = "",
        val cameraModel: String = ""
    )

    private fun readExifMetadata(uri: Uri): PhotoExifMeta {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val latLong = FloatArray(2)
                val hasCoords = exif.getLatLong(latLong)
                val lat = if (hasCoords) latLong[0].toDouble() else null
                val lon = if (hasCoords) latLong[1].toDouble() else null
                val camera = listOfNotNull(
                    exif.getAttribute(ExifInterface.TAG_MAKE)?.trim(),
                    exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()
                ).filter { it.isNotEmpty() }.joinToString(" ")

                val locationLabel = if (lat != null && lon != null) {
                    resolveCompactLocation(lat, lon)
                } else {
                    ""
                }

                PhotoExifMeta(
                    latitude = lat,
                    longitude = lon,
                    locationLabel = locationLabel,
                    cameraModel = camera
                )
            } ?: PhotoExifMeta()
        } catch (_: Exception) {
            PhotoExifMeta()
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveCompactLocation(lat: Double, lon: Double): String {
        val coordFallback = String.format(Locale.US, "%.4f, %.4f", lat, lon)
        if (!Geocoder.isPresent()) return coordFallback
        return try {
            val geocoder = Geocoder(context, Locale.getDefault())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                var resolved = coordFallback
                val latch = java.util.concurrent.CountDownLatch(1)
                geocoder.getFromLocation(lat, lon, 1) { addresses ->
                    val addr = addresses.firstOrNull()
                    if (addr != null) {
                        val parts = listOfNotNull(addr.locality, addr.adminArea, addr.countryName)
                            .filter { it.isNotBlank() }
                        if (parts.isNotEmpty()) {
                            resolved = parts.joinToString(", ")
                        }
                    }
                    latch.countDown()
                }
                latch.await(350, TimeUnit.MILLISECONDS)
                resolved
            } else {
                val addr = geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
                val parts = listOfNotNull(addr?.locality, addr?.adminArea, addr?.countryName)
                    .filter { it.isNotBlank() }
                if (parts.isNotEmpty()) parts.joinToString(", ") else coordFallback
            }
        } catch (_: Exception) {
            coordFallback
        }
    }

    companion object {
        private const val TAG = "PersonalContextTools"
        const val TOOL_SEARCH_USER_PHOTOS = "search_user_photos"
        const val TOOL_CROSS_REFERENCE_SCREEN_PHOTOS = "cross_reference_screen_with_photos"
        const val TOOL_RENDER_RICH_WIDGET = "render_rich_widget"
        const val TOOL_GET_CALENDAR_EVENTS = "get_calendar_events"
        const val TOOL_GET_LIVE_WEATHER = "get_live_weather"
        const val TOOL_MANAGE_TIMER = "manage_timer"
        const val TOOL_CONTROL_MEDIA = "control_media"
        const val TOOL_GET_DEVICE_STATUS = "get_device_status"
        const val TOOL_OPEN_MAPS_OR_LINK = "open_maps_or_link"
        const val TOOL_CALCULATE_OR_CONVERT = "calculate_or_convert"

        val ALL_TOOL_NAMES: List<String> = listOf(
            TOOL_CROSS_REFERENCE_SCREEN_PHOTOS,
            TOOL_SEARCH_USER_PHOTOS,
            TOOL_RENDER_RICH_WIDGET,
            TOOL_GET_CALENDAR_EVENTS,
            TOOL_GET_LIVE_WEATHER,
            TOOL_MANAGE_TIMER,
            TOOL_CONTROL_MEDIA,
            TOOL_GET_DEVICE_STATUS,
            TOOL_OPEN_MAPS_OR_LINK,
            TOOL_CALCULATE_OR_CONVERT
        )

        fun formatDurationMmSs(totalSeconds: Int): String {
            val safe = totalSeconds.coerceAtLeast(0)
            val hours = safe / 3600
            val mins = (safe % 3600) / 60
            val secs = safe % 60
            return if (hours > 0) {
                String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
            } else {
                String.format(Locale.US, "%02d:%02d", mins, secs)
            }
        }

        fun describeWmoWeatherCode(code: Int): String = when (code) {
            0 -> "Clear"
            1, 2 -> "Partly Sunny"
            3 -> "Overcast"
            45, 48 -> "Foggy"
            51, 53, 55, 56, 57 -> "Drizzle"
            61, 63, 65, 66, 67, 80, 81, 82 -> "Rain"
            71, 73, 75, 77, 85, 86 -> "Snow"
            95, 96, 99 -> "Thunderstorm"
            else -> "Cloudy"
        }

        fun formatNumberClean(value: Double): String {
            val rounded = (value * 100.0).roundToInt() / 100.0
            return if (rounded % 1.0 == 0.0) {
                rounded.toLong().toString()
            } else {
                String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
            }
        }

        fun convertUnits(value: Double, fromRaw: String, toRaw: String): Double? {
            fun norm(u: String): String = when (u.trim().lowercase(Locale.US)) {
                "c", "celsius", "°c" -> "c"
                "f", "fahrenheit", "°f" -> "f"
                "km", "kilometer", "kilometers" -> "km"
                "mi", "mile", "miles" -> "mi"
                "m", "meter", "meters" -> "m"
                "ft", "foot", "feet" -> "ft"
                "cm", "centimeter", "centimeters" -> "cm"
                "in", "inch", "inches" -> "in"
                "kg", "kilogram", "kilograms" -> "kg"
                "lb", "lbs", "pound", "pounds" -> "lb"
                "g", "gram", "grams" -> "g"
                "oz", "ounce", "ounces" -> "oz"
                "l", "liter", "liters" -> "l"
                "gal", "gallon", "gallons" -> "gal"
                "mph" -> "mph"
                "kmh", "km/h", "kph" -> "kmh"
                else -> u.trim().lowercase(Locale.US)
            }
            val from = norm(fromRaw)
            val to = norm(toRaw)
            if (from == to) return value
            return when (from to to) {
                "c" to "f" -> value * 9.0 / 5.0 + 32.0
                "f" to "c" -> (value - 32.0) * 5.0 / 9.0
                "km" to "mi" -> value * 0.621371
                "mi" to "km" -> value / 0.621371
                "m" to "ft" -> value * 3.28084
                "ft" to "m" -> value / 3.28084
                "cm" to "in" -> value / 2.54
                "in" to "cm" -> value * 2.54
                "kg" to "lb" -> value * 2.20462
                "lb" to "kg" -> value / 2.20462
                "g" to "oz" -> value / 28.3495
                "oz" to "g" -> value * 28.3495
                "l" to "gal" -> value * 0.264172
                "gal" to "l" -> value / 0.264172
                "mph" to "kmh" -> value * 1.60934
                "kmh" to "mph" -> value / 1.60934
                else -> null
            }
        }

        fun evaluateMathExpression(expr: String): Double? {
            val cleaned = expr.replace(",", "").replace("×", "*").replace("÷", "/").trim()
            if (cleaned.isEmpty()) return null
            return try {
                object {
                    var idx = 0
                    fun ws() { while (idx < cleaned.length && cleaned[idx].isWhitespace()) idx++ }
                    fun expr(): Double? {
                        var left = term() ?: return null
                        while (true) {
                            ws()
                            if (idx >= cleaned.length) break
                            val op = cleaned[idx]
                            if (op != '+' && op != '-') break
                            idx++
                            val right = term() ?: return null
                            left = if (op == '+') left + right else left - right
                        }
                        return left
                    }
                    fun term(): Double? {
                        var left = power() ?: return null
                        while (true) {
                            ws()
                            if (idx >= cleaned.length) break
                            val op = cleaned[idx]
                            if (op != '*' && op != '/' && op != '%') break
                            idx++
                            val right = power() ?: return null
                            left = when (op) {
                                '*' -> left * right
                                '/' -> if (right == 0.0) return null else left / right
                                else -> if (right == 0.0) return null else left % right
                            }
                        }
                        return left
                    }
                    fun power(): Double? {
                        val b = factor() ?: return null
                        ws()
                        return if (idx < cleaned.length && cleaned[idx] == '^') {
                            idx++
                            val e = power() ?: return null
                            b.pow(e)
                        } else b
                    }
                    fun factor(): Double? {
                        ws()
                        if (idx >= cleaned.length) return null
                        val c = cleaned[idx]
                        if (c == '+') { idx++; return factor() }
                        if (c == '-') { idx++; return factor()?.let { -it } }
                        if (c == '(') {
                            idx++
                            val inside = expr() ?: return null
                            ws()
                            if (idx >= cleaned.length || cleaned[idx] != ')') return null
                            idx++
                            return inside
                        }
                        val s = idx
                        while (idx < cleaned.length && (cleaned[idx].isDigit() || cleaned[idx] == '.')) idx++
                        if (s == idx) return null
                        return cleaned.substring(s, idx).toDoubleOrNull()
                    }
                    fun solve(): Double? {
                        val out = expr() ?: return null
                        ws()
                        return if (idx == cleaned.length && out.isFinite()) out else null
                    }
                }.solve()
            } catch (_: Exception) {
                null
            }
        }

        fun buildToolDeclarationsJson(): JSONArray {
            val searchPhotosDecl = JSONObject()
                .put("name", TOOL_SEARCH_USER_PHOTOS)
                .put("description", "Searches the user's indexed personal photo embeddings and Android MediaStore/EXIF GPS metadata to answer recall questions.")
                .put(
                    "parameters",
                    JSONObject().put("type", "OBJECT").put(
                        "properties",
                        JSONObject()
                            .put("query", JSONObject().put("type", "STRING").put("description", "Semantic description, object, event, filename, album, date, or GPS city."))
                            .put("days_back", JSONObject().put("type", "INTEGER").put("description", "How many days back from today to search (default 180)."))
                            .put("limit", JSONObject().put("type", "INTEGER").put("description", "Maximum matching records to return (default 12)."))
                            .put("include_visuals", JSONObject().put("type", "BOOLEAN").put("description", "True to attach matched photo thumbnails."))
                    )
                )

            val crossRefDecl = JSONObject()
                .put("name", TOOL_CROSS_REFERENCE_SCREEN_PHOTOS)
                .put("description", "Visually cross-references the user's live screen screenshot and UI hierarchy against indexed local gallery photo embeddings.")
                .put(
                    "parameters",
                    JSONObject().put("type", "OBJECT").put(
                        "properties",
                        JSONObject()
                            .put("focus_query", JSONObject().put("type", "STRING").put("description", "Optional item, landmark, person, or subject on screen."))
                            .put("limit", JSONObject().put("type", "INTEGER").put("description", "Number of top similar photos to retrieve (default 4)."))
                            .put("attach_visuals", JSONObject().put("type", "BOOLEAN").put("description", "Stream top matched gallery photo JPEGs (default true)."))
                    )
                )

            val renderWidgetDecl = JSONObject()
                .put("name", TOOL_RENDER_RICH_WIDGET)
                .put("description", "Renders any specialized Gemini Liquid Glass widget inside the overlay card: SPORTS, WEATHER, FLIGHT, CALENDAR, TIMER, MEDIA, STOCK, NAVIGATION, PHOTO_RECALL, SMART_HOME, TRANSLATION, ACTION_RESULT, or GENERIC_DUAL.")
                .put(
                    "parameters",
                    JSONObject().put("type", "OBJECT").put(
                        "properties",
                        JSONObject()
                            .put("widgetType", JSONObject().put("type", "STRING").put("description", "One of: SPORTS, WEATHER, FLIGHT, CALENDAR, TIMER, MEDIA, STOCK, NAVIGATION, PHOTO_RECALL, SMART_HOME, TRANSLATION, ACTION_RESULT, GENERIC_DUAL."))
                            .put("title", JSONObject().put("type", "STRING").put("description", "Main widget headline (city, track, event title, stock name, destination, or translated text)."))
                            .put("subtitle", JSONObject().put("type", "STRING").put("description", "Secondary descriptor line."))
                            .put("badge", JSONObject().put("type", "STRING").put("description", "Short status badge (+2.84%, On Time, Running, In 15m)."))
                            .put("primaryValue", JSONObject().put("type", "STRING").put("description", "Primary formatted metric (71°F, $198.40, 04:22, 14 min)."))
                            .put("secondaryValue", JSONObject().put("type", "STRING").put("description", "Secondary metric (H 74° · L 61°, +$5.48, 4.2 mi)."))
                            .put("leftCode", JSONObject().put("type", "STRING").put("description", "Short left code (LAC, SFO, GOOG, EN)."))
                            .put("leftScore", JSONObject().put("type", "STRING").put("description", "Left value/score (34, 08:45, 71°)."))
                            .put("centerLabel", JSONObject().put("type", "STRING").put("description", "Center status badge."))
                            .put("centerSubLabel", JSONObject().put("type", "STRING").put("description", "Center detail subtitle."))
                            .put("rightCode", JSONObject().put("type", "STRING").put("description", "Short right code (DAL, HND, JA)."))
                            .put("rightScore", JSONObject().put("type", "STRING").put("description", "Right value/score (17, 13:10)."))
                            .put("isPositive", JSONObject().put("type", "BOOLEAN").put("description", "Trend sign for STOCK widget."))
                            .put("progress", JSONObject().put("type", "NUMBER").put("description", "0.0..1.0 completion fraction for FLIGHT or TIMER."))
                            .put("durationSeconds", JSONObject().put("type", "INTEGER").put("description", "Remaining countdown seconds for TIMER."))
                            .put("isActive", JSONObject().put("type", "BOOLEAN").put("description", "Active/playing/on state for TIMER, MEDIA, or SMART_HOME."))
                            .put("sparkline", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "NUMBER")).put("description", "Array of recent prices for STOCK sparkline."))
                            .put("actionLabel", JSONObject().put("type", "STRING").put("description", "Button label for CALENDAR/NAVIGATION/ACTION_RESULT."))
                            .put("actionUri", JSONObject().put("type", "STRING").put("description", "Launchable geo:, https:, or content:// URI."))
                    ).put("required", JSONArray().put("widgetType"))
                )

            val calendarDecl = JSONObject()
                .put("name", TOOL_GET_CALENDAR_EVENTS)
                .put("description", "Queries upcoming calendar events from Android CalendarContract and optionally displays the next event in a CALENDAR widget.")
                .put(
                    "parameters",
                    JSONObject().put("type", "OBJECT").put(
                        "properties",
                        JSONObject()
                            .put("hours_ahead", JSONObject().put("type", "INTEGER").put("description", "Window in hours from now (default 48)."))
                            .put("limit", JSONObject().put("type", "INTEGER").put("description", "Max events to return (default 5)."))
                            .put("render_widget", JSONObject().put("type", "BOOLEAN").put("description", "Show next event in the CALENDAR glass widget (default true)."))
                    )
                )

            val weatherDecl = JSONObject()
                .put("name", TOOL_GET_LIVE_WEATHER)
                .put("description", "Fetches real-time live weather conditions, temperature, high/low, humidity, wind, and UV index for any city via Open-Meteo and renders a WEATHER widget.")
                .put(
                    "parameters",
                    JSONObject().put("type", "OBJECT").put(
                        "properties",
                        JSONObject()
                            .put("location", JSONObject().put("type", "STRING").put("description", "City or place name (e.g. San Francisco, Tokyo, London)."))
                            .put("unit", JSONObject().put("type", "STRING").put("description", "fahrenheit or celsius (default fahrenheit)."))
                            .put("render_widget", JSONObject().put("type", "BOOLEAN").put("description", "Show live WEATHER widget (default true)."))
                    ).put("required", JSONArray().put("location"))
                )

            val timerDecl = JSONObject()
                .put("name", TOOL_MANAGE_TIMER)
                .put("description", "Starts, pauses, resumes, adds 1 minute, resets, or opens the system Clock app for a live countdown TIMER widget.")
                .put(
                    "parameters",
                    JSONObject().put("type", "OBJECT").put(
                        "properties",
                        JSONObject()
                            .put("action", JSONObject().put("type", "STRING").put("description", "start, pause, resume, add_minute, reset, or open_clock."))
                            .put("seconds", JSONObject().put("type", "INTEGER").put("description", "Timer length in seconds (default 300)."))
                            .put("label", JSONObject().put("type", "STRING").put("description", "Short descriptive timer label."))
                    ).put("required", JSONArray().put("action"))
                )

            val mediaDecl = JSONObject()
                .put("name", TOOL_CONTROL_MEDIA)
                .put("description", "Controls real Android media playback (play_pause, play, pause, next, previous) and media volume (volume_up, volume_down, mute) and renders a MEDIA widget.")
                .put(
                    "parameters",
                    JSONObject().put("type", "OBJECT").put(
                        "properties",
                        JSONObject()
                            .put("action", JSONObject().put("type", "STRING").put("description", "play_pause, play, pause, next, previous, volume_up, volume_down, mute, or status."))
                            .put("track_title", JSONObject().put("type", "STRING").put("description", "Optional visible track title from screen context."))
                    ).put("required", JSONArray().put("action"))
                )

            val deviceStatusDecl = JSONObject()
                .put("name", TOOL_GET_DEVICE_STATUS)
                .put("description", "Reads real device telemetry including battery percentage, charging status, active network type, media volume, and ringer mode.")
                .put(
                    "parameters",
                    JSONObject().put("type", "OBJECT").put(
                        "properties",
                        JSONObject()
                            .put("render_widget", JSONObject().put("type", "BOOLEAN").put("description", "Show summary in ACTION_RESULT widget (default true)."))
                    )
                )

            val mapsOrLinkDecl = JSONObject()
                .put("name", TOOL_OPEN_MAPS_OR_LINK)
                .put("description", "Prepares or launches Android Maps directions (`geo:`) or a safe `https://` web link and displays an interactive NAVIGATION or ACTION_RESULT widget.")
                .put(
                    "parameters",
                    JSONObject().put("type", "OBJECT").put(
                        "properties",
                        JSONObject()
                            .put("query", JSONObject().put("type", "STRING").put("description", "Place, address, or landmark name for Maps."))
                            .put("url", JSONObject().put("type", "STRING").put("description", "Optional https:// URL instead of Maps query."))
                            .put("label", JSONObject().put("type", "STRING").put("description", "Short button label."))
                            .put("launch_now", JSONObject().put("type", "BOOLEAN").put("description", "Set true only if user explicitly asked to open immediately."))
                    )
                )

            val calcOrConvertDecl = JSONObject()
                .put("name", TOOL_CALCULATE_OR_CONVERT)
                .put("description", "Evaluates arithmetic expressions or converts physical units (C/F, km/mi, m/ft, cm/in, kg/lb, g/oz, L/gal, mph/kmh) and renders an ACTION_RESULT widget.")
                .put(
                    "parameters",
                    JSONObject().put("type", "OBJECT").put(
                        "properties",
                        JSONObject()
                            .put("expression", JSONObject().put("type", "STRING").put("description", "Arithmetic expression like (125 * 1.08) + 15."))
                            .put("value", JSONObject().put("type", "NUMBER").put("description", "Numeric input for unit conversion."))
                            .put("from_unit", JSONObject().put("type", "STRING").put("description", "Source unit (e.g. C, F, km, mi, kg, lb)."))
                            .put("to_unit", JSONObject().put("type", "STRING").put("description", "Target unit."))
                    )
                )

            return JSONArray()
                .put(crossRefDecl)
                .put(searchPhotosDecl)
                .put(renderWidgetDecl)
                .put(calendarDecl)
                .put(weatherDecl)
                .put(timerDecl)
                .put(mediaDecl)
                .put(deviceStatusDecl)
                .put(mapsOrLinkDecl)
                .put(calcOrConvertDecl)
        }
    }
}
