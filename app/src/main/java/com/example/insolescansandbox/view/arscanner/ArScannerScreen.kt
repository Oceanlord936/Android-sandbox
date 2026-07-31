package com.example.insolescansandbox.view.arscanner

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.pm.PackageManager
import android.opengl.GLSurfaceView
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlin.math.cos
import kotlin.math.sin
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.insolescansandbox.view.arscanner.samplerender.SampleRender
import com.example.insolescansandbox.viewmodel.arscanner.ArUiState
import com.example.insolescansandbox.viewmodel.arscanner.ArScannerViewModel

@Composable
fun ArScannerScreen(
    modifier: Modifier = Modifier,
    viewModel: ArScannerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val activity = context as Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val debugStatus by viewModel.debugStatus.collectAsStateWithLifecycle()
    val coverageState by viewModel.coverageState.collectAsStateWithLifecycle()
    val photosSaved by viewModel.photosSaved.collectAsStateWithLifecycle()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    val arSessionHelper = remember { ArSessionLifecycleHelper(activity) }
    // Reused for every high-res capture - CameraX briefly borrows the camera
    // while ARCore's session is paused, one shot at a time.
    val highResImageCapture = remember { ImageCapture.Builder().build() }

    fun captureHighResPhoto(renderer: ArDistanceRenderer) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(
                lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, highResImageCapture
            )

            val name = "InsoleScanAR_${System.currentTimeMillis()}.jpg"
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/InsoleScanAR")
            }
            val outputOptions = ImageCapture.OutputFileOptions.Builder(
                context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues
            ).build()

            highResImageCapture.takePicture(
                outputOptions,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        cameraProvider.unbindAll()
                        val savedUri = output.savedUri
                        if (savedUri != null) {
                            viewModel.onHighResPhotoSaved(savedUri)
                        } else {
                            viewModel.onError("Saved but no URI returned")
                        }
                        renderer.onHighResCaptureFinished()
                    }

                    override fun onError(exception: ImageCaptureException) {
                        cameraProvider.unbindAll()
                        viewModel.onError(exception.message ?: "High-res capture failed")
                        renderer.onHighResCaptureFinished()
                    }
                }
            )
        }, ContextCompat.getMainExecutor(context))
    }

    val renderer = remember {
        ArDistanceRenderer(arSessionHelper, context).apply {
            onDistanceUpdated = { distance -> viewModel.onDistanceUpdated(distance) }
            onError = { message -> viewModel.onError(message) }
            onDebugStatus = { status -> viewModel.onDebugStatus(status) }
            onCoverageChanged = { coverage -> viewModel.onCoverageChanged(coverage) }
        }
    }
    renderer.onHighResCaptureRequested = {
        // Fires on the GL thread, but CameraX's bindToLifecycle must run on
        // main - post it over rather than calling directly.
        ContextCompat.getMainExecutor(context).execute { captureHighResPhoto(renderer) }
    }
    // SampleRender's constructor configures the GLSurfaceView itself (EGL context
    // version, config, render mode) and wires `renderer` in as its callback target -
    // we don't call setEGLContextClientVersion/setRenderer ourselves anymore.
    val glSurfaceView = remember { GLSurfaceView(context) }
    remember { SampleRender(glSurfaceView, renderer, context.assets) }

    Column(modifier = modifier.padding(16.dp)) {
        if (!hasPermission) {
            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                Text("Grant camera permission")
            }
            return@Column
        }

        // Two independent things need to track the lifecycle here: the ARCore
        // session itself (arSessionHelper, a DefaultLifecycleObserver already),
        // and the GLSurfaceView's own render thread (needs onResume/onPause
        // called directly - it isn't a DefaultLifecycleObserver on its own).
        DisposableEffect(lifecycleOwner) {
            val glSurfaceViewObserver = object : DefaultLifecycleObserver {
                override fun onResume(owner: LifecycleOwner) = glSurfaceView.onResume()
                override fun onPause(owner: LifecycleOwner) = glSurfaceView.onPause()
            }
            lifecycleOwner.lifecycle.addObserver(arSessionHelper)
            lifecycleOwner.lifecycle.addObserver(glSurfaceViewObserver)
            lifecycleOwner.lifecycle.addObserver(renderer)

            onDispose {
                lifecycleOwner.lifecycle.removeObserver(arSessionHelper)
                lifecycleOwner.lifecycle.removeObserver(glSurfaceViewObserver)
                lifecycleOwner.lifecycle.removeObserver(renderer)
            }
        }

        Box {
            AndroidView(
                factory = { glSurfaceView },
                modifier = Modifier.fillMaxWidth().height(400.dp)
            )

            // Big HUD-style prompt overlaid directly on the camera view - the
            // whole point is to be readable at a glance without looking away
            // from where you're pointing the phone. A progress bar appears
            // specifically during the 2-second hold, so "wait, don't move" is
            // unambiguous.
            coverageState?.let { coverage ->
                Column(
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = coverage.promptText,
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    if (coverage.isHolding) {
                        Box(
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .fillMaxWidth(0.6f)
                                .height(10.dp)
                                .background(Color.DarkGray)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(coverage.holdProgress)
                                    .height(10.dp)
                                    .background(Color(0xFFFF8800))
                            )
                        }
                    }
                    // Plain-text angle guidance instead of a spatial arrow - a
                    // flat on-screen arrow can't convey which way to physically
                    // walk around a 3D object, this just says which style of
                    // movement the current ring needs.
                    coverage.targetTiltBinIndex?.let { ring ->
                        Text(
                            text = if (ring == 0) {
                                "Inner circle: keep a shallow angle, mostly overhead"
                            } else {
                                "Outer circle: use a wider angle, walk a bigger loop"
                            },
                            color = Color.White,
                            fontSize = 16.sp,
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .background(Color.Black.copy(alpha = 0.6f))
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                // Distance-matching circles: fixed white ring is the target size,
                // colored ring grows/shrinks live - match the two to be at the
                // right distance, same idea as a camera framing guide.
                DistanceMatchIndicator(
                    sizeRatio = coverage.distanceSizeRatio,
                    modifier = Modifier.align(Alignment.Center).size(140.dp)
                )
            }
        }

        Button(onClick = { renderer.placeAnchorRequested = true }) {
            Text("Place Anchor")
        }
        Button(onClick = { renderer.startScanRequested = true }) {
            Text("Start Scan")
        }

        Text(debugStatus)
        Text("Photos saved: $photosSaved")

        when (val state = uiState) {
            is ArUiState.Idle -> Text("No anchor placed yet")
            is ArUiState.Tracking -> Text("Distance: %.2f m".format(state.distanceMeters))
            is ArUiState.Error -> Text("Error: ${state.message}")
        }

        // Debug-only dome coverage indicator - not meant to ship, just to see the
        // coverage-tracking logic working. Drawn as a compass viewed from above
        // the dome: center = straight overhead, edge = max tilt, angle around =
        // azimuth - so the picture matches the real direction you need to move.
        coverageState?.let { coverage ->
            Text(
                "Coverage: ${coverage.coveragePercent}%" +
                    if (coverage.goalReached) {
                        " - goal reached, keep scanning if you want more"
                    } else {
                        " - keep walking around to cover more"
                    }
            )
            DomeCoverageCanvas(coverage, modifier = Modifier.size(200.dp).padding(8.dp))
        }
    }
}

