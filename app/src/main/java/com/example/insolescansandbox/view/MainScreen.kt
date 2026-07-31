package com.example.insolescansandbox.view

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.insolescansandbox.view.arscanner.ArScannerScreen
// import com.example.insolescansandbox.view.camera.CameraScreen
// import com.example.insolescansandbox.view.counter.CounterScreen
// import com.example.insolescansandbox.view.posts.PostsScreen
// import com.example.insolescansandbox.view.todos.TodosScreen

@Composable
fun MainScreen() {
    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            // 1
            // CounterScreen()

            // 2
            // HorizontalDivider()
            // Box(modifier = Modifier.fillMaxWidth().height(300.dp)) {
            //     PostsScreen()
            // }

            //3
            // HorizontalDivider()
            // Box(modifier = Modifier.fillMaxWidth().height(300.dp)) {
            //     TodosScreen()
            // }

            // =========================
            // cameraX
            // CameraScreen()

            // =========================
            // ARCore - bare-minimum distance-to-anchor test
            ArScannerScreen()
        }
    }
}