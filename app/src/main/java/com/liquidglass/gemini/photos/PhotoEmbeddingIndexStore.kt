package com.liquidglass.gemini.photos

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Thread-safe persistent local vector store for personal gallery photo embeddings
 * and 64-D perceptual visual signatures.
 */
class PhotoEmbeddingIndexStore private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val indexFile = File(appContext.filesDir, INDEX_FILE_NAME)
    private val lock = Any()

    private val recordsByUri = LinkedHashMap<String, PhotoEmbeddingRecord>()

    private val _stats = MutableStateFlow(PhotoEmbeddingStats())
    val stats: StateFlow<PhotoEmbeddingStats> = _stats.asStateFlow()

    init {
        loadFromDisk()
    }

    fun getAllRecords(): List<PhotoEmbeddingRecord> = synchronized(lock) {
        recordsByUri.values.toList()
    }

    fun getRecordByUri(uriString: String): PhotoEmbeddingRecord? = synchronized(lock) {
        recordsByUri[uriString]
    }

    fun isUpToDate(uriString: String, dateTakenMs: Long, requireSemantic: Boolean): Boolean = synchronized(lock) {
        val existing = recordsByUri[uriString] ?: return@synchronized false
        if (existing.dateTakenMs != dateTakenMs && dateTakenMs > 0L) return@synchronized false
        if (requireSemantic && existing.semanticEmbedding.isEmpty()) return@synchronized false
        existing.visualSignature.isNotEmpty()
    }

    fun upsertAll(newRecords: List<PhotoEmbeddingRecord>) {
        if (newRecords.isEmpty()) return
        synchronized(lock) {
            for (rec in newRecords) {
                recordsByUri[rec.uriString] = rec
            }
            // Keep index bounded and prioritize most recently taken/indexed photos
            if (recordsByUri.size > MAX_STORED_RECORDS) {
                val sorted = recordsByUri.values
                    .sortedWith(
                        compareByDescending<PhotoEmbeddingRecord> { it.indexedAtMs }
                            .thenByDescending { it.dateTakenMs }
                    )
                    .take(MAX_STORED_RECORDS)
                recordsByUri.clear()
                for (r in sorted) {
                    recordsByUri[r.uriString] = r
                }
            }
            persistLocked()
            refreshStatsLocked()
        }
    }

    fun updateIndexingProgress(
        isIndexing: Boolean,
        progress: Float = 0f,
        statusText: String = ""
    ) {
        _stats.update { current ->
            current.copy(
                isIndexing = isIndexing,
                indexingProgress = progress.coerceIn(0f, 1f),
                indexingStatusText = statusText
            )
        }
    }

    fun clear() {
        synchronized(lock) {
            recordsByUri.clear()
            runCatching {
                if (indexFile.exists()) indexFile.delete()
            }
            refreshStatsLocked()
        }
    }

    private fun refreshStatsLocked(
        isIndexing: Boolean = _stats.value.isIndexing,
        progress: Float = _stats.value.indexingProgress,
        statusText: String = _stats.value.indexingStatusText
    ) {
        val values = recordsByUri.values
        val multimodal = values.count { it.semanticEmbedding.isNotEmpty() }
        val latestMs = values.maxOfOrNull { it.indexedAtMs } ?: 0L
        val latestModel = values
            .filter { it.indexedAtMs == latestMs && it.embeddingModel.isNotBlank() }
            .firstOrNull()
            ?.embeddingModel
            .orEmpty()

        _stats.value = PhotoEmbeddingStats(
            indexedCount = values.size,
            multimodalCount = multimodal,
            lastIndexedMs = latestMs,
            lastModelUsed = latestModel,
            isIndexing = isIndexing,
            indexingProgress = progress,
            indexingStatusText = statusText
        )
    }

    private fun loadFromDisk() {
        synchronized(lock) {
            if (!indexFile.exists()) {
                refreshStatsLocked()
                return
            }
            try {
                val raw = indexFile.readText()
                if (raw.isBlank()) {
                    refreshStatsLocked()
                    return
                }
                val root = JSONObject(raw)
                val items = root.optJSONArray("records") ?: JSONArray()
                for (i in 0 until items.length()) {
                    val obj = items.optJSONObject(i) ?: continue
                    val record = decodeRecord(obj) ?: continue
                    recordsByUri[record.uriString] = record
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed reading photo embedding index", e)
            }
            refreshStatsLocked()
        }
    }

    private fun persistLocked() {
        try {
            val arr = JSONArray()
            for (record in recordsByUri.values) {
                arr.put(encodeRecord(record))
            }
            val root = JSONObject()
                .put("version", 1)
                .put("records", arr)
            val tmpFile = File(appContext.filesDir, "$INDEX_FILE_NAME.tmp")
            tmpFile.writeText(root.toString())
            if (!tmpFile.renameTo(indexFile)) {
                indexFile.writeText(root.toString())
                tmpFile.delete()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed persisting photo embedding index", e)
        }
    }

    companion object {
        private const val TAG = "PhotoEmbeddingStore"
        private const val INDEX_FILE_NAME = "personal_photo_embeddings_v1.json"
        private const val MAX_STORED_RECORDS = 240

        @Volatile
        private var instance: PhotoEmbeddingIndexStore? = null

        fun getInstance(context: Context): PhotoEmbeddingIndexStore {
            return instance ?: synchronized(this) {
                instance ?: PhotoEmbeddingIndexStore(context).also { instance = it }
            }
        }

        fun encodeRecord(record: PhotoEmbeddingRecord): JSONObject {
            val obj = JSONObject()
                .put("uri", record.uriString)
                .put("name", record.displayName)
                .put("album", record.album)
                .put("dateTakenMs", record.dateTakenMs)
                .put("formattedDate", record.formattedDate)
                .put("location", record.locationLabel)
                .put("camera", record.cameraModel)
                .put("visualDesc", record.visualDescription)
                .put("model", record.embeddingModel)
                .put("semEmb", PhotoEmbeddingMath.encodeFloatArrayBase64(record.semanticEmbedding))
                .put("visSig", PhotoEmbeddingMath.encodeFloatArrayBase64(record.visualSignature))
                .put("indexedAtMs", record.indexedAtMs)
            if (record.latitude != null && record.longitude != null) {
                obj.put("lat", record.latitude)
                obj.put("lon", record.longitude)
            }
            return obj
        }

        fun decodeRecord(obj: JSONObject): PhotoEmbeddingRecord? {
            val uri = obj.optString("uri", "").trim()
            if (uri.isEmpty()) return null
            val lat = if (obj.has("lat")) obj.optDouble("lat") else null
            val lon = if (obj.has("lon")) obj.optDouble("lon") else null
            return PhotoEmbeddingRecord(
                uriString = uri,
                displayName = obj.optString("name", ""),
                album = obj.optString("album", ""),
                dateTakenMs = obj.optLong("dateTakenMs", 0L),
                formattedDate = obj.optString("formattedDate", ""),
                latitude = lat?.takeIf { it.isFinite() },
                longitude = lon?.takeIf { it.isFinite() },
                locationLabel = obj.optString("location", ""),
                cameraModel = obj.optString("camera", ""),
                visualDescription = obj.optString("visualDesc", ""),
                embeddingModel = obj.optString("model", ""),
                semanticEmbedding = PhotoEmbeddingMath.decodeFloatArrayBase64(obj.optString("semEmb", "")),
                visualSignature = PhotoEmbeddingMath.decodeFloatArrayBase64(obj.optString("visSig", "")),
                indexedAtMs = obj.optLong("indexedAtMs", 0L)
            )
        }
    }
}
