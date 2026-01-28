package com.sefaertuncsalar.fileconverter.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.sefaertuncsalar.fileconverter.modul.ApiService
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okio.BufferedSink
import java.io.OutputStream

class ConverterRepository (
    private val appContext: Context,
    private val api: ApiService
){
    suspend fun convertAndSave(
        fileUri: Uri,
        fileName: String,
        inputMime: String,
        targetExt: String
    ): Pair<Uri, String> {

        val resolver = appContext.contentResolver
        val reqBody = ContentUriRequestBody(resolver, fileUri, inputMime)

        val filePart = MultipartBody.Part.createFormData(
            "file",
            fileName,
            reqBody
        )

        val targetBody = RequestBody.create("text/plain".toMediaTypeOrNull(), targetExt)

        val response = api.convert(filePart, targetBody)

        if (!response.isSuccessful || response.body() == null) {
            val err = response.errorBody()?.string()?.take(300)
            throw IllegalStateException("Sunucu hatası: ${response.code()} ${err ?: ""}".trim())
        }

        val outName = fileName.substringBeforeLast(".") + ".${targetExt.lowercase()}"
        val outMime = mimeForExt(targetExt)

        val outUri = saveToPublicDownloads(response.body()!!, outName, outMime)
        return outUri to outName
    }

    private fun mimeForExt(ext: String): String = when (ext.lowercase()) {
        "pdf" -> "application/pdf"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        else -> "application/octet-stream"
    }

    private fun saveToPublicDownloads(body: ResponseBody, fileName: String, mimeType: String): Uri {
        val resolver = appContext.contentResolver

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
        }

        val collection: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Downloads.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Files.getContentUri("external")
        }

        val outUri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Downloads'a kayıt açılamadı (uri null)")

        resolver.openOutputStream(outUri, "w")?.use { out: OutputStream ->
            body.byteStream().use { input -> input.copyTo(out) }
        } ?: throw IllegalStateException("OutputStream açılamadı")

        return outUri
    }

    class ContentUriRequestBody(
        private val resolver: ContentResolver,
        private val uri: Uri,
        private val contentType: String
    ) : RequestBody() {
        override fun contentType() = contentType.toMediaTypeOrNull()

        override fun writeTo(sink: BufferedSink) {
            resolver.openInputStream(uri)?.use { input ->
                val out = sink.outputStream() // KAPATILMAZ
                input.copyTo(out, bufferSize = 64 * 1024)
                out.flush()
            } ?: throw IllegalStateException("InputStream açılamadı")
        }
    }




}