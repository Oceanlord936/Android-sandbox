package com.example.insolescansandbox.view.camera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.insolescansandbox.viewmodel.camera.CameraUiState
import com.example.insolescansandbox.viewmodel.camera.CameraViewModel



@Composable
fun CameraScreen(
    modifier: Modifier = Modifier,
    viewModel: CameraViewModel = hiltViewModel() // use hilt inject
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val previewView = remember { PreviewView(context) }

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

        // Bind Preview + ImageCapture once, as soon as permission exists - independent
        // of the button. DisposableEffect (not LaunchedEffect) because binding a camera
        // is a resource that needs an explicit matching unbind, not just a coroutine to cancel.
        DisposableEffect(lifecycleOwner) {

            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                cameraProvider.unbindAll()

                // actually open the camera ---------

                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture
                )


            }, ContextCompat.getMainExecutor(context))

            onDispose {
                // Guard against .get() blocking on a future that hasn't resolved yet
                // if this composable is torn down almost immediately after binding.
                if (cameraProviderFuture.isDone) {
                    cameraProviderFuture.get().unbindAll()
                }
            }
        }

        // Live viewfinder -> use previewView as bridge to pass to compoenet
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxWidth().height(400.dp)
        )

        Button(onClick = {
            // MediaStore.MediaColumns.RELATIVE_PATH only exists on API 29+ (scoped storage) -
            // inserting with it below API 29 can throw IllegalArgumentException.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                viewModel.onCaptureError("Saving photos requires Android 10 (API 29) or higher")
                return@Button
            }

            val name = "InsoleScan_${System.currentTimeMillis()}.jpg"
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/InsoleScan")
            }
            val outputOptions = ImageCapture.OutputFileOptions.Builder(
                context.contentResolver,
                // here we determin where to save the photo -> EXTERNAL_CONTENT_URI
                // means it will be public , phone gallery can see it , other file app as well 
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            ).build()

            // Camera is already bound (see DisposableEffect above) - this call only
            // captures + writes the file, CameraX handles the byte pipeline internally.
            imageCapture.takePicture(
                outputOptions,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        val savedUri = output.savedUri
                        if (savedUri != null) {
                            viewModel.onPhotoSaved(savedUri)
                        } else {
                            viewModel.onCaptureError("Saved but no URI returned")
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        viewModel.onCaptureError(exception.message ?: "Capture failed")
                    }
                }
            )
        }) {
            Text("Capture Photo")
        }

        when (val state = uiState) {
            is CameraUiState.Idle -> Text("No photo yet")
            is CameraUiState.Error -> Text("Error: ${state.message}")
            is CameraUiState.Saved -> Text("Saved: ${state.uri}")
        }
    }
}
