package com.liquidglass.gemini.photos

import androidx.compose.runtime.Immutable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

@Immutable
data class PhotoEmbeddingRecord(
    val uriString: String,
    val displayName: String,
    val album: String,
    val dateTakenMs: Long,
    val formattedDate: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationLabel: String = "",
    val cameraModel: String = "",
    val visualDescription: String = "",
    val embeddingModel: String = "",
    val semanticEmbedding: FloatArray = FloatArray(0),
    val visualSignature: FloatArray = FloatArray(0),
    val indexedAtMs: Long = 0L
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PhotoEmbeddingRecord) return false
        return uriString == other.uriString &&
            dateTakenMs == other.dateTakenMs &&
            indexedAtMs == other.indexedAtMs &&
            embeddingModel == other.embeddingModel &&
            visualDescription == other.visualDescription
    }

    override fun hashCode(): Int {
        var result = uriString.hashCode()
        result = 31 * result + dateTakenMs.hashCode()
        result = 31 * result + indexedAtMs.hashCode()
        result = 31 * result + embeddingModel.hashCode()
        return result
    }
}

@Immutable
data class PhotoCrossReferenceMatch(
    val record: PhotoEmbeddingRecord,
    val score: Float,
    val semanticScore: Float,
    val visualScore: Float,
    val keywordScore: Float,
    val matchReason: String
)

@Immutable
data class PhotoEmbeddingStats(
    val indexedCount: Int = 0,
    val multimodalCount: Int = 0,
    val lastIndexedMs: Long = 0L,
    val lastModelUsed: String = "",
    val isIndexing: Boolean = false,
    val indexingProgress: Float = 0f,
    val indexingStatusText: String = ""
)

/**
 * Pure Kotlin vector math, on-device 64-D perceptual visual signature extraction,
 * cosine similarity ranking, and FloatArray<->Base64 compact serialization for
 * personal photo embedding indexing.
 */
object PhotoEmbeddingMath {