@Composable
private fun DomeCoverageCanvas(coverage: DomeCoverageState, modifier: Modifier = Modifier) {
    val azimuthBins = coverage.visitedGrid.size
    val tiltBins = coverage.visitedGrid.firstOrNull()?.size ?: 0
    if (azimuthBins == 0 || tiltBins == 0) return

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxRadius = minOf(size.width, size.height) / 2f * 0.9f
        val ringThickness = maxRadius / tiltBins
        val azimuthStep = 360f / azimuthBins

        // -90 rotates so azimuth 0 points "up" on screen instead of Canvas's
        // default 3-o'clock zero - purely cosmetic, matches the live dot below.
        for (azimuthIndex in 0 until azimuthBins) {
            for (tiltIndex in 0 until tiltBins) {
                val ringRadius = ringThickness * (tiltIndex + 0.5f)
                val startAngle = azimuthIndex * azimuthStep - 90f
                val color = if (coverage.visitedGrid[azimuthIndex][tiltIndex]) {
                    Color(0xFFFF8800)
                } else {
                    Color.DarkGray
                }
                drawArc(
                    color = color,
                    startAngle = startAngle,
                    sweepAngle = azimuthStep - 2f, // small gap between wedges
                    useCenter = false,
                    topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                    size = Size(ringRadius * 2, ringRadius * 2),
                    style = Stroke(width = ringThickness - 2.dp.toPx())
                )
            }
        }

        // Live position - the fix for "which direction is still guessing":
        // watch this dot, aim it at the nearest dark wedge.
        val dotAngleRad = Math.toRadians((coverage.currentAzimuthDeg - 90).toDouble())
        val dotRadius = maxRadius * (coverage.currentTiltDeg / coverage.maxTiltDegrees).coerceIn(0f, 1f)
        val dotCenter = Offset(
            center.x + dotRadius * cos(dotAngleRad).toFloat(),
            center.y + dotRadius * sin(dotAngleRad).toFloat()
        )

        // Line + marker pointing at the nearest uncovered cell in the current
        // ring being worked (inner ring first, then outer) - an explicit "move
        // here next" instead of reading text and guessing.
        val targetAz = coverage.targetAzimuthDeg
        val targetRing = coverage.targetTiltBinIndex
        if (targetAz != null && targetRing != null) {
            val targetRadius = ringThickness * (targetRing + 0.5f)
            val targetAngleRad = Math.toRadians((targetAz - 90).toDouble())
            val targetPoint = Offset(
                center.x + targetRadius * cos(targetAngleRad).toFloat(),
                center.y + targetRadius * sin(targetAngleRad).toFloat()
            )
            drawLine(
                color = Color.Yellow,
                start = dotCenter,
                end = targetPoint,
                strokeWidth = 3.dp.toPx()
            )
            drawCircle(
                color = Color.Yellow,
                radius = 7.dp.toPx(),
                center = targetPoint,
                style = Stroke(width = 2.dp.toPx())
            )
        }

        drawCircle(color = Color.Red, radius = 8.dp.toPx(), center = dotCenter)
    }
}

@Composable
private fun DistanceMatchIndicator(sizeRatio: Float, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val referenceRadius = minOf(size.width, size.height) / 2f * 0.6f
        val liveRadius = (referenceRadius * sizeRatio).coerceIn(referenceRadius * 0.35f, referenceRadius * 2.5f)
        val matched = kotlin.math.abs(sizeRatio - 1f) < 0.08f

        // Fixed target size - match the live ring to this one.
        drawCircle(
            color = Color.White.copy(alpha = 0.8f),
            radius = referenceRadius,
            center = center,
            style = Stroke(width = 3.dp.toPx())
        )
        // Live size - grows when too close, shrinks when too far.
        drawCircle(
            color = if (matched) Color(0xFF33CC33) else Color(0xFFFF8800),
            radius = liveRadius,
            center = center,
            style = Stroke(width = 4.dp.toPx())
        )
    }
}