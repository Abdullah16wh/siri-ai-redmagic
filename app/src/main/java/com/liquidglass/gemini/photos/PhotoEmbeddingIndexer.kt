package com.liquidglass.gemini.photos

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Geocoder
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class MatchedPhotoVisual(
    val uriString: String,
    val displayName: String,
    val score: Float,
    val jpegBytes: ByteArray
)

data class CrossReferenceResult(
    val matches: List<PhotoCrossReferenceMatch>,
    val contextBlock: String,
    val matchedVisuals: List<MatchedPhotoVisual> = emptyList(),
    val queryModelUsed: String = ""
)

/**
 * Indexes local gallery photos into multimodal Gemini embeddings + on-device 64-D perceptual
 * visual signatures, and cross-references indexed photos against live screen captures & UI context.
 */
class PhotoEmbeddingIndexer(context: Context) {

    private val appContext = context.applicationContext
    private val store = PhotoEmbeddingIndexStore.getInstance(appContext)
    private val embeddingClient = PhotoEmbeddingClient()

    val stats = store.stats

    suspend fun indexFromMediaStore(
        apiKey: String,
        maxPhotos: Int = 36,
        daysBack: Int = 365
    ): Int = withContext(Dispatchers.IO) {
        val hasPhotos = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_MEDIA_IMAGES
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhotos) {
            store.updateIndexingProgress(
                isIndexing = false,
                progress = 0f,
                statusText = "Enable Photos access or use Pick Photos"
            )
            return@withContext 0
        }

        val hasMediaLoc = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_MEDIA_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val candidates = queryMediaStoreCandidates(maxPhotos = maxPhotos, daysBack = daysBack, hasMediaLocation = hasMediaLoc)
        if (candidates.isEmpty()) {
            store.updateIndexingProgress(
                isIndexing = false,
                progress = 1f,
                statusText = "No local gallery photos found"
            )
            return@withContext 0
        }

        indexCandidates(candidates, apiKey = apiKey)
    }

    suspend fun indexPickedUris(
        uris: List<Uri>,
        apiKey: String
    ): Int = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext 0
        val candidates = uris.distinct().map { uri ->
            readCandidateMetaFromUri(uri)
        }
        indexCandidates(candidates, apiKey = apiKey)
    }

    fun clearIndex() {
        store.clear()
    }

    /**
     * Performs full vector + visual + metadata cross-referencing between live screen context
     * (screenshot JPEG + UI hierarchy text + optional user focus query) and the indexed personal gallery.
     */
    suspend fun crossReferenceWithScreen(
        apiKey: String,
        focusQuery: String = "",
        screenJpeg: ByteArray? = null,
        screenBitmap: Bitmap? = null,
        screenContextSummary: String? = null,
        topK: Int = 4,
        includeVisualThumbnails: Boolean = true
    ): CrossReferenceResult = withContext(Dispatchers.IO) {
        val records = store.getAllRecords()
        if (records.isEmpty()) {
            return@withContext CrossReferenceResult(
                matches = emptyList(),
                contextBlock = ""
            )
        }

        val screenVisSig = when {
            screenBitmap != null -> computeBitmapVisualSignature(screenBitmap)
            screenJpeg != null && screenJpeg.isNotEmpty() -> computeVisualSignatureFromJpeg(screenJpeg)
            else -> null
        }

        val combinedQueryText = listOf(focusQuery.trim(), screenContextSummary?.trim().orEmpty())
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .take(1500)

        val apiQueryEmb = if (apiKey.isNotBlank()) {
            embeddingClient.embedScreenQuery(
                apiKey = apiKey,
                queryText = combinedQueryText,
                screenJpeg = screenJpeg
            )
        } else {
            null
        }

        val minThreshold = if (apiQueryEmb != null) 0.24f else 0.34f
        val matches = PhotoEmbeddingMath.rankMatches(
            records = records,
            queryEmbedding = apiQueryEmb?.vector,
            screenVisualSignature = screenVisSig,
            queryText = combinedQueryText,
            topK = topK,
            minScore = minThreshold
        )

        val visuals = if (includeVisualThumbnails && matches.isNotEmpty()) {
            matches.take(2).mapNotNull { match ->
                val uri = runCatching { Uri.parse(match.record.uriString) }.getOrNull()
                    ?: return@mapNotNull null
                val bytes = encodeCompactJpeg(uri, maxDimension = 512, quality = 74)
                    ?: return@mapNotNull null
                MatchedPhotoVisual(
                    uriString = match.record.uriString,
                    displayName = match.record.displayName,
                    score = match.score,
                    jpegBytes = bytes
                )
            }
        } else {
            emptyList()
        }

        CrossReferenceResult(
            matches = matches,
            contextBlock = PhotoEmbeddingMath.formatCrossReferenceContextBlock(matches),
            matchedVisuals = visuals,
            queryModelUsed = apiQueryEmb?.modelUsed ?: "local-visual-64d"
        )
    }

    /**
     * Ultra-fast non-blocking local visual + keyword pre-matcher (~2ms) used to enrich
     * automatic screen context captures immediately without adding API latency.
     */
    fun buildFastLocalScreenMatchHint(
        screenJpeg: ByteArray? = null,
        screenBitmap: Bitmap? = null,
        screenContextSummary: String? = null,
        queryText: String = "",
        topK: Int = 3
    ): String {
        val records = store.getAllRecords()
        if (records.isEmpty()) return ""
        val screenSig = when {
            screenBitmap != null -> computeBitmapVisualSignature(screenBitmap)
            screenJpeg != null && screenJpeg.isNotEmpty() -> computeVisualSignatureFromJpeg(screenJpeg)
            else -> null
        }
        val combinedText = listOf(queryText.trim(), screenContextSummary?.trim().orEmpty())
            .filter { it.isNotBlank() }
            .joinToString("\n")
        val matches = PhotoEmbeddingMath.rankMatches(
            records = records,
            queryEmbedding = null,
            screenVisualSignature = screenSig,
            queryText = combinedText,
            topK = topK,
            minScore = 0.42f
        )
        return PhotoEmbeddingMath.formatCrossReferenceContextBlock(matches)
    }

    private suspend fun indexCandidates(
        candidates: List<GalleryPhotoCandidate>,
        apiKey: String
    ): Int {
        val requireSemantic = apiKey.isNotBlank()
        val total = candidates.size
        var newlyIndexed = 0
        val batch = ArrayList<PhotoEmbeddingRecord>(6)

        store.updateIndexingProgress(
            isIndexing = true,
            progress = 0.02f,
            statusText = "Scanning $total local photos…"
        )

        try {
            candidates.forEachIndexed { index, candidate ->
                val uriKey = candidate.uri.toString()
                if (store.isUpToDate(uriKey, candidate.dateTakenMs, requireSemantic)) {
                    store.updateIndexingProgress(
                        isIndexing = true,
                        progress = (index + 1).toFloat() / total.toFloat(),
                        statusText = "Checked ${index + 1}/$total photos"
                    )
                    return@forEachIndexed
                }

                val decoded = decodeSampledBitmap(candidate.uri, maxDim = 448) ?: return@forEachIndexed
                val visSig = computeBitmapVisualSignature(decoded)
                val jpegBytes = bitmapToJpeg(decoded, quality = 72)
                decoded.recycle()

                val exifMeta = readExifMetadata(candidate.uri)
                val metaSummary = buildMetadataSummary(candidate, exifMeta)

                val apiResult = if (requireSemantic) {
                    embeddingClient.embedPhotoDocument(
                        apiKey = apiKey,
                        jpegBytes = jpegBytes,
                        metadataSummary = metaSummary
                    )
                } else {
                    null
                }

                val record = PhotoEmbeddingRecord(
                    uriString = uriKey,
                    displayName = candidate.displayName,
                    album = candidate.album,
                    dateTakenMs = candidate.dateTakenMs,
                    formattedDate = candidate.formattedDate,
                    latitude = exifMeta.latitude,
                    longitude = exifMeta.longitude,
                    locationLabel = exifMeta.locationLabel,
                    cameraModel = exifMeta.cameraModel,
                    visualDescription = apiResult?.visualCaption.orEmpty(),
                    embeddingModel = apiResult?.modelUsed ?: "local-visual-64d",
                    semanticEmbedding = apiResult?.vector ?: FloatArray(0),
                    visualSignature = visSig,
                    indexedAtMs = System.currentTimeMillis()
                )
                batch.add(record)
                newlyIndexed++

                if (batch.size >= 4) {
                    store.upsertAll(batch)
                    batch.clear()
                }

                val modeTag = if (apiResult != null) "Gemini Vector" else "Local Visual"
                store.updateIndexingProgress(
                    isIndexing = true,
                    progress = (index + 1).toFloat() / total.toFloat(),
                    statusText = "Indexed ${index + 1}/$total ($modeTag)"
                )
            }

            if (batch.isNotEmpty()) {
                store.upsertAll(batch)
                batch.clear()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Photo embedding indexing error", e)
        } finally {
            val totalStored = store.getAllRecords().size
            store.updateIndexingProgress(
                isIndexing = false,
                progress = 1f,
                statusText = if (totalStored > 0) {
                    "$totalStored photos indexed"
                } else {
                    "No photos indexed"
                }
            )
        }
        return newlyIndexed
    }

    private data class GalleryPhotoCandidate(
        val uri: Uri,
        val displayName: String,
        val album: String,
        val dateTakenMs: Long,
        val formattedDate: String
    )

    private data class PhotoExifMeta(
        val latitude: Double? = null,
        val longitude: Double? = null,
        val locationLabel: String = "",
        val cameraModel: String = ""
    )

    private fun queryMediaStoreCandidates(
        maxPhotos: Int,
        daysBack: Int,
        hasMediaLocation: Boolean
    ): List<GalleryPhotoCandidate> {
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
        val list = ArrayList<GalleryPhotoCandidate>(maxPhotos)

        try {
            appContext.contentResolver.query(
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

                while (cursor.moveToNext() && list.size < maxPhotos) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol).orEmpty().ifBlank { "IMG_$id.jpg" }
                    val bucket = cursor.getString(bucketCol).orEmpty()
                    val rawTaken = cursor.getLong(dateTakenCol)
                    val addedSec = cursor.getLong(dateAddedCol)
                    val ts = if (rawTaken > 0L) rawTaken else addedSec * 1000L
                    var uri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    if (hasMediaLocation) {
                        uri = MediaStore.setRequireOriginal(uri)
                    }
                    list.add(
                        GalleryPhotoCandidate(
                            uri = uri,
                            displayName = displayName,
                            album = bucket,
                            dateTakenMs = ts,
                            formattedDate = dateFormatter.format(Date(ts))
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed querying MediaStore photos for indexing", e)
        }
        return list
    }

    private fun readCandidateMetaFromUri(uri: Uri): GalleryPhotoCandidate {
        var displayName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Photo" } ?: "Photo"
        var ts = System.currentTimeMillis()
        try {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        displayName = c.getString(idx)?.takeIf { it.isNotBlank() } ?: displayName
                    }
                }
            }
        } catch (_: Exception) {
        }
        val dateFormatter = SimpleDateFormat("EEE, MMM d yyyy HH:mm", Locale.US)
        return GalleryPhotoCandidate(
            uri = uri,
            displayName = displayName,
            album = "Picked Photos",
            dateTakenMs = ts,
            formattedDate = dateFormatter.format(Date(ts))
        )
    }

    private fun buildMetadataSummary(
        candidate: GalleryPhotoCandidate,
        exif: PhotoExifMeta
    ): String = buildString {
        append("Photo: ").append(candidate.displayName)
        if (candidate.album.isNotBlank()) append(" | Album: ").append(candidate.album)
        if (candidate.formattedDate.isNotBlank()) append(" | Taken: ").append(candidate.formattedDate)
        if (exif.locationLabel.isNotBlank()) append(" | Location: ").append(exif.locationLabel)
        if (exif.cameraModel.isNotBlank()) append(" | Camera: ").append(exif.cameraModel)
    }

    private fun readExifMetadata(uri: Uri): PhotoExifMeta {
        return try {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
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
            val geocoder = Geocoder(appContext, Locale.getDefault())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                var resolved = coordFallback
                val latch = CountDownLatch(1)
                geocoder.getFromLocation(lat, lon, 1) { addresses ->
                    val addr = addresses.firstOrNull()
                    if (addr != null) {
                        val parts = listOfNotNull(addr.locality, addr.adminArea, addr.countryName)
                            .filter { it.isNotBlank() }
                        if (parts.isNotEmpty()) resolved = parts.joinToString(", ")
                    }
                    latch.countDown()
                }
                latch.await(320, TimeUnit.MILLISECONDS)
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

    private fun decodeSampledBitmap(uri: Uri, maxDim: Int): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val origW = boundsOpts.outWidth
            val origH = boundsOpts.outHeight
            if (origW <= 0 || origH <= 0) return null

            var sampleSize = 1
            while ((origW / sampleSize) > maxDim * 2 || (origH / sampleSize) > maxDim * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val scale = minOf(1f, maxDim.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1))
            if (scale < 0.98f) {
                val scaled = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to decode photo URI: $uri", e)
            null
        }
    }

    private fun encodeCompactJpeg(uri: Uri, maxDimension: Int, quality: Int): ByteArray? {
        val bmp = decodeSampledBitmap(uri, maxDimension) ?: return null
        return try {
            bitmapToJpeg(bmp, quality)
        } finally {
            bmp.recycle()
        }
    }

    private fun bitmapToJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    private fun computeVisualSignatureFromJpeg(jpegBytes: ByteArray): FloatArray {
        val decoded = try {
            BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
        } catch (_: Exception) {
            null
        } ?: return FloatArray(PhotoEmbeddingMath.VISUAL_SIGNATURE_DIM)
        return try {
            computeBitmapVisualSignature(decoded)
        } finally {
            decoded.recycle()
        }
    }

    fun computeBitmapVisualSignature(bitmap: Bitmap): FloatArray {
        val targetSize = 32
        val tiny = if (bitmap.width == targetSize && bitmap.height == targetSize) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, targetSize, targetSize, true)
        }
        val pixels = IntArray(targetSize * targetSize)
        tiny.getPixels(pixels, 0, targetSize, 0, 0, targetSize, targetSize)
        if (tiny !== bitmap) {
            tiny.recycle()
        }
        return PhotoEmbeddingMath.computeVisualSignatureFromArgb(pixels, targetSize, targetSize)
    }

    companion object {
        private const val TAG = "PhotoEmbeddingIndexer"
    }
}
