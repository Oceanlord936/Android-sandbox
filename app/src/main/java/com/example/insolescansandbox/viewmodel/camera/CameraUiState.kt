package com.example.insolescansandbox.viewmodel.camera


import android.net.Uri

sealed interface CameraUiState {
    data object Idle : CameraUiState
    data class Saved(val uri: Uri) : CameraUiState
    data class Error(val message: String) : CameraUiState
}