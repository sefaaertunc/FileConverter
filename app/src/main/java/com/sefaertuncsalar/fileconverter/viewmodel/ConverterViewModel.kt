package com.sefaertuncsalar.fileconverter.viewmodel

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sefaertuncsalar.fileconverter.data.ConverterRepository
import com.sefaertuncsalar.fileconverter.modul.ConvertUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ConverterViewModel (
    app: Application,
    private val repo: ConverterRepository
) : AndroidViewModel(app) {

    private val _state = MutableStateFlow<ConvertUiState>(ConvertUiState.Idle)
    val state: StateFlow<ConvertUiState> = _state

    var selectedUri: Uri? = null
        private set
    var selectedFileName: String? = null
        private set
    var selectedMime: String? = null
        private set
    var selectedExt: String? = null
        private set

    var selectedTarget: String = "pdf"

    fun onFilePicked(uri: Uri) {
        val ctx = getApplication<Application>()
        selectedUri = uri
        selectedFileName = getFileName(uri) ?: "dosya"
        selectedMime = ctx.contentResolver.getType(uri) ?: "application/octet-stream"
        selectedExt = selectedFileName?.substringAfterLast('.', "")?.lowercase()

        val targets = getTargetsForSelectedFile(selectedMime, selectedExt)
        _state.value = ConvertUiState.FileSelected(selectedFileName ?: "dosya", targets)
        selectedTarget = targets.firstOrNull() ?: "pdf"
    }

    fun setTarget(target: String) {
        selectedTarget = target.lowercase()
    }

    fun convert() {
        val uri = selectedUri ?: run {
            _state.value = ConvertUiState.Error("Önce bir dosya seç")
            return
        }
        val fileName = selectedFileName ?: "dosya"
        val mime = selectedMime ?: "application/octet-stream"
        val target = selectedTarget

        viewModelScope.launch {
            _state.value = ConvertUiState.Loading("Dönüştürülüyor…")
            try {
                val (outUri, outName) = withContext(Dispatchers.IO) {
                    repo.convertAndSave(uri, fileName, mime, target)
                }
                _state.value = ConvertUiState.Success(outUri, outName)
            } catch (e: Exception) {
                _state.value = ConvertUiState.Error(e.message ?: "Bilinmeyen hata")
            }
        }
    }

    private fun getTargetsForSelectedFile(mime: String?, ext: String?): List<String> {
        return when {
            mime == "application/pdf" || ext == "pdf" ->
                listOf("docx", "pptx")

            mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" || ext == "docx" ->
                listOf("pdf", "pptx")

            mime == "application/vnd.openxmlformats-officedocument.presentationml.presentation" || ext == "pptx" ||
                    mime == "application/vnd.ms-powerpoint" || ext == "ppt" ->
                listOf("pdf", "docx")

            else -> listOf("pdf")
        }
    }

    private fun getFileName(uri: Uri): String? {
        val ctx = getApplication<Application>()
        ctx.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && cursor.moveToFirst()) return cursor.getString(nameIndex)
        }
        return null
    }

    class ConverterVmFactory(
        private val app: Application,
        private val repo: ConverterRepository
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(ConverterViewModel::class.java)) {
                @Suppress("UNCHECKED_CAST")
                return ConverterViewModel(app, repo) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }


}