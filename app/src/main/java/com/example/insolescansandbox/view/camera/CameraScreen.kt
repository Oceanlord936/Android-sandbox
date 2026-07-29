package com.example.insolescansandbox.view.camera

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.insolescansandbox.viewmodel.camera.CameraUiState
import com.example.insolescansandbox.viewmodel.camera.CameraViewModel

@Composable
fun CameraScreen(
    modifier: Modifier = Modifier,
    viewModel: CameraViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // check state , do we have permission
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    // the actuall request permission
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }



    // Tied to this screen's lifetime via remember - NOT stored in the ViewModel,
    // since it wraps Context/lifecycle-bound camera resources.
    val imageCapture = remember { ImageCapture.Builder().build() }

    Column(modifier = modifier.padding(16.dp)) {
        if (!hasPermission) {
            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                Text("Grant camera permission")
            }
            return@Column //  exit early from a specific lambda column , not entire function
            // so would not render more
        }

        Button(onClick = {
            // when click -> run following :

            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)


            cameraProviderFuture.addListener({

                val cameraProvider = cameraProviderFuture.get()
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    imageCapture
                )

                imageCapture.takePicture(
                    ContextCompat.getMainExecutor(context),
                    object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            // View's job stops at extracting the raw bytes - decoding and
                            // rotating (real CPU work) happens in the ViewModel, off Main.
                            val buffer = image.planes[0].buffer
                            val bytes = ByteArray(buffer.remaining())
                            buffer.get(bytes)
                            val rotationDegrees = image.imageInfo.rotationDegrees
                            image.close()
                            viewModel.onImageCaptured(bytes, rotationDegrees)
                        }

                        override fun onError(exception: ImageCaptureException) {
                            viewModel.onCaptureError(exception.message ?: "Capture failed")
                        }
                    }
                )
            }, ContextCompat.getMainExecutor(context))
        }) {
            Text("Capture Photo")
        }

        when (val state = uiState) {
            is CameraUiState.Idle -> Text("No photo yet")
            is CameraUiState.Error -> Text("Error: ${state.message}")
            is CameraUiState.Captured -> Image(
                bitmap = state.bitmap.asImageBitmap(),
                contentDescription = "Captured photo"
            )
        }
    }
}
