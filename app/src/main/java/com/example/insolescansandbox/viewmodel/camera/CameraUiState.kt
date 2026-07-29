package com.example.insolescansandbox.viewmodel.camera

import android.graphics.Bitmap

sealed interface CameraUiState {
    data object Idle : CameraUiState
    data class Captured(val bitmap: Bitmap) : CameraUiState
    data class Error(val message: String) : CameraUiState
}
