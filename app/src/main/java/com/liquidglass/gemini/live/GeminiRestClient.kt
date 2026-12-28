package com.liquidglass.gemini.live

import android.content.Context
import android.util.Base64
import com.liquidglass.gemini.model.OverlayPreferences
import com.liquidglass.gemini.model.RichWidgetData
import com.liquidglass.gemini.photos.MatchedPhotoVisual
import com.liquidglass.gemini.tools.PersonalContextTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GeminiTextResponse(
    val text: String,
    val widget: RichWidgetData? = null,
    val isError: Boolean = false
)

/**
 * Reliable Gemini 2.5 Flash REST client with multimodal screen vision and
 * automatic 2-turn function calling (`search_user_photos`, `render_rich_widget`).
 * Used for instant "Search or Ask" text queries and API key health verification.
 */
class GeminiRestClient(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun verifyApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter a Gemini API key first."))
        }
        val body = JSONObject().put(
            "contents",
            JSONArray().put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", "Reply with OK")))
            )
        )
        val candidates = resolveModelCandidates()
        for (model in candidates) {
            val res = postGenerateContent(cleanKey, model, body)
            if (res.isSuccess) {
                return@withContext Result.success("Verified · $model")
            }
            val msg = res.exceptionOrNull()?.message.orEmpty()
            if (!msg.contains("404") && !msg.contains("not found", ignoreCase = true)) {
                return@withContext Result.failure(IllegalStateException(msg))
            }
        }
        Result.failure(IllegalStateException("Unable to connect to Gemini API."))
    }

    suspend fun askGemini(
        apiKey: String,
        prompt: String,
        screenJpeg: ByteArray? = null,
        screenContextSummary: String? = null,
        photoCrossRefContext: String? = null
    ): GeminiTextResponse = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            return@withContext GeminiTextResponse(
                text = "Add your Gemini API key in setup, or tap Google AI to use system Gemini.",
                isError = true
            )
        }

        var renderedWidget: RichWidgetData? = null
        val matchedVisuals = ArrayList<MatchedPhotoVisual>()
        val tools = PersonalContextTools(
            context = context,
            onRenderRichWidget = { widget -> renderedWidget = widget },
            apiKeyProvider = { cleanKey },
            liveScreenJpegProvider = { screenJpeg },
            liveScreenContextProvider = { screenContextSummary },
            onMatchedVisuals = { visuals -> matchedVisuals.addAll(visuals) }
        )

        val userParts = JSONArray()
        if (screenJpeg != null && screenJpeg.isNotEmpty()) {
            userParts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", Base64.encodeToString(screenJpeg, Base64.NO_WRAP))
                )
            )
        }
        userParts.put(
            JSONObject().put(
                "text",
                buildScreenAwarePrompt(prompt, screenContextSummary, photoCrossRefContext)
            )
        )

        val contents = JSONArray().put(
            JSONObject()
                .put("role", "user")
                .put("parts", userParts)
        )

        val systemInstruction = JSONObject().put(
            "parts",
            JSONArray().put(
                JSONObject().put(
                    "text",
                    "You are Gemini inside a sleek Android Liquid Glass overlay. Reply concisely in 1–3 crisp sentences. Use any attached screenshot, visible screen UI hierarchy/metadata, and personal photo embedding matches to ground answers accurately. Call cross_reference_screen_with_photos, search_user_photos, get_calendar_events, get_live_weather, manage_timer, control_media, get_device_status, open_maps_or_link, calculate_or_convert, and render_rich_widget (SPORTS, WEATHER, FLIGHT, CALENDAR, TIMER, MEDIA, STOCK, NAVIGATION, PHOTO_RECALL, SMART_HOME, TRANSLATION, ACTION_RESULT) whenever relevant."
                )
            )
        )

        val toolDefs = JSONArray().put(
            JSONObject().put("function_declarations", PersonalContextTools.buildToolDeclarationsJson())
        )

        val candidates = resolveModelCandidates()
        var selectedModel = candidates.first()
        var firstResponse: JSONObject? = null
        var lastError = "Connection failed"

        for (model in candidates) {
            val payload = JSONObject()
                .put("system_instruction", systemInstruction)
                .put("contents", contents)
                .put("tools", toolDefs)
            val result = postGenerateContent(cleanKey, model, payload)
            if (result.isSuccess) {
                selectedModel = model
                firstResponse = result.getOrNull()
                break
            }
            lastError = result.exceptionOrNull()?.message ?: "Request failed"
            if (!lastError.contains("404") && !lastError.contains("not found", ignoreCase = true)) {
                return@withContext GeminiTextResponse(text = lastError, isError = true)
            }
        }

        val responseJson = firstResponse
            ?: return@withContext GeminiTextResponse(text = lastError, isError = true)

        // Check if Gemini requested any function calls (search_user_photos / render_rich_widget)
        val modelContent = responseJson
            .optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")

        val parts = modelContent?.optJSONArray("parts")
        val functionCalls = mutableListOf<Pair<String, JSONObject>>()
        val directText = StringBuilder()

        if (parts != null) {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val txt = part.optString("text", "")
                if (txt.isNotBlank()) directText.append(txt)
                val fc = part.optJSONObject("functionCall")
                if (fc != null) {
                    val name = fc.optString("name", "")
                    val args = fc.optJSONObject("args") ?: JSONObject()
                    if (name.isNotBlank()) functionCalls.add(name to args)
                }
            }
        }

        if (functionCalls.isEmpty()) {
            val answer = directText.toString().trim().ifBlank { "Gemini returned an empty response." }
            return@withContext GeminiTextResponse(text = answer, widget = renderedWidget)
        }

        // Execute tools locally and send Turn 2 back to Gemini
        contents.put(modelContent)
        val toolResponseParts = JSONArray()
        for ((name, args) in functionCalls) {
            val resultObj = tools.executeTool(name, args)
            toolResponseParts.put(
                JSONObject().put(
                    "functionResponse",
                    JSONObject()
                        .put("name", name)
                        .put("response", resultObj)
                )
            )
        }
        contents.put(
            JSONObject()
                .put("role", "user")
                .put("parts", toolResponseParts)
        )
        if (matchedVisuals.isNotEmpty()) {
            val visualParts = JSONArray()
            matchedVisuals.take(2).forEach { visual ->
                visualParts.put(
                    JSONObject().put(
                        "text",
                        "Matched personal gallery photo \"${visual.displayName}\" (${(visual.score * 100f).toInt()}% similarity):"
                    )
                )
                visualParts.put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", Base64.encodeToString(visual.jpegBytes, Base64.NO_WRAP))
                    )
                )
            }
            contents.put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", visualParts)
            )
        }

        val secondPayload = JSONObject()
            .put("system_instruction", systemInstruction)
            .put("contents", contents)
            .put("tools", toolDefs)

        val secondResult = postGenerateContent(cleanKey, selectedModel, secondPayload)
        if (secondResult.isFailure) {
            val fallback = directText.toString().trim().ifBlank {
                secondResult.exceptionOrNull()?.message ?: "Tool follow-up failed."
            }
            return@withContext GeminiTextResponse(text = fallback, widget = renderedWidget, isError = directText.isBlank())
        }

        val finalText = extractTextFromResponse(secondResult.getOrThrow())
            .ifBlank { directText.toString().trim().ifBlank { "Done." } }

        GeminiTextResponse(text = finalText, widget = renderedWidget)
    }

    private fun extractTextFromResponse(json: JSONObject): String {
        val parts = json.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val t = parts.optJSONObject(i)?.optString("text", "").orEmpty()
            if (t.isNotBlank()) sb.append(t)
        }
        return sb.toString().trim()
    }

    private fun postGenerateContent(
        apiKey: String,
        model: String,
        body: JSONObject
    ): Result<JSONObject> {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()

        return try {
            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val apiErr = try {
                        JSONObject(raw).optJSONObject("error")?.optString("message")
                    } catch (_: Exception) {
                        null
                    }
                    Result.failure(
                        IllegalStateException(
                            apiErr?.takeIf { it.isNotBlank() } ?: "Gemini HTTP ${resp.code}"
                        )
                    )
                } else {
                    Result.success(JSONObject(raw))
                }
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Network error"))
        }
    }

    private fun resolveModelCandidates(): List<String> {
        val preferred = runCatching { OverlayPreferences(context).getSelectedGeminiModel() }
            .getOrDefault("gemini-2.5-flash")
            .trim()
            .ifBlank { "gemini-2.5-flash" }
        return (listOf(preferred) + MODEL_CANDIDATES).distinct()
    }

    companion object {
        val SUPPORTED_MODELS = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash"
        )

        private val MODEL_CANDIDATES = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash"
        )

        fun buildScreenAwarePrompt(
            prompt: String,
            screenContextSummary: String?,
            photoCrossRefContext: String? = null
        ): String {
            val cleanPrompt = prompt.trim()
            val cleanContext = screenContextSummary?.trim().orEmpty()
            val cleanPhotoContext = photoCrossRefContext?.trim().orEmpty()
            if (cleanContext.isEmpty() && cleanPhotoContext.isEmpty()) return cleanPrompt
            return buildString {
                if (cleanContext.isNotEmpty()) {
                    append(cleanContext)
                }
                if (cleanPhotoContext.isNotEmpty()) {
                    if (isNotEmpty()) append("\n\n")
                    append(cleanPhotoContext)
                }
                append("\n\n[USER PROMPT]\n")
                append(cleanPrompt)
            }
        }
    }
}