    const val TARGET_EMBEDDING_DIM = 768
    const val VISUAL_SIGNATURE_GRID = 4
    const val VISUAL_SIGNATURE_DIM = VISUAL_SIGNATURE_GRID * VISUAL_SIGNATURE_GRID * 4 // 64-D

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "this", "that", "from", "what", "where",
        "when", "which", "who", "photo", "photos", "picture", "image", "screen",
        "show", "find", "look", "like", "have", "has", "are", "was", "were",
        "into", "about", "your", "mine", "open", "app", "android"
    )

    fun l2Normalize(vector: FloatArray): FloatArray {
        if (vector.isEmpty()) return FloatArray(0)
        var sumSq = 0.0
        for (v in vector) {
            if (v.isFinite()) {
                sumSq += (v * v).toDouble()
            }
        }
        if (sumSq <= 1e-12) return FloatArray(vector.size)
        val invNorm = (1.0 / sqrt(sumSq)).toFloat()
        return FloatArray(vector.size) { idx ->
            val v = vector[idx]
            if (v.isFinite()) v * invNorm else 0f
        }
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.isEmpty() || b.isEmpty() || a.size != b.size) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val av = a[i]
            val bv = b[i]
            if (!av.isFinite() || !bv.isFinite()) continue
            dot += (av * bv).toDouble()
            normA += (av * av).toDouble()
            normB += (bv * bv).toDouble()
        }
        val denom = sqrt(normA) * sqrt(normB)
        if (denom <= 1e-12) return 0f
        return (dot / denom).toFloat().coerceIn(-1f, 1f)
    }

    /**
     * Extracts a deterministic 64-dimensional L2-normalized perceptual signature from ARGB pixels:
     * 4x4 spatial cells x [mean R, mean G, mean B, local luminance contrast/edge energy].
     * Enables instant on-device visual cross-referencing between a live screen crop and gallery photos.
     */
    fun computeVisualSignatureFromArgb(pixels: IntArray, width: Int, height: Int): FloatArray {
        if (pixels.isEmpty() || width <= 0 || height <= 0 || pixels.size < width * height) {
            return FloatArray(VISUAL_SIGNATURE_DIM)
        }
        val out = FloatArray(VISUAL_SIGNATURE_DIM)
        val cellW = (width.toFloat() / VISUAL_SIGNATURE_GRID).coerceAtLeast(1f)
        val cellH = (height.toFloat() / VISUAL_SIGNATURE_GRID).coerceAtLeast(1f)

        var idx = 0
        for (gy in 0 until VISUAL_SIGNATURE_GRID) {
            val yStart = (gy * cellH).toInt().coerceIn(0, height - 1)
            val yEnd = (((gy + 1) * cellH).toInt()).coerceIn(yStart + 1, height)
            for (gx in 0 until VISUAL_SIGNATURE_GRID) {
                val xStart = (gx * cellW).toInt().coerceIn(0, width - 1)
                val xEnd = (((gx + 1) * cellW).toInt()).coerceIn(xStart + 1, width)

                var rSum = 0.0
                var gSum = 0.0
                var bSum = 0.0
                var edgeSum = 0.0
                var count = 0

                for (y in yStart until yEnd) {
                    val rowOffset = y * width
                    for (x in xStart until xEnd) {
                        val argb = pixels[rowOffset + x]
                        val r = ((argb ushr 16) and 0xFF) / 255.0
                        val g = ((argb ushr 8) and 0xFF) / 255.0
                        val b = (argb and 0xFF) / 255.0
                        val lum = 0.299 * r + 0.587 * g + 0.114 * b

                        rSum += r
                        gSum += g
                        bSum += b

                        if (x + 1 < xEnd) {
                            val rightArgb = pixels[rowOffset + x + 1]
                            val r2 = ((rightArgb ushr 16) and 0xFF) / 255.0
                            val g2 = ((rightArgb ushr 8) and 0xFF) / 255.0
                            val b2 = (rightArgb and 0xFF) / 255.0
                            val lumRight = 0.299 * r2 + 0.587 * g2 + 0.114 * b2
                            edgeSum += abs(lum - lumRight)
                        }
                        if (y + 1 < yEnd) {
                            val downArgb = pixels[(y + 1) * width + x]
                            val r3 = ((downArgb ushr 16) and 0xFF) / 255.0
                            val g3 = ((downArgb ushr 8) and 0xFF) / 255.0
                            val b3 = (downArgb and 0xFF) / 255.0
                            val lumDown = 0.299 * r3 + 0.587 * g3 + 0.114 * b3
                            edgeSum += abs(lum - lumDown)
                        }
                        count++
                    }
                }

                val inv = if (count > 0) (1.0 / count) else 0.0
                // Center RGB around 0.5 so color contrast/hue dominates over uniform brightness
                out[idx++] = ((rSum * inv) - 0.45).toFloat()
                out[idx++] = ((gSum * inv) - 0.45).toFloat()
                out[idx++] = ((bSum * inv) - 0.45).toFloat()
                out[idx++] = ((edgeSum * inv) * 2.2).toFloat()
            }
        }
        return l2Normalize(out)
    }

    fun tokenizeQuery(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return text.lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .asSequence()
            .map { it.trim() }
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .distinct()
            .take(24)
            .toList()
    }

    fun keywordOverlapScore(queryText: String, record: PhotoEmbeddingRecord): Float {
        val tokens = tokenizeQuery(queryText)
        if (tokens.isEmpty()) return 0f
        val haystack = buildString {
            append(record.displayName).append(' ')
            append(record.album).append(' ')
            append(record.formattedDate).append(' ')
            append(record.locationLabel).append(' ')
            append(record.cameraModel).append(' ')
            append(record.visualDescription)
        }.lowercase(Locale.US)

        var hits = 0
        for (token in tokens) {
            if (haystack.contains(token)) hits++
        }
        return (hits.toFloat() / tokens.size.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    }

    fun rankMatches(
        records: List<PhotoEmbeddingRecord>,
        queryEmbedding: FloatArray? = null,
        screenVisualSignature: FloatArray? = null,
        queryText: String = "",
        topK: Int = 5,
        minScore: Float = 0.16f
    ): List<PhotoCrossReferenceMatch> {
        if (records.isEmpty()) return emptyList()
        val hasQueryEmb = queryEmbedding != null && queryEmbedding.isNotEmpty()
        val hasScreenVis = screenVisualSignature != null && screenVisualSignature.isNotEmpty()
        val hasKeywords = tokenizeQuery(queryText).isNotEmpty()

        val scored = ArrayList<PhotoCrossReferenceMatch>(records.size)
        for (record in records) {
            val canSemantic = hasQueryEmb &&
                record.semanticEmbedding.isNotEmpty() &&
                record.semanticEmbedding.size == queryEmbedding!!.size
            val semRaw = if (canSemantic) {
                cosineSimilarity(queryEmbedding!!, record.semanticEmbedding).coerceIn(0f, 1f)
            } else {
                0f
            }

            val canVisual = hasScreenVis &&
                record.visualSignature.isNotEmpty() &&
                record.visualSignature.size == screenVisualSignature!!.size
            val visRaw = if (canVisual) {
                // Visual signatures are centered around 0; rescale positive range to 0..1
                ((cosineSimilarity(screenVisualSignature!!, record.visualSignature) + 0.15f) / 1.15f)
                    .coerceIn(0f, 1f)
            } else {
                0f
            }

            val kwScore = if (hasKeywords) keywordOverlapScore(queryText, record) else 0f

            val combined = when {
                canSemantic && canVisual && hasKeywords ->
                    semRaw * 0.62f + visRaw * 0.24f + kwScore * 0.14f
                canSemantic && canVisual ->
                    semRaw * 0.72f + visRaw * 0.28f
                canSemantic && hasKeywords ->
                    semRaw * 0.78f + kwScore * 0.22f
                canSemantic ->
                    semRaw
                canVisual && hasKeywords ->
                    visRaw * 0.55f + kwScore * 0.45f
                canVisual ->
                    visRaw
                hasKeywords ->
                    kwScore
                else -> 0f
            }.coerceIn(0f, 1f)

            if (combined >= minScore) {
                val reason = buildString {
                    if (canSemantic && semRaw >= 0.30f) append("semantic ")
                    if (canVisual && visRaw >= 0.45f) append("visual-frame ")
                    if (kwScore > 0f) append("metadata/caption")
                }.trim().ifEmpty { "embedding-match" }

                scored.add(
                    PhotoCrossReferenceMatch(
                        record = record,
                        score = combined,
                        semanticScore = semRaw,
                        visualScore = visRaw,
                        keywordScore = kwScore,
                        matchReason = reason
                    )
                )
            }
        }

        return scored
            .sortedWith(
                compareByDescending<PhotoCrossReferenceMatch> { it.score }
                    .thenByDescending { it.record.dateTakenMs }
            )
            .take(topK.coerceAtLeast(1))
    }

    fun formatCrossReferenceContextBlock(matches: List<PhotoCrossReferenceMatch>): String {
        if (matches.isEmpty()) return ""
        return buildString {
            append("[VISUAL PERSONAL PHOTO EMBEDDING MATCHES]\n")
            matches.forEachIndexed { idx, match ->
                val pct = (match.score * 100f).toInt().coerceIn(0, 100)
                val r = match.record
                append("${idx + 1}. \"${r.displayName}\" ($pct% ${match.matchReason})")
                if (r.formattedDate.isNotBlank()) append(" · ${r.formattedDate}")
                if (r.locationLabel.isNotBlank()) append(" · ${r.locationLabel}")
                if (r.album.isNotBlank()) append(" · Album: ${r.album}")
                if (r.visualDescription.isNotBlank()) {
                    append("\n   Visual summary: ${r.visualDescription.take(220)}")
                }
                append('\n')
            }
        }.trim()
    }

    fun encodeFloatArrayBase64(array: FloatArray): String {
        if (array.isEmpty()) return ""
        val buf = ByteBuffer.allocate(array.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        buf.asFloatBuffer().put(array)
        return Base64.getEncoder().encodeToString(buf.array())
    }

    fun decodeFloatArrayBase64(encoded: String?): FloatArray {
        if (encoded.isNullOrBlank()) return FloatArray(0)
        return try {
            val bytes = Base64.getDecoder().decode(encoded)
            if (bytes.size < 4 || bytes.size % 4 != 0) return FloatArray(0)
            val floats = FloatArray(bytes.size / 4)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(floats)
            floats
        } catch (_: Exception) {
            FloatArray(0)
        }
    }
}
