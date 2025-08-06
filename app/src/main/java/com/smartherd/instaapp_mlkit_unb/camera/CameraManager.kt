package com.smartherd.instaapp_mlkit_unb.camera

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.*
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import androidx.annotation.RequiresPermission
import com.smartherd.instaapp_mlkit_unb.ml.FaceDetector
import com.smartherd.instaapp_mlkit_unb.utils.ImageUtils

class CameraManager(
    private val context: Context,
    private val textureView: TextureView,
    private val faceDetector: FaceDetector
) {
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var bgThread: HandlerThread? = null
    private var bgHandler: Handler? = null
    private lateinit var imageReader: ImageReader

    fun startBackgroundThread() {
        bgThread = HandlerThread("CameraBG").apply { start() }
        bgHandler = Handler(bgThread!!.looper)
    }

    fun stopBackgroundThread() {
        bgThread?.quitSafely()
        bgThread?.join()
        bgThread = null
        bgHandler = null
    }

    @SuppressLint("MissingPermission")
    fun openCamera() {
        if (textureView.isAvailable) {
            setupSession()
        } else {
            textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(
                    surface: android.graphics.SurfaceTexture,
                    width: Int,
                    height: Int
                ) {
                    setupSession()
                }

                override fun onSurfaceTextureSizeChanged(
                    surface: android.graphics.SurfaceTexture,
                    width: Int,
                    height: Int
                ) = Unit

                override fun onSurfaceTextureDestroyed(surface: android.graphics.SurfaceTexture): Boolean = true

                override fun onSurfaceTextureUpdated(surface: android.graphics.SurfaceTexture) = Unit
            }
        }
    }

    @RequiresPermission(Manifest.permission.CAMERA)
    private fun setupSession() {
        val mgr = context.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
        val camId = mgr.cameraIdList.firstOrNull {
            mgr.getCameraCharacteristics(it)[CameraCharacteristics.LENS_FACING] ==
                    CameraCharacteristics.LENS_FACING_FRONT
        } ?: return

        mgr.openCamera(camId, object : CameraDevice.StateCallback() {
            override fun onOpened(dev: CameraDevice) {
                cameraDevice = dev; createCaptureSession()
            }
            override fun onDisconnected(dev: CameraDevice) {
                dev.close(); cameraDevice = null
            }
            override fun onError(dev: CameraDevice, err: Int) {
                dev.close(); cameraDevice = null
            }
        }, bgHandler)
    }

    private fun createCaptureSession() {
        // previewSize constant
        val previewSize = android.util.Size(640, 480)
        textureView.surfaceTexture?.setDefaultBufferSize(previewSize.width, previewSize.height)
        val previewSurface = Surface(textureView.surfaceTexture)

        imageReader = ImageReader.newInstance(
            previewSize.width, previewSize.height,
            ImageFormat.YUV_420_888, 2
        ).apply {
            setOnImageAvailableListener({ reader ->
                val img = reader.acquireLatestImage() ?: return@setOnImageAvailableListener

                // Convert full YUV → RGB
                val bmp = ImageUtils.yuv420ToRgbBitmap(img)
                img.close()

                // Send to detector
                faceDetector.processBitmap(bmp)
            }, bgHandler)
        }

        cameraDevice?.createCaptureSession(
            listOf(previewSurface, imageReader.surface),
            object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    captureSession = session
                    val req = cameraDevice!!.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                        addTarget(previewSurface)
                        addTarget(imageReader.surface)
                    }.build()
                    session.setRepeatingRequest(req, null, bgHandler)
                }
                override fun onConfigureFailed(session: CameraCaptureSession) = Unit
            },
            bgHandler
        )
    }

    fun closeCamera() {
        captureSession?.close()
        cameraDevice?.close()
        if (::imageReader.isInitialized) imageReader.close()
    }
}
