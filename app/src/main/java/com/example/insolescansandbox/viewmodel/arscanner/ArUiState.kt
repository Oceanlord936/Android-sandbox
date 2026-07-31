package com.example.insolescansandbox.viewmodel.arscanner

sealed interface ArUiState {
    data object Idle : ArUiState
    data class Tracking(val distanceMeters: Float) : ArUiState
    data class Error(val message: String) : ArUiState
}
