package com.example.insolescansandbox.viewmodel.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CameraViewModel(
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val _uiState = MutableStateFlow<CameraUiState>(CameraUiState.Idle)
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    // The View owns the actual CameraX calls (they need Context/LifecycleOwner,
    // which don't belong in a ViewModel) and hands over the RAW result - the
    // ViewModel owns turning that into a Bitmap, off the main thread, same
    // "repository owns its own main-safety" pattern as PostRepository/TodoRepository.
    fun onImageCaptured(bytes: ByteArray, rotationDegrees: Int) {
        viewModelScope.launch {
            val bitmap = withContext(defaultDispatcher) {
                val rawBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (rotationDegrees != 0) {
                    val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                    Bitmap.createBitmap(
                        rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true
                    )
                } else {
                    rawBitmap
                }
            }
            _uiState.value = CameraUiState.Captured(bitmap)
        }
    }

    fun onCaptureError(message: String) {
        _uiState.value = CameraUiState.Error(message)
    }

    fun reset() {
        _uiState.value = CameraUiState.Idle
    }
}