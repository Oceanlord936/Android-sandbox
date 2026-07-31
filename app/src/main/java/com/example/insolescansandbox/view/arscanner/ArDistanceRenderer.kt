package com.example.insolescansandbox.view.arscanner

import android.content.Context
import android.opengl.Matrix
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.example.insolescansandbox.view.arscanner.helpers.DisplayRotationHelper
import com.example.insolescansandbox.view.arscanner.samplerender.IndexBuffer
import com.example.insolescansandbox.view.arscanner.samplerender.Mesh
import com.example.insolescansandbox.view.arscanner.samplerender.SampleRender
import com.example.insolescansandbox.view.arscanner.samplerender.Shader
import com.example.insolescansandbox.view.arscanner.samplerender.VertexBuffer
import com.example.insolescansandbox.view.arscanner.samplerender.arcore.BackgroundRenderer
import com.google.ar.core.Anchor
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

// Implements SampleRender.Renderer (Google's own thin wrapper around
// GLSurfaceView.Renderer, reused as-is from the official sample) rather than
// GLSurfaceView.Renderer directly - this is what lets BackgroundRenderer handle
// all the camera-feed drawing and texture setup that we previously hand-rolled
// with raw GLES20 calls. Also implements DefaultLifecycleObserver, matching the
// official HelloArRenderer, purely to drive DisplayRotationHelper's onResume/onPause.
class ArDistanceRenderer(
    private val arSessionHelper: ArSessionLifecycleHelper,
    context: Context
) : SampleRender.Renderer, DefaultLifecycleObserver {

    companion object {
        private const val Z_NEAR = 0.1f
        private const val Z_FAR = 100f

        // Small flat box sitting on top of the anchor's origin: 10cm x 10cm
        // footprint, 2cm tall - a visible marker, not just a numeric distance.
        private const val HALF_WIDTH = 0.05f
        private const val HEIGHT = 0.02f
    }

    @Volatile
    var placeAnchorRequested = false

    // Separate from placeAnchorRequested - lets the user walk to whatever
    // distance feels comfortable to orbit at BEFORE that distance gets locked
    // in as the scan's target radius, instead of it being whatever distance
    // they happened to be standing at the instant they placed the anchor.
    @Volatile
    var startScanRequested = false

    var onDistanceUpdated: ((Float) -> Unit)? = null
    var onError: ((String) -> Unit)? = null
    var onDebugStatus: ((String) -> Unit)? = null
    var onCoverageChanged: ((DomeCoverageState) -> Unit)? = null
    // Fired after pausing the AR session, so the caller can safely open the
    // same physical camera via CameraX for one full-resolution still. MUST
    // call onHighResCaptureFinished() when done (success or failure) to
    // resume AR tracking - onDrawFrame stops doing AR work until then.
    var onHighResCaptureRequested: (() -> Unit)? = null

    // Skips all AR session work while true - set right before handing the
    // camera off to CameraX, cleared by onHighResCaptureFinished().
    @Volatile
    private var capturePaused = false

    private lateinit var backgroundRenderer: BackgroundRenderer
    private lateinit var markerMesh: Mesh
    private lateinit var markerShader: Shader

    private var hasSetTextureNames = false
    private var surfaceWidth = 0
    private var surfaceHeight = 0

    // Without this, ARCore never learns the display's rotation/size, which left
    // BackgroundRenderer computing degenerate texture coordinates - the actual
    // cause of the flat solid-color background instead of a real camera image.
    private val displayRotationHelper = DisplayRotationHelper(context)

    private var anchor: Anchor? = null
    private var baselineDistance: Float? = null
    // Fresh tracker per anchor - coverage is relative to whichever anchor is
    // currently placed, replaced entirely when a new one is placed.
    private var domeCoverageTracker = DomeCoverageTracker()

    // Reused every frame to avoid allocating a new FloatArray per draw call.
    private val modelMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val projectionMatrix = FloatArray(16)
    private val modelViewMatrix = FloatArray(16)
    private val modelViewProjectionMatrix = FloatArray(16)

    override fun onResume(owner: LifecycleOwner) = displayRotationHelper.onResume()
    override fun onPause(owner: LifecycleOwner) = displayRotationHelper.onPause()

    override fun onSurfaceCreated(render: SampleRender) {
        backgroundRenderer = BackgroundRenderer(render)
        // false = plain camera feed shader, not the depth-visualization one -
        // this is what actually loads shaders/background_show_camera.vert/.frag.
        backgroundRenderer.setUseDepthVisualization(render, false)
        hasSetTextureNames = false

        markerMesh = createBoxMesh(render)
        markerShader = Shader.createFromAssets(
            render, "shaders/flat_color.vert", "shaders/flat_color.frag", /*defines=*/ null
        ).setVec4("u_Color", floatArrayOf(1.0f, 0.55f, 0.0f, 1.0f)) // opaque orange
    }

    override fun onSurfaceChanged(render: SampleRender, width: Int, height: Int) {
        surfaceWidth = width
        surfaceHeight = height
        displayRotationHelper.onSurfaceChanged(width, height)
    }

    // Called by the Screen once its CameraX capture attempt finishes (success
    // or failure) - hands the camera back to ARCore and lets onDrawFrame
    // resume normal work.
    fun onHighResCaptureFinished() {
        try {
            arSessionHelper.session?.resume()
        } catch (e: CameraNotAvailableException) {
            onError?.invoke("Could not resume AR tracking: ${e.message}")
        }
        capturePaused = false
    }

    override fun onDrawFrame(render: SampleRender) {
        if (capturePaused) return
        val session = arSessionHelper.session ?: return

        if (!hasSetTextureNames) {
            session.setCameraTextureNames(intArrayOf(backgroundRenderer.cameraColorTexture.textureId))
            hasSetTextureNames = true
        }

        // Must run before session.update() every frame - pushes any pending
        // rotation/size change into the session via session.setDisplayGeometry(...).
        displayRotationHelper.updateSessionIfNeeded(session)

        val frame = try {
            session.update()
        } catch (e: CameraNotAvailableException) {
            onError?.invoke(e.message ?: "Camera not available")
            return
        }

        val camera = frame.camera

        // Must be called every frame before drawBackground - keeps the camera
        // image's texture coordinates correct as device rotation/size changes.
        backgroundRenderer.updateDisplayGeometry(frame)
        if (frame.timestamp != 0L) {
            backgroundRenderer.drawBackground(render)
        }

        val trackingText = when (camera.trackingState) {
            TrackingState.TRACKING -> "Tracking OK"
            TrackingState.PAUSED -> "Tracking paused (${camera.trackingFailureReason})"
            TrackingState.STOPPED -> "Tracking stopped"
        }
        val planeCount = session.getAllTrackables(Plane::class.java)
            .count { it.trackingState == TrackingState.TRACKING }
        onDebugStatus?.invoke("$trackingText | Planes detected: $planeCount")

        if (placeAnchorRequested) {
            placeAnchorRequested = false
            val hitResult = frame.hitTest(surfaceWidth / 2f, surfaceHeight / 2f)
                .firstOrNull { hit ->
                    val trackable = hit.trackable
                    trackable is Plane && trackable.isPoseInPolygon(hit.hitPose)
                }
            if (hitResult != null) {
                anchor = hitResult.createAnchor()
                // Placing a (possibly new) anchor always clears any previous
                // baseline/scan-in-progress - Start Scan must be tapped again.
                baselineDistance = null
            } else {
                onError?.invoke("No surface detected at screen center - point at a flat surface and try again")
            }
        }

        val currentAnchor = anchor ?: return

        if (currentAnchor.trackingState == TrackingState.TRACKING &&
            camera.trackingState == TrackingState.TRACKING
        ) {
            currentAnchor.pose.toMatrix(modelMatrix, 0)
            camera.getViewMatrix(viewMatrix, 0)
            camera.getProjectionMatrix(projectionMatrix, 0, Z_NEAR, Z_FAR)
            Matrix.multiplyMM(modelViewMatrix, 0, viewMatrix, 0, modelMatrix, 0)
            Matrix.multiplyMM(modelViewProjectionMatrix, 0, projectionMatrix, 0, modelViewMatrix, 0)
            markerShader.setMat4("u_ModelViewProjection", modelViewProjectionMatrix)
            render.draw(markerMesh, markerShader)
        }

        if (startScanRequested) {
            startScanRequested = false
            baselineDistance = distanceBetween(camera.pose, currentAnchor.pose)
            domeCoverageTracker = DomeCoverageTracker()
        }

        val baseline = baselineDistance ?: run {
            onDebugStatus?.invoke("Anchor placed - walk to a comfortable distance, then tap Start Scan")
            return
        }

        val currentDistance = distanceBetween(camera.pose, currentAnchor.pose)
        onDistanceUpdated?.invoke(abs(currentDistance - baseline))

        val coverageState = domeCoverageTracker.update(
            cameraX = camera.pose.tx(), cameraY = camera.pose.ty(), cameraZ = camera.pose.tz(),
            anchorX = currentAnchor.pose.tx(), anchorY = currentAnchor.pose.ty(), anchorZ = currentAnchor.pose.tz(),
            currentDistance = currentDistance,
            baselineDistance = baseline
        )
        onCoverageChanged?.invoke(coverageState)

        // Fires exactly on the frame a NEW cell finishes its 2-second hold.
        // session.pause() is synchronous - by the time onHighResCaptureRequested
        // fires, the camera device is already free for CameraX to open.
        if (coverageState.justCovered) {
            capturePaused = true
            session.pause()
            onHighResCaptureRequested?.invoke()
        }
    }

    private fun distanceBetween(a: Pose, b: Pose): Float {
        val dx = a.tx() - b.tx()
        val dy = a.ty() - b.ty()
        val dz = a.tz() - b.tz()
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    // Box local space: sits ON TOP of the anchor's origin (y from 0 to HEIGHT),
    // not centered through it, so it visually reads as "resting on the surface."
    private fun createBoxMesh(render: SampleRender): Mesh {
        val hw = HALF_WIDTH
        val h = HEIGHT
        val vertices = floatArrayOf(
            -hw, 0f, -hw,   hw, 0f, -hw,   hw, 0f, hw,   -hw, 0f, hw,   // bottom (0-3)
            -hw, h, -hw,    hw, h, -hw,    hw, h, hw,    -hw, h, hw     // top (4-7)
        )
        val indices = intArrayOf(
            0, 2, 1, 0, 3, 2,   // bottom
            4, 5, 6, 4, 6, 7,   // top
            0, 1, 5, 0, 5, 4,   // front
            2, 3, 7, 2, 7, 6,   // back
            1, 2, 6, 1, 6, 5,   // right
            3, 0, 4, 3, 4, 7    // left
        )

        val vertexBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(vertices); rewind() }
        val indexBuffer = ByteBuffer.allocateDirect(indices.size * 4)
            .order(ByteOrder.nativeOrder()).asIntBuffer().apply { put(indices); rewind() }

        val vb = VertexBuffer(render, 3, vertexBuffer)
        val ib = IndexBuffer(render, indexBuffer)
        return Mesh(render, Mesh.PrimitiveMode.TRIANGLES, ib, arrayOf(vb))
    }
}
