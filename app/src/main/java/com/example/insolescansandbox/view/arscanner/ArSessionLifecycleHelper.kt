package com.example.insolescansandbox.view.arscanner

import android.app.Activity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.ar.core.ArCoreApk
import com.google.ar.core.CameraConfig
import com.google.ar.core.CameraConfigFilter
import com.google.ar.core.Session
import com.google.ar.core.exceptions.CameraNotAvailableException
import java.util.EnumSet

// Assumes CAMERA permission is already granted
// this class only handles ARCore's own Google Play Services  install + session
// lifecycle, not runtime premission

class ArSessionLifecycleHelper(
    private val activity: Activity
) : DefaultLifecycleObserver {

    private var installRequested = false // for google play insall request hold initallize as false
    var session: Session? = null
        private set //  overrides just the setter 's visibility to private
    // getter still public . only apply to sessoin in the previous line

    // this make it read only
    // when call: .pause()  .close() these are considered read only method


    var exceptionCallback: ((Exception) -> Unit)? = null // the Exception will be catched


    private fun tryCreateSession(): Session? {
        return try {
            // Google Play Services for AR   is a separate installable component
            // if it's triggers an install prompt and returns null

            // will call this again on the next onResume once install finishes
            when (ArCoreApk.getInstance().requestInstall(activity, !installRequested)!!) {
                ArCoreApk.InstallStatus.INSTALL_REQUESTED -> {
                    installRequested = true
                    return null
                }
                ArCoreApk.InstallStatus.INSTALLED -> {
                    // already installed, nothing to do
                }
            }
            Session(activity).also { session -> useHighestResolutionCameraConfig(session) }
        } catch (e: Exception) {
            exceptionCallback?.invoke(e)
            null
        }
    }

    // acquireCameraImage() returns whatever resolution ARCore's tracking camera
    // stream happens to be running at (chosen for real-time 30/60fps tracking
    // performance, not photo quality) unless told otherwise - this picks the
    // highest-resolution CPU-image config ARCore actually offers. Still capped
    // well below the sensor's true max resolution, since ARCore needs this same
    // image for its own per-frame processing too.
    private fun useHighestResolutionCameraConfig(session: Session) {
        val filter = CameraConfigFilter(session)
            .setTargetFps(EnumSet.of(CameraConfig.TargetFps.TARGET_FPS_30, CameraConfig.TargetFps.TARGET_FPS_60))
        val configs = session.getSupportedCameraConfigs(filter)
        val highestResolutionConfig = configs.maxByOrNull { it.imageSize.width * it.imageSize.height }
        if (highestResolutionConfig != null) {
            session.setCameraConfig(highestResolutionConfig)
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        val session = this.session ?: tryCreateSession() ?: return
        try {
            session.resume()
            this.session = session
        } catch (e: CameraNotAvailableException) {
            exceptionCallback?.invoke(e)
        }
    }

    override fun onPause(owner: LifecycleOwner) {
        session?.pause()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        // Explicitly close to release native resources
        // same as
        // CameraScreen's cameraProvider.unbindAll() in onDispos
        session?.close()
        session = null
    }
}