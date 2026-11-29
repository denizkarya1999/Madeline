package com.developer27.madeline.localfile

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.result.contract.ActivityResultContracts
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/** Reads the files Local File Inference is given: whatever the person chose on this phone. */
internal object LocalFiles {
    /** A picture with a longer side than this is made smaller while it is read. */
    const val MAX_SIDE = 1920

    /** A text file longer than this is not a trajectory: a minute of tracking is a few kilobytes. */
    const val MAX_TEXT_BYTES = 2 * 1024 * 1024

    /** The name of the file as the person knows it. */
    fun name(resolver: ContentResolver, uri: Uri): String {
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            try {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getString(0)
                }
            } catch (_: Exception) {
                // Not every app that offers files tells their names.
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: uri.toString()
    }

    /** The picture in [uri], upright, its longer side no more than [maxSide] pixels. */
    @Throws(IOException::class)
    fun picture(resolver: ContentResolver, uri: Uri, maxSide: Int = MAX_SIDE): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            // The model reads the pixels, which a picture kept in graphics memory does not allow.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longer = max(info.size.width, info.size.height)
            if (longer > maxSide) {
                val scale = maxSide.toFloat() / longer
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1)
                )
            }
        }

    /** The text in [uri]. A file longer than [maxBytes] is refused. */
    @Throws(IOException::class)
    fun text(resolver: ContentResolver, uri: Uri, maxBytes: Int = MAX_TEXT_BYTES): String {
        val stream = resolver.openInputStream(uri) ?: throw IOException("The file cannot be opened.")
        val bytes = ByteArrayOutputStream()
        stream.use {
            val part = ByteArray(16 * 1024)
            while (true) {
                val read = it.read(part)
                if (read < 0) break
                bytes.write(part, 0, read)
                if (bytes.size() > maxBytes) throw IOException("The file is too long to be a trajectory.")
            }
        }
        return bytes.toString(Charsets.UTF_8.name())
    }
}

/**
 * Lets the person choose one file of this phone in the system's file chooser, which needs no
 * storage permission. The chooser opens in [folder] of shared storage, where Madeline saved
 * such files, when the folder is there.
 */
internal class ChooseLocalFile(private val folder: String? = null) : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).apply {
            if (folder != null) {
                putExtra(
                    DocumentsContract.EXTRA_INITIAL_URI,
                    DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:$folder")
                )
            }
        }
}
