package com.smartherd.instaapp_mlkit_unb.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.util.Size
import android.widget.Toast
import android.view.TextureView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.smartherd.instaapp_mlkit_unb.R
import com.smartherd.instaapp_mlkit_unb.camera.CameraManager
import com.smartherd.instaapp_mlkit_unb.ml.FaceDetector

class MainActivity : AppCompatActivity() {

    private lateinit var textureView: TextureView
    private lateinit var boundingBoxOverlay: BoundingBoxOverlay
    private lateinit var faceDetector: FaceDetector
    private lateinit var cameraManager: CameraManager

    companion object {
        private const val CAMERA_PERMISSION_REQUEST_CODE = 101
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        textureView = findViewById(R.id.texture_view)
        boundingBoxOverlay = findViewById(R.id.bounding_box_overlay)

        // Request permission if not already granted
        if (!isCameraPermissionGranted()) {
            requestCameraPermission()
        }

        // Wait for TextureView layout, then init detector & camera
//        textureView.post {
//            val outputSize = Size(textureView.width, textureView.height)
//            faceDetector = FaceDetector(
//                context = this,
//                outputSize = outputSize
//            ) { faces ->
//                runOnUiThread {
//                    boundingBoxOverlay.setBoundingBoxes(faces)
//                }
//            }

        textureView.post {
            val w = textureView.width
            val h = textureView.height
            Log.d("MainActivity", "TextureView size: ${w}x${h}")
            val outputSize = Size(w, h)

            faceDetector = FaceDetector(
                context = this,
                outputSize = outputSize
            ) { faces ->
                runOnUiThread {
                    boundingBoxOverlay.setBoundingBoxes(faces)
                }
            }


            cameraManager = CameraManager(
                context     = this,
                textureView = textureView,
                faceDetector= faceDetector
            )

            if (isCameraPermissionGranted()) {
                cameraManager.startBackgroundThread()
                cameraManager.openCamera()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (isCameraPermissionGranted() && ::cameraManager.isInitialized) {
            cameraManager.startBackgroundThread()
            cameraManager.openCamera()
        }
    }

    override fun onPause() {
        if (::cameraManager.isInitialized) {
            cameraManager.closeCamera()
            cameraManager.stopBackgroundThread()
        }
        super.onPause()
    }


    private fun isCameraPermissionGranted(): Boolean =
        ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

    private fun requestCameraPermission() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.CAMERA),
            CAMERA_PERMISSION_REQUEST_CODE
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_PERMISSION_REQUEST_CODE) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Camera permission granted", Toast.LENGTH_SHORT).show()
                cameraManager.startBackgroundThread()
                cameraManager.openCamera()
            } else {
                Toast.makeText(
                    this,
                    "Camera permission required for face detection",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
