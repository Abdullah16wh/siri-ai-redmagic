package com.liquidglass.gemini

import com.liquidglass.gemini.live.GeminiRestClient
import com.liquidglass.gemini.photos.PhotoEmbeddingMath
import com.liquidglass.gemini.photos.PhotoEmbeddingRecord
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoEmbeddingMathTest {

    @Test
    fun l2NormalizeAndCosineSimilarity_behaveAccurately() {
        val normalized = PhotoEmbeddingMath.l2Normalize(floatArrayOf(3f, 4f, 0f))
        assertEquals(0.6f, normalized[0], 0.0001f)
        assertEquals(0.8f, normalized[1], 0.0001f)
        assertEquals(0.0f, normalized[2], 0.0001f)

        assertEquals(1.0f, PhotoEmbeddingMath.cosineSimilarity(normalized, normalized), 0.0001f)
        assertEquals(
            0.0f,
            PhotoEmbeddingMath.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)),
            0.0001f
        )
        assertEquals(
            -1.0f,
            PhotoEmbeddingMath.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(-1f, 0f)),
            0.0001f
        )
        assertEquals(
            0.0f,
            PhotoEmbeddingMath.cosineSimilarity(floatArrayOf(1f, 0f), floatArrayOf(1f, 0f, 0f)),
            0.0001f
        )
    }

    @Test
    fun computeVisualSignatureFromArgb_extracts64DNormalizedSignatureMatchingSimilarScenes() {
        val w = 16
        val h = 16
        val warmSunset = IntArray(w * h) { idx ->
            val y = idx / w
            if (y < h / 2) 0xFFFF7A29.toInt() else 0xFF1F2A44.toInt()
        }
        val similarSunset = IntArray(w * h) { idx ->
            val y = idx / w
            if (y < h / 2) 0xFFFA8231.toInt() else 0xFF23304E.toInt()
        }
        val greenForest = IntArray(w * h) { 0xFF1E7B34.toInt() }

        val sigWarm = PhotoEmbeddingMath.computeVisualSignatureFromArgb(warmSunset, w, h)
        val sigSimilar = PhotoEmbeddingMath.computeVisualSignatureFromArgb(similarSunset, w, h)
        val sigGreen = PhotoEmbeddingMath.computeVisualSignatureFromArgb(greenForest, w, h)

        assertEquals(PhotoEmbeddingMath.VISUAL_SIGNATURE_DIM, sigWarm.size)
        val simSame = PhotoEmbeddingMath.cosineSimilarity(sigWarm, sigSimilar)
        val simDiff = PhotoEmbeddingMath.cosineSimilarity(sigWarm, sigGreen)
        assertTrue("Expected sunset-sunset ($simSame) > sunset-forest ($simDiff)", simSame > simDiff + 0.35f)
    }

    @Test
    fun rankMatches_ordersBySemanticVisualAndMetadataSignals() {
        val kyotoRecord = PhotoEmbeddingRecord(
            uriString = "content://media/1",
            displayName = "IMG_KYOTO_SHRINE.jpg",
            album = "Japan Trip",
            dateTakenMs = 1700000000000L,
            formattedDate = "Nov 18 2024",
            locationLabel = "Kyoto, Japan",
            visualDescription = "Red torii gates along Fushimi Inari mountain trail",
            embeddingModel = "gemini-embedding-2-preview",
            semanticEmbedding = PhotoEmbeddingMath.l2Normalize(floatArrayOf(0.92f, 0.31f, 0.05f, 0.10f)),
            visualSignature = PhotoEmbeddingMath.l2Normalize(floatArrayOf(0.8f, 0.4f, 0.2f, 0.1f))
        )
        val receiptRecord = PhotoEmbeddingRecord(
            uriString = "content://media/2",
            displayName = "IMG_COFFEE_RECEIPT.jpg",
            album = "Downloads",
            dateTakenMs = 1700100000000L,
            formattedDate = "Nov 19 2024",
            locationLabel = "San Francisco",
            visualDescription = "Paper cafe espresso receipt on wooden table",
            embeddingModel = "gemini-embedding-2-preview",
            semanticEmbedding = PhotoEmbeddingMath.l2Normalize(floatArrayOf(0.05f, 0.10f, 0.95f, 0.20f)),
            visualSignature = PhotoEmbeddingMath.l2Normalize(floatArrayOf(0.1f, 0.2f, 0.8f, 0.5f))
        )

        val queryEmb = PhotoEmbeddingMath.l2Normalize(floatArrayOf(0.90f, 0.35f, 0.02f, 0.08f))
        val screenSig = PhotoEmbeddingMath.l2Normalize(floatArrayOf(0.82f, 0.38f, 0.18f, 0.12f))

        val matches = PhotoEmbeddingMath.rankMatches(
            records = listOf(receiptRecord, kyotoRecord),
            queryEmbedding = queryEmb,
            screenVisualSignature = screenSig,
            queryText = "Looking at Fushimi Inari Kyoto travel blog",
            topK = 2,
            minScore = 0.20f
        )

        assertEquals(1, matches.size)
        assertEquals("IMG_KYOTO_SHRINE.jpg", matches[0].record.displayName)
        assertTrue(matches[0].score > 0.80f)
        assertTrue(matches[0].matchReason.contains("semantic"))

        val contextBlock = PhotoEmbeddingMath.formatCrossReferenceContextBlock(matches)
        assertTrue(contextBlock.contains("[VISUAL PERSONAL PHOTO EMBEDDING MATCHES]"))
        assertTrue(contextBlock.contains("IMG_KYOTO_SHRINE.jpg"))
        assertTrue(contextBlock.contains("Kyoto, Japan"))
    }

    @Test
    fun encodeDecodeFloatArrayBase64_andPromptComposition_roundTripCleanly() {
        val original = floatArrayOf(0.125f, -0.5f, 0.875f, 0.0f, -1.25f)
        val encoded = PhotoEmbeddingMath.encodeFloatArrayBase64(original)
        val decoded = PhotoEmbeddingMath.decodeFloatArrayBase64(encoded)
        assertArrayEquals(original, decoded, 0.00001f)

        val combined = GeminiRestClient.buildScreenAwarePrompt(
            prompt = "Have I been to this shrine before?",
            screenContextSummary = "[VISIBLE SCREEN UI HIERARCHY & METADATA]\nApp: Chrome",
            photoCrossRefContext = "[VISUAL PERSONAL PHOTO EMBEDDING MATCHES]\n1. \"IMG_KYOTO_SHRINE.jpg\" (91%)"
        )
        assertTrue(combined.contains("[VISIBLE SCREEN UI HIERARCHY & METADATA]"))
        assertTrue(combined.contains("[VISUAL PERSONAL PHOTO EMBEDDING MATCHES]"))
        assertTrue(combined.endsWith("[USER PROMPT]\nHave I been to this shrine before?"))
    }
}
