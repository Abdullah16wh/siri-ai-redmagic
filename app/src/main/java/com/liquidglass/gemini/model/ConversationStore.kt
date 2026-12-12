package com.liquidglass.gemini.model

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Device-local JSON persistence for Gemini conversations shared live between
 * [com.liquidglass.gemini.service.LiquidGlassOverlayService] and [com.liquidglass.gemini.viewmodel.SetupViewModel].
 */
class ConversationStore private constructor(context: Context) {

    private val storeFile = File(context.applicationContext.filesDir, FILE_NAME)
    private val lock = Any()

    private val _threads = MutableStateFlow<List<ConversationThread>>(emptyList())
    val threads: StateFlow<List<ConversationThread>> = _threads.asStateFlow()

    init {
        loadFromDisk()
    }

    fun getThreadById(threadId: String?): ConversationThread? {
        if (threadId.isNullOrBlank()) return null
        return _threads.value.firstOrNull { it.id == threadId }
    }

    /**
     * Records a completed user prompt + Gemini response turn into an existing or new thread.
     */
    fun recordTurn(
        threadId: String? = null,
        userPrompt: String,
        geminiResponse: String,
        widget: RichWidgetData? = null,
        sourceAppLabel: String = ""
    ): ConversationThread {
        val now = System.currentTimeMillis()
        val cleanPrompt = userPrompt.trim()
        val cleanAnswer = geminiResponse.trim()

        synchronized(lock) {
            val currentList = _threads.value.toMutableList()
            val existingIdx = if (!threadId.isNullOrBlank()) {
                currentList.indexOfFirst { it.id == threadId }
            } else {
                -1
            }

            val newMessages = buildList {
                if (cleanPrompt.isNotEmpty()) {
                    add(
                        ConversationMessage(
                            id = UUID.randomUUID().toString(),
                            role = MessageRole.USER,
                            text = cleanPrompt,
                            timestampMs = now - 1L
                        )
                    )
                }
                if (cleanAnswer.isNotEmpty() || widget != null) {
                    add(
                        ConversationMessage(
                            id = UUID.randomUUID().toString(),
                            role = MessageRole.GEMINI,
                            text = cleanAnswer.ifEmpty { widget?.title.orEmpty().ifEmpty { "Interactive widget" } },
                            timestampMs = now,
                            widget = widget
                        )
                    )
                }
            }

            val savedThread = if (existingIdx >= 0) {
                val existing = currentList[existingIdx]
                val mergedMessages = (existing.messages + newMessages).takeLast(MAX_MESSAGES_PER_THREAD)
                val preview = ConversationThreadHelper.derivePreview(
                    mergedMessages.lastOrNull { it.role == MessageRole.GEMINI }?.text
                        ?: mergedMessages.lastOrNull()?.text.orEmpty()
                )
                val updated = existing.copy(
                    previewText = preview,
                    messages = mergedMessages,
                    updatedAtMs = now,
                    sourceAppLabel = sourceAppLabel.ifBlank { existing.sourceAppLabel },
                    topicAccent = widget?.type ?: existing.topicAccent
                )
                currentList[existingIdx] = updated
                updated
            } else {
                val titleSeed = cleanPrompt.ifBlank {
                    widget?.title?.takeIf { it.isNotBlank() } ?: cleanAnswer
                }
                val title = ConversationThreadHelper.deriveTitle(titleSeed, sourceAppLabel)
                val preview = ConversationThreadHelper.derivePreview(
                    cleanAnswer.ifBlank { cleanPrompt }
                )
                val created = ConversationThread(
                    id = UUID.randomUUID().toString(),
                    title = title,
                    previewText = preview,
                    messages = newMessages,
                    createdAtMs = now,
                    updatedAtMs = now,
                    isPinned = false,
                    sourceAppLabel = sourceAppLabel.trim(),
                    topicAccent = widget?.type
                )
                currentList.add(0, created)
                created
            }

            val capped = currentList
                .sortedWith(
                    compareByDescending<ConversationThread> { it.isPinned }
                        .thenByDescending { it.updatedAtMs }
                )
                .take(MAX_THREADS)

            _threads.value = capped
            persistLocked(capped)
            return savedThread
        }
    }

