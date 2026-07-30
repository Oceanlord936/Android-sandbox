package com.example.insolescansandbox.viewmodel.camera


import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.insolescansandbox.model.photo.PhotoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CameraViewModel @Inject constructor(
    private val repository: PhotoRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<CameraUiState>(CameraUiState.Idle)
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    // The View owns the actual CameraX + MediaStore write (Context-dependent) and hands
    // over the already-saved Uri; the ViewModel just logs it via the repository and
    // reflects success/failure in uiState.
    fun onPhotoSaved(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = try {

                // save to db the uri
                repository.recordCapture(uri)
                CameraUiState.Saved(uri)
            } catch (e: Exception) {
                CameraUiState.Error(e.message ?: "Failed to record capture")
            }
        }
    }

    fun onCaptureError(message: String) {
        _uiState.value = CameraUiState.Error(message)
    }

    fun reset() {
        _uiState.value = CameraUiState.Idle
    }
}