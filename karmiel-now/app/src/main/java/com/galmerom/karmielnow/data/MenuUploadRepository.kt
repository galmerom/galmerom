package com.galmerom.karmielnow.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.Base64
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

private const val MAX_SIDE = 1600
private const val MAX_BASE64 = 900_000

/** JPEG for Firestore: longest side at most 1600px, quality about 70, base64 under 900000 chars. */
fun jpegBase64ForUpload(source: ByteArray): String {
    var side = MAX_SIDE
    var quality = 70
    var encoded = encodeJpeg(source, side, quality)
    while (encoded.length >= MAX_BASE64 && side > 320) {
        quality = (quality - 10).coerceAtLeast(40)
        if (quality == 40) side = (side * 3) / 4
        encoded = encodeJpeg(source, side, quality)
    }
    return encoded
}

private fun encodeJpeg(source: ByteArray, maxSide: Int, quality: Int): String {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(source, 0, source.size, bounds)
    val sample = sampleSize(bounds.outWidth, bounds.outHeight, maxSide)
    val decoded = BitmapFactory.decodeByteArray(
        source,
        0,
        source.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return Base64.encodeToString(source, Base64.NO_WRAP)
    val rotated = rotateByExif(decoded, source)
    val scaled = scaleDown(rotated, maxSide)
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
    listOf(scaled, rotated, decoded).distinct().forEach { bitmap ->
        if (!bitmap.isRecycled) bitmap.recycle()
    }
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}

private fun sampleSize(width: Int, height: Int, maxSide: Int): Int {
    if (width <= 0 || height <= 0) return 1
    var sample = 1
    val longest = max(width, height)
    while (longest / (sample * 2) > maxSide) sample *= 2
    return sample
}

private fun scaleDown(bitmap: Bitmap, maxSide: Int): Bitmap {
    val longest = max(bitmap.width, bitmap.height)
    if (longest <= maxSide || longest <= 0) return bitmap
    val ratio = maxSide.toFloat() / longest
    val width = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
    val height = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, width, height, true)
}

private fun rotateByExif(bitmap: Bitmap, source: ByteArray): Bitmap {
    val orientation = runCatching {
        ExifInterface(ByteArrayInputStream(source)).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> return bitmap
    }
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

class MenuUploadRepository {
    private val db by lazy { FirebaseFirestore.getInstance() }

    suspend fun pendingPlaceIds(): Set<String>? = try {
        val snap = db.collection("kn_menu_uploads").whereEqualTo("status", "pending").get().await()
        snap.documents.mapNotNull { it.getString("place_id") }.toSet()
    } catch (_: Exception) {
        null
    }

    suspend fun imageBytes(docId: String): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val snap = db.collection("kn_menu_upload_images").document(docId).get().await()
            val encoded = snap.getString("data_b64") ?: return@withContext null
            Base64.decode(encoded, Base64.DEFAULT)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun upload(
        placeId: String,
        placeName: String,
        email: String,
        images: List<ByteArray>,
        target: String? = null,
        onProgress: (done: Int, total: Int) -> Unit,
    ) {
        val uploadId = db.collection("kn_menu_uploads").document().id
        val encoded = withContext(Dispatchers.IO) { images.map { jpegBase64ForUpload(it) } }
        encoded.forEachIndexed { index, data ->
            db.collection("kn_menu_upload_images").document("${uploadId}_$index").set(
                mapOf(
                    "upload_id" to uploadId,
                    "place_id" to placeId,
                    "idx" to index,
                    "mime" to "image/jpeg",
                    "data_b64" to data,
                ),
            ).await()
            onProgress(index + 1, encoded.size)
        }
        val upload = mutableMapOf<String, Any>(
            "place_id" to placeId,
            "place_name" to placeName,
            "uploader_email" to email,
            "created_at" to FieldValue.serverTimestamp(),
            "image_count" to encoded.size,
            "status" to "pending",
        )
        if (target == "truck") upload["target"] = "truck"
        db.collection("kn_menu_uploads").document(uploadId).set(upload).await()
    }
}
