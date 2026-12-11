package com.auraos.tahir.live

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight Camera2 JPEG frame streamer for Gemini Live Vision ("AURA Eye").
 * Streams ~1 JPEG frame every 1.8s directly over the active Gemini Live WebSocket.
 */
class CameraVisionStreamer(
    private val context: Context,
    private val onJpegFrame: (ByteArray) -> Unit,
    private val onError: (String) -> Unit
) {
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private val isRunning = AtomicBoolean(false)
    private var lastFrameSentMs = 0L

    @SuppressLint("MissingPermission")
    fun start(useFrontCamera: Boolean = false) {
        if (!isRunning.compareAndSet(false, true)) return
        try {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val targetFacing = if (useFrontCamera) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
            val cameraId = manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == targetFacing
            } ?: manager.cameraIdList.firstOrNull()

            if (cameraId == null) {
                isRunning.set(false)
                onError("No camera available on this device.")
                return
            }

            thread = HandlerThread("AuraVisionThread").apply { start() }
            handler = Handler(thread!!.looper)

            imageReader = ImageReader.newInstance(640, 480, ImageFormat.JPEG, 2).apply {
                setOnImageAvailableListener({ reader ->
                    val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                    try {
                        val now = System.currentTimeMillis()
                        if (now - lastFrameSentMs >= 1800L) {
                            lastFrameSentMs = now
                            val buf = image.planes[0].buffer
                            val bytes = ByteArray(buf.remaining())
                            buf.get(bytes)
                            onJpegFrame(bytes)
                        }
                    } finally {
                        image.close()
                    }
                }, handler)
            }

            manager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    val surface = imageReader?.surface ?: return
                    try {
                        @Suppress("DEPRECATION")
                        camera.createCaptureSession(
                            listOf(surface),
                            object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(session: CameraCaptureSession) {
                                    captureSession = session
                                    try {
                                        val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                            addTarget(surface)
                                        }.build()
                                        session.setRepeatingRequest(req, null, handler)
                                    } catch (e: Exception) {
                                        onError("Vision stream failed: ${e.message}")
                                        stop()
                                    }
                                }

                                override fun onConfigureFailed(session: CameraCaptureSession) {
                                    onError("Camera vision configuration failed.")
                                    stop()
                                }
                            },
                            handler
                        )
                    } catch (e: Exception) {
                        onError("Camera session error: ${e.message}")
                        stop()
                    }
                }

                override fun onDisconnected(camera: CameraDevice) {
                    stop()
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    onError("Camera hardware error ($error)")
                    stop()
                }
            }, handler)
        } catch (e: Exception) {
            onError("Could not start camera vision: ${e.message}")
            stop()
        }
    }

    fun stop() {
        isRunning.set(false)
        runCatching { captureSession?.close() }
        captureSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { thread?.quitSafely() }
        thread = null
        handler = null
    }
}
