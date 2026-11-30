package app.learnmate.data.materials

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import java.io.IOException

/** Streams a picked file; reopened on every write so OkHttp can retry. */
class ContentUriBody(
    private val resolver: ContentResolver,
    private val uri: Uri,
    private val mime: String,
    private val length: Long,
) : RequestBody() {
    override fun contentType() = mime.toMediaType()

    /** -1 when unknown. */
    override fun contentLength() = length

    override fun writeTo(sink: BufferedSink) {
        val input = resolver.openInputStream(uri) ?: throw IOException("Couldn't open the file")
        input.source().use { sink.writeAll(it) }
    }
}

/** The server sniffs the bytes and answers 415 for anything it can't read, so an unknown type is passed on as is. */
fun ContentResolver.uploadFile(uri: Uri): UploadFile {
    var name: String? = null
    var size = -1L
    query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val nameAt = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeAt = c.getColumnIndex(OpenableColumns.SIZE)
            if (nameAt >= 0 && !c.isNull(nameAt)) name = c.getString(nameAt)
            if (sizeAt >= 0 && !c.isNull(sizeAt)) size = c.getLong(sizeAt)
        }
    }
    val mime = getType(uri) ?: "application/octet-stream"
    return UploadFile(name ?: uri.lastPathSegment ?: "file", mime, ContentUriBody(this, uri, mime, size))
}
