package com.sefaertuncsalar.fileconverter.modul

import android.net.Uri

sealed class ConvertUiState {
    object Idle : ConvertUiState()
    data class FileSelected(val fileName: String, val targets: List<String>) : ConvertUiState()
    data class Loading(val message: String) : ConvertUiState()
    data class Success(val savedUri: Uri, val outName: String) : ConvertUiState()
    data class Error(val message: String) : ConvertUiState()
}