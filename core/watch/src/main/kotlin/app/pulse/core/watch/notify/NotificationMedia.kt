package app.pulse.core.watch.notify

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import app.pulse.core.watch.protocol.PbMessage
import app.pulse.core.watch.protocol.PbWriter
import java.io.ByteArrayOutputStream
import kotlin.math.min

/**
 * Pictures for notifications: the watch asks for the image of a notification it is showing (GNCS media request, field
 * 49 of the Smart envelope) and then pulls it in chunks (data transfer service, field 7).
 */
internal class NotificationMedia(
    private val transfers: DataTransfers,
    private val imageOf: (uid: Long, index: Int) -> ByteArray?,
) {
    /** The answer to a media request or a chunk request, or null when [message] is neither. */
    fun answerFor(message: ByteArray): ByteArray? {
        val smart = PbMessage.parse(message)
        smart.message(GNCS_SERVICE)?.message(MEDIA_REQUEST)?.let { return mediaResponse(it) }
        smart.message(DATA_TRANSFER_SERVICE)?.message(DATA_DOWNLOAD_REQUEST)?.let { return downloadResponse(it) }
        return null
    }

    private fun mediaResponse(request: PbMessage): ByteArray {
        val uid = request.long(1) ?: 0L
        val index = request.int(2) ?: 0
        val attributes = request.message(3)
        val types = request.longs(4)
        val allowPng = types.isEmpty() || TYPE_PNG.toLong() in types
        val allowJpeg = types.isEmpty() || TYPE_JPEG.toLong() in types
        val source = imageOf(uid, index)
        val rendered = source?.let {
            render(
                it,
                maxWidth = attributes?.int(1) ?: DEFAULT_SIZE,
                maxHeight = attributes?.int(2) ?: DEFAULT_SIZE,
                maxBytes = attributes?.int(3) ?: DEFAULT_MAX_BYTES,
                quality = attributes?.int(4) ?: DEFAULT_QUALITY,
                allowPng = allowPng,
                allowJpeg = allowJpeg,
            )
        }
        val wantsPng = rendered?.second == true
        Log.d(
            TAG,
            "Media request for $uid index $index (asked ${attributes?.int(1)}x${attributes?.int(2)} px, " +
                "max ${attributes?.int(3)} bytes, quality ${attributes?.int(4)}, types $types): " +
                (if (rendered == null) "no image" else "${rendered.first.size} bytes ${if (wantsPng) "PNG" else "JPEG"}"),
        )
        val transferId = if (rendered != null) transfers.register(rendered.first) else 0
        return PbWriter().message(GNCS_SERVICE) {
            message(MEDIA_RESPONSE) {
                int(1, if (rendered == null) STATUS_INVALID_UID else STATUS_SUCCESS)
                uint(2, uid)
                int(3, index)
                if (rendered != null) {
                    int(4, if (wantsPng) TYPE_PNG else TYPE_JPEG)
                    message(5) {
                        uint(1, transferId)
                        uint(2, rendered.first.size)
                    }
                }
            }
        }.toByteArray()
    }

    private fun downloadResponse(request: PbMessage): ByteArray {
        val id = request.int(1) ?: 0
        val offset = request.int(2) ?: 0
        val data = transfers.get(id)
        val status = when {
            data == null -> DOWNLOAD_INVALID_ID
            offset < 0 || offset > data.size -> DOWNLOAD_INVALID_OFFSET
            else -> DOWNLOAD_SUCCESS
        }
        // One GFDI message is limited to the watch's packet size, so chunks stay small however much it asks for.
        val chunk = if (data != null && status == DOWNLOAD_SUCCESS) {
            data.copyOfRange(offset, min(data.size, offset + min(request.int(3) ?: CHUNK_BYTES, CHUNK_BYTES)))
        } else {
            null
        }
        if (data != null && chunk != null && offset + chunk.size >= data.size) Log.d(TAG, "Image $id sent in full")
        return PbWriter().message(DATA_TRANSFER_SERVICE) {
            message(DATA_DOWNLOAD_RESPONSE) {
                int(1, status)
                uint(2, id)
                uint(3, offset)
                chunk?.let { bytes(4, it) }
            }
        }.toByteArray()
    }

    /**
     * Scales [source] to fit the watch's display and compresses it until it is small enough. Pictures with
     * transparent parts (a round avatar) go out as PNG when the watch takes it, since JPEG would paint them black.
     * Returns the bytes and whether they are PNG.
     */
    private fun render(
        source: ByteArray,
        maxWidth: Int,
        maxHeight: Int,
        maxBytes: Int,
        quality: Int,
        allowPng: Boolean,
        allowJpeg: Boolean,
    ): Pair<ByteArray, Boolean>? {
        val original = BitmapFactory.decodeByteArray(source, 0, source.size) ?: return null
        val png = allowPng && (original.hasAlpha() || !allowJpeg)
        val scale = min(1f, min(maxWidth.coerceAtLeast(1) / original.width.toFloat(), maxHeight.coerceAtLeast(1) / original.height.toFloat()))
        val bitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(original, (original.width * scale).toInt().coerceAtLeast(1), (original.height * scale).toInt().coerceAtLeast(1), true)
        } else {
            original
        }
        var current = quality.coerceIn(MIN_QUALITY, MAX_QUALITY)
        while (true) {
            val out = ByteArrayOutputStream()
            bitmap.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, current, out)
            if (out.size() <= maxBytes || png || current <= MIN_QUALITY) return out.toByteArray() to png
            current -= QUALITY_STEP
        }
    }

    private companion object {
        const val TAG = "PulseWatch"
        const val GNCS_SERVICE = 49
        const val MEDIA_REQUEST = 1
        const val MEDIA_RESPONSE = 2
        const val DATA_TRANSFER_SERVICE = 7
        const val DATA_DOWNLOAD_REQUEST = 1
        const val DATA_DOWNLOAD_RESPONSE = 2
        const val STATUS_SUCCESS = 1
        const val STATUS_INVALID_UID = 2
        const val DOWNLOAD_SUCCESS = 1
        const val DOWNLOAD_INVALID_ID = 2
        const val DOWNLOAD_INVALID_OFFSET = 3
        const val TYPE_PNG = 0
        const val TYPE_JPEG = 1
        const val CHUNK_BYTES = 320
        const val DEFAULT_SIZE = 200
        const val DEFAULT_MAX_BYTES = 30_000
        const val DEFAULT_QUALITY = 80
        const val MIN_QUALITY = 20
        const val MAX_QUALITY = 95
        const val QUALITY_STEP = 10
    }
}
