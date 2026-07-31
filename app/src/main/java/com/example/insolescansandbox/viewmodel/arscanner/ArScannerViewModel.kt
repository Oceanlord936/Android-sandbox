package com.example.insolescansandbox.viewmodel.arscanner

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.insolescansandbox.model.photo.PhotoRepository
import com.example.insolescansandbox.view.arscanner.DomeCoverageState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ArScannerViewModel @Inject constructor(
    private val photoRepository: PhotoRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<ArUiState>(ArUiState.Idle)
    val uiState: StateFlow<ArUiState> = _uiState.asStateFlow()

    private val _debugStatus = MutableStateFlow("")
    val debugStatus: StateFlow<String> = _debugStatus.asStateFlow()

    private val _coverageState = MutableStateFlow<DomeCoverageState?>(null)
    val coverageState: StateFlow<DomeCoverageState?> = _coverageState.asStateFlow()

    private val _photosSaved = MutableStateFlow(0)
    val photosSaved: StateFlow<Int> = _photosSaved.asStateFlow()

    fun onDebugStatus(status: String) {
        _debugStatus.value = status
    }

    fun onCoverageChanged(state: DomeCoverageState) {
        _coverageState.value = state
    }

    // Called directly from ArDistanceRenderer.onDrawFrame, which runs on the GL
    // thread, not main - no viewModelScope.launch needed here since there's no
    // suspend work, just a plain state assignment. MutableStateFlow.value is
    // thread-safe on its own, same reasoning as collectAsStateWithLifecycle relying
    // on StateFlow's own thread-safety rather than needing an explicit dispatcher hop

    fun onDistanceUpdated(distanceMeters: Float) {
        _uiState.value = ArUiState.Tracking(distanceMeters)
    }

    fun onError(message: String) {
        _uiState.value = ArUiState.Error(message)
    }

    fun reset() {
        _uiState.value = ArUiState.Idle
    }

    // The View (CameraX, in ArScannerScreen) already saved the full-resolution
    // photo to MediaStore and hands over the resulting Uri - same "View owns
    // Context-dependent capture, ViewModel logs the result" split as CameraScreen.
    fun onHighResPhotoSaved(uri: Uri) {
        viewModelScope.launch {
            photoRepository.recordCapture(uri)
            _photosSaved.value = _photosSaved.value + 1
        }
    }
}
