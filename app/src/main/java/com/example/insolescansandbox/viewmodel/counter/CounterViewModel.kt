package com.example.insolescansandbox.viewmodel.counter

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class CounterViewModel : ViewModel() {

    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count.asStateFlow()

    private val _status = MutableStateFlow("idle")
    val status: StateFlow<String> = _status.asStateFlow()

    fun increment() {
        _count.value = _count.value + 1
    }

    fun reset() {
        _count.value = 0
    }

    // BAD: suspend does NOT protect you from genuinely blocking code inside it.
    // This freezes the WHOLE app (every screen, every button) for 3 seconds.
    // The compiler does not warn or error on this.
    fun freezeUiBad() {
        viewModelScope.launch {
            _status.value = "blocking..."
            Thread.sleep(3000)
            _status.value = "done blocking"
        }
    }

    // GOOD: delay() suspends without blocking the thread.
    // Try tapping "Count Up" while this runs - it responds instantly.
    fun waitGood() {
        viewModelScope.launch {
            _status.value = "delaying..."
            delay(3000)
            _status.value = "done delaying"
        }
    }

    // FIXED: same Thread.sleep(), but explicitly moved off the current
    // dispatcher (Main) onto Dispatchers.IO. Still a real blocking call -
    // now it just blocks an IO-pool thread instead of the UI thread.
    // "suspend" didn't fix this; withContext(Dispatchers.IO) did.
    fun freezeUiFixed() {
        viewModelScope.launch {
            _status.value = "blocking (fixed)..."
            withContext(Dispatchers.IO) {
                Thread.sleep(3000)
            }
            _status.value = "done blocking (fixed)"
        }
    }
}
