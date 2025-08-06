package com.smartherd.instaapp_mlkit_unb.utils

import android.graphics.*
import android.media.Image
import java.io.ByteArrayOutputStream

object ImageUtils {
    /**
     * Convert a YUV_420_888 Image into an RGB Bitmap.
     */
    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.LOLLIPOP)
    fun yuv420ToRgbBitmap(image: Image): Bitmap {
        // Extract Y, U, V planes
        val yBuffer = image.planes[0].buffer
        val uBuffer = image.planes[1].buffer
        val vBuffer = image.planes[2].buffer

        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()

        // NV21 format = Y + V + U
        val nv21 = ByteArray(ySize + uSize + vSize)
        yBuffer.get(nv21, 0, ySize)
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)

        // Convert to JPEG then to Bitmap
        val yuvImage = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        val outStream = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, image.width, image.height), 100, outStream)
        val jpegBytes = outStream.toByteArray()
        return BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
    }

    /**
     * Center-crop a bitmap to a square based on the shorter edge.
     */
    fun Bitmap.centerCropSquare(): Bitmap {
        val size = width.coerceAtMost(height)
        val x = (width - size) / 2
        val y = (height - size) / 2
        return Bitmap.createBitmap(this, x, y, size, size)
    }
}