    fun togglePin(threadId: String) {
        synchronized(lock) {
            val updated = _threads.value.map { thread ->
                if (thread.id == threadId) {
                    thread.copy(isPinned = !thread.isPinned)
                } else {
                    thread
                }
            }.sortedWith(
                compareByDescending<ConversationThread> { it.isPinned }
                    .thenByDescending { it.updatedAtMs }
            )
            _threads.value = updated
            persistLocked(updated)
        }
    }

    fun deleteThread(threadId: String) {
        synchronized(lock) {
            val updated = _threads.value.filterNot { it.id == threadId }
            _threads.value = updated
            persistLocked(updated)
        }
    }

    fun clearAll() {
        synchronized(lock) {
            _threads.value = emptyList()
            try {
                if (storeFile.exists()) storeFile.delete()
            } catch (_: Exception) {
            }
        }
    }

    private fun loadFromDisk() {
        synchronized(lock) {
            if (!storeFile.exists()) {
                _threads.value = emptyList()
                return
            }
            try {
                val raw = storeFile.readText()
                if (raw.isBlank()) {
                    _threads.value = emptyList()
                    return
                }
                val arr = JSONArray(raw)
                val parsed = mutableListOf<ConversationThread>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    parseThread(obj)?.let { parsed.add(it) }
                }
                _threads.value = parsed.sortedWith(
                    compareByDescending<ConversationThread> { it.isPinned }
                        .thenByDescending { it.updatedAtMs }
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed loading conversation history", e)
                _threads.value = emptyList()
            }
        }
    }

    private fun persistLocked(list: List<ConversationThread>) {
        try {
            val arr = JSONArray()
            list.forEach { thread ->
                arr.put(serializeThread(thread))
            }
            storeFile.writeText(arr.toString())
        } catch (e: Exception) {
            Log.w(TAG, "Failed saving conversation history", e)
        }
    }

    private fun serializeThread(thread: ConversationThread): JSONObject {
        val msgsArray = JSONArray()
        thread.messages.forEach { msg ->
            msgsArray.put(
                JSONObject()
                    .put("id", msg.id)
                    .put("role", msg.role.name)
                    .put("text", msg.text)
                    .put("timestampMs", msg.timestampMs)
                    .apply {
                        if (msg.widget != null) {
                            put("widget", serializeWidget(msg.widget))
                        }
                    }
            )
        }
        return JSONObject()
            .put("id", thread.id)
            .put("title", thread.title)
            .put("previewText", thread.previewText)
            .put("messages", msgsArray)
            .put("createdAtMs", thread.createdAtMs)
            .put("updatedAtMs", thread.updatedAtMs)
            .put("isPinned", thread.isPinned)
            .put("sourceAppLabel", thread.sourceAppLabel)
            .apply {
                if (thread.topicAccent != null) {
                    put("topicAccent", thread.topicAccent.name)
                }
            }
    }

    private fun parseThread(obj: JSONObject): ConversationThread? {
        val id = obj.optString("id", "").ifBlank { return null }
        val title = obj.optString("title", "Gemini Session")
        val previewText = obj.optString("previewText", "")
        val createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
        val updatedAtMs = obj.optLong("updatedAtMs", createdAtMs)
        val isPinned = obj.optBoolean("isPinned", false)
        val sourceAppLabel = obj.optString("sourceAppLabel", "")
        val topicAccent = obj.optString("topicAccent", "")
            .takeIf { it.isNotBlank() }
            ?.let { raw -> runCatching { GeminiWidgetType.valueOf(raw) }.getOrNull() }

        val msgsArr = obj.optJSONArray("messages") ?: JSONArray()
        val messages = mutableListOf<ConversationMessage>()
        for (i in 0 until msgsArr.length()) {
            val mObj = msgsArr.optJSONObject(i) ?: continue
            val mId = mObj.optString("id", UUID.randomUUID().toString())
            val roleName = mObj.optString("role", MessageRole.USER.name)
            val role = runCatching { MessageRole.valueOf(roleName) }.getOrDefault(MessageRole.USER)
            val text = mObj.optString("text", "")
            val ts = mObj.optLong("timestampMs", updatedAtMs)
            val widget = mObj.optJSONObject("widget")?.let(::parseWidget)
            messages.add(
                ConversationMessage(
                    id = mId,
                    role = role,
                    text = text,
                    timestampMs = ts,
                    widget = widget
                )
            )
        }

        return ConversationThread(
            id = id,
            title = title,
            previewText = previewText,
            messages = messages,
            createdAtMs = createdAtMs,
            updatedAtMs = updatedAtMs,
            isPinned = isPinned,
            sourceAppLabel = sourceAppLabel,
            topicAccent = topicAccent
        )
    }

