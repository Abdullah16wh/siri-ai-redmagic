package com.liquidglass.gemini.photos

import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class EmbeddingApiResult(
    val vector: FloatArray,
    val modelUsed: String,
    val visualCaption: String = ""
)

/**
 * Gemini Embedding API REST client supporting:
 * 1) Unified multimodal embeddings (`gemini-embedding-2-preview` / `gemini-embedding-2`)
 *    mapping gallery photos, live screen captures, and text into the same 768-D vector space.
 * 2) Automatic fallback to `gemini-2.5-flash` visual description + `gemini-embedding-001`
 *    text embedding if multimodal embedding preview is unavailable for a given API key.
 */
class PhotoEmbeddingClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    @Volatile
    private var multimodalSupported: Boolean? = null

    suspend fun embedPhotoDocument(
        apiKey: String,
        jpegBytes: ByteArray?,
        metadataSummary: String
    ): EmbeddingApiResult? = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) return@withContext null

        // Tier 1: Direct multimodal image + metadata embedding
        if (jpegBytes != null && jpegBytes.isNotEmpty() && multimodalSupported != false) {
            for (model in MULTIMODAL_EMBEDDING_MODELS) {
                val vec = callEmbedContent(
                    apiKey = cleanKey,
                    model = model,
                    text = metadataSummary,
                    jpegBytes = jpegBytes,
                    taskType = "RETRIEVAL_DOCUMENT"
                )
                if (vec != null && vec.isNotEmpty()) {
                    multimodalSupported = true
                    return@withContext EmbeddingApiResult(
                        vector = PhotoEmbeddingMath.l2Normalize(vec),
                        modelUsed = model
                    )
                }
            }
        }

        // Tier 2: Gemini Vision captioning + text embedding in 768-D space
        var caption = ""
        if (jpegBytes != null && jpegBytes.isNotEmpty()) {
            caption = generateCompactVisualCaption(cleanKey, jpegBytes, metadataSummary).orEmpty()
        }
        val combinedText = listOf(metadataSummary, caption)
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .take(1800)

        if (combinedText.isBlank()) return@withContext null

        for (model in TEXT_EMBEDDING_MODELS) {
            val vec = callEmbedContent(
                apiKey = cleanKey,
                model = model,
                text = combinedText,
                jpegBytes = null,
                taskType = "RETRIEVAL_DOCUMENT"
            )
            if (vec != null && vec.isNotEmpty()) {
                val modelLabel = if (caption.isNotBlank()) "$model+vision" else model
                return@withContext EmbeddingApiResult(
                    vector = PhotoEmbeddingMath.l2Normalize(vec),
                    modelUsed = modelLabel,
                    visualCaption = caption
                )
            }
        }
        null
    }

    suspend fun embedScreenQuery(
        apiKey: String,
        queryText: String,
        screenJpeg: ByteArray? = null
    ): EmbeddingApiResult? = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanQuery = queryText.trim().take(1600)
        if (cleanKey.isBlank() || (cleanQuery.isBlank() && (screenJpeg == null || screenJpeg.isEmpty()))) {
            return@withContext null
        }

        if (screenJpeg != null && screenJpeg.isNotEmpty() && multimodalSupported != false) {
            for (model in MULTIMODAL_EMBEDDING_MODELS) {
                val vec = callEmbedContent(
                    apiKey = cleanKey,
                    model = model,
                    text = cleanQuery,
                    jpegBytes = screenJpeg,
                    taskType = "RETRIEVAL_QUERY"
                )
                if (vec != null && vec.isNotEmpty()) {
                    multimodalSupported = true
                    return@withContext EmbeddingApiResult(
                        vector = PhotoEmbeddingMath.l2Normalize(vec),
                        modelUsed = model
                    )
                }
            }
        }

        if (cleanQuery.isNotBlank()) {
            for (model in TEXT_EMBEDDING_MODELS) {
                val vec = callEmbedContent(
                    apiKey = cleanKey,
                    model = model,
                    text = cleanQuery,
                    jpegBytes = null,
                    taskType = "RETRIEVAL_QUERY"
                )
                if (vec != null && vec.isNotEmpty()) {
                    return@withContext EmbeddingApiResult(
                        vector = PhotoEmbeddingMath.l2Normalize(vec),
                        modelUsed = model
                    )
                }
            }
        }
        null
    }

    private fun callEmbedContent(
        apiKey: String,
        model: String,
        text: String,
        jpegBytes: ByteArray?,
        taskType: String
    ): FloatArray? {
        val parts = JSONArray()
        if (text.isNotBlank()) {
            parts.put(JSONObject().put("text", text))
        }
        if (jpegBytes != null && jpegBytes.isNotEmpty()) {
            parts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", Base64.encodeToString(jpegBytes, Base64.NO_WRAP))
                )
            )
        }
        if (parts.length() == 0) return null

        val body = JSONObject()
            .put("model", "models/$model")
            .put("content", JSONObject().put("parts", parts))
            .put("taskType", taskType)
            .put("outputDimensionality", PhotoEmbeddingMath.TARGET_EMBEDDING_DIM)

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:embedContent?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()

        return try {
            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    if (resp.code == 400 || resp.code == 404) {
                        Log.d(TAG, "Embedding model $model unavailable (${resp.code})")
                    }
                    return null
                }
                val values = JSONObject(raw)
                    .optJSONObject("embedding")
                    ?.optJSONArray("values") ?: return null
                if (values.length() == 0) return null
                FloatArray(values.length()) { idx -> values.optDouble(idx, 0.0).toFloat() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "embedContent failed for $model", e)
            null
        }
    }

    private fun generateCompactVisualCaption(
        apiKey: String,
        jpegBytes: ByteArray,
        metadataHint: String
    ): String? {
        val prompt = buildString {
            append("Describe this personal photo concisely in 1-2 dense sentences for visual recall search: ")
            append("main subjects, clothing/objects, colors, indoor/outdoor scene, landmarks, and any readable signs/text. ")
            if (metadataHint.isNotBlank()) {
                append("Context: ").append(metadataHint.take(240))
            }
        }
        val parts = JSONArray()
            .put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", Base64.encodeToString(jpegBytes, Base64.NO_WRAP))
                )
            )
            .put(JSONObject().put("text", prompt))

        val body = JSONObject().put(
            "contents",
            JSONArray().put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", parts)
            )
        )

        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()

        return try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val raw = resp.body?.string().orEmpty()
                val respParts = JSONObject(raw)
                    .optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts") ?: return null
                buildString {
                    for (i in 0 until respParts.length()) {
                        append(respParts.optJSONObject(i)?.optString("text", "").orEmpty())
                    }
                }.trim().takeIf { it.isNotEmpty() }
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val TAG = "PhotoEmbeddingClient"
        private val MULTIMODAL_EMBEDDING_MODELS = listOf(
            "gemini-embedding-2-preview",
            "gemini-embedding-2"
        )
        private val TEXT_EMBEDDING_MODELS = listOf(
            "gemini-embedding-001",
            "text-embedding-004"
        )
    }
}