    private fun serializeWidget(w: RichWidgetData): JSONObject {
        return JSONObject()
            .put("leftCode", w.leftCode)
            .put("leftScore", w.leftScore)
            .put("centerLabel", w.centerLabel)
            .put("centerSubLabel", w.centerSubLabel)
            .put("rightCode", w.rightCode)
            .put("rightScore", w.rightScore)
            .put("type", w.type.name)
            .put("title", w.title)
            .put("subtitle", w.subtitle)
            .put("badge", w.badge)
            .put("primaryValue", w.primaryValue)
            .put("secondaryValue", w.secondaryValue)
            .put("durationSeconds", w.durationSeconds)
            .put("isActive", w.isActive)
            .put("actionLabel", w.actionLabel)
            .put("actionUri", w.actionUri)
            .apply {
                w.isPositive?.let { put("isPositive", it) }
                w.progress?.let { put("progress", it.toDouble()) }
                if (w.sparkline.isNotEmpty()) {
                    val sparkArr = JSONArray()
                    w.sparkline.forEach { sparkArr.put(it.toDouble()) }
                    put("sparkline", sparkArr)
                }
            }
    }

    private fun parseWidget(obj: JSONObject): RichWidgetData {
        val typeName = obj.optString("type", GeminiWidgetType.GENERIC_DUAL.name)
        val type = runCatching { GeminiWidgetType.valueOf(typeName) }
            .getOrDefault(GeminiWidgetType.GENERIC_DUAL)
        val sparkArr = obj.optJSONArray("sparkline")
        val sparkline = if (sparkArr != null) {
            List(sparkArr.length()) { idx -> sparkArr.optDouble(idx, 0.0).toFloat() }
        } else {
            emptyList()
        }
        return RichWidgetData(
            leftCode = obj.optString("leftCode", ""),
            leftScore = obj.optString("leftScore", ""),
            centerLabel = obj.optString("centerLabel", ""),
            centerSubLabel = obj.optString("centerSubLabel", ""),
            rightCode = obj.optString("rightCode", ""),
            rightScore = obj.optString("rightScore", ""),
            type = type,
            title = obj.optString("title", ""),
            subtitle = obj.optString("subtitle", ""),
            badge = obj.optString("badge", ""),
            primaryValue = obj.optString("primaryValue", ""),
            secondaryValue = obj.optString("secondaryValue", ""),
            isPositive = if (obj.has("isPositive")) obj.optBoolean("isPositive") else null,
            progress = if (obj.has("progress")) obj.optDouble("progress").toFloat() else null,
            durationSeconds = obj.optInt("durationSeconds", 0),
            isActive = obj.optBoolean("isActive", false),
            sparkline = sparkline,
            actionLabel = obj.optString("actionLabel", ""),
            actionUri = obj.optString("actionUri", "")
        )
    }

    companion object {
        private const val TAG = "ConversationStore"
        private const val FILE_NAME = "gemini_conversations.json"
        private const val MAX_THREADS = 80
        private const val MAX_MESSAGES_PER_THREAD = 40

        @Volatile
        private var instance: ConversationStore? = null

        fun getInstance(context: Context): ConversationStore {
            return instance ?: synchronized(this) {
                instance ?: ConversationStore(context).also { instance = it }
            }
        }
    }
}
