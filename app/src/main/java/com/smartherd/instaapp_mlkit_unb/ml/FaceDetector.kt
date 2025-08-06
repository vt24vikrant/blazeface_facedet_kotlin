package com.smartherd.instaapp_mlkit_unb.ml

import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Build
import android.util.Log
import android.util.Size
import androidx.annotation.RequiresApi
import com.smartherd.instaapp_mlkit_unb.utils.ImageUtils
import com.smartherd.instaapp_mlkit_unb.utils.ImageUtils.centerCropSquare
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

data class Anchor(val cx: Float, val cy: Float, val w: Float, val h: Float)

class FaceDetector(
    context: android.content.Context,
    private val outputSize: Size,
    private val onFacesDetected: (List<RectF>) -> Unit
) {
    companion object {
        private const val MODEL_PATH        = "blaze_face_short_range.tflite"
        private const val INPUT_DIM         = 128
        private const val NUM_ANCHORS       = 896
        private const val SCORE_THRESHOLD   = 0.85f
        private const val IOU_THRESHOLD     = 0.5f
        private const val MIN_FACE_AREA     = 0.02f  // 2% of crop area
        private const val BRIGHTNESS_THRESHOLD = 0.05  // skip if avg <5%

        private const val IDX_REGRESSORS    = 0
        private const val IDX_SCORES        = 1
    }

    private val interpreter: Interpreter
    private val anchors: List<Anchor>
    private val scope = CoroutineScope(Dispatchers.Default)

    // Prevent overlapping inferences
    @Volatile private var busy = false

    init {
        // Load TFLite model without XNNPACK
        val fd = context.assets.openFd(MODEL_PATH)
        val mapped: MappedByteBuffer = FileInputStream(fd.fileDescriptor)
            .channel
            .map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        interpreter = Interpreter(mapped, Interpreter.Options().apply {
            setUseXNNPACK(false)
        })

        // Generate anchors
        anchors = generateAnchors().also {
            require(it.size == NUM_ANCHORS) { "Expected $NUM_ANCHORS anchors but got ${it.size}" }
        }
    }

    private fun generateAnchors(): List<Anchor> {
        val list = mutableListOf<Anchor>()
        // 16×16 grid
        for (y in 0 until 16) for (x in 0 until 16) {
            val cx = (x + 0.5f) / 16f; val cy = (y + 0.5f) / 16f
            list += Anchor(cx, cy, 0.05f, 0.05f)
            list += Anchor(cx, cy, 0.1f, 0.1f)
        }
        // 8×8 grid
        for (y in 0 until 8) for (x in 0 until 8) {
            val cx = (x + 0.5f) / 8f; val cy = (y + 0.5f) / 8f
            list += Anchor(cx, cy, 0.2f, 0.2f)
            list += Anchor(cx, cy, 0.4f, 0.4f)
            list += Anchor(cx, cy, 0.6f, 0.6f)
            list += Anchor(cx, cy, 0.8f, 0.8f)
            list += Anchor(cx, cy, 1.0f, 1.0f)
            list += Anchor(cx, cy, 1.2f, 1.2f)
        }
        return list
    }

    /**
     * Entry point: accepts an RGB Bitmap from CameraManager.
     * Guards against concurrent runs with `busy` flag.
     */
    @RequiresApi(Build.VERSION_CODES.LOLLIPOP)
    fun processBitmap(cameraBmp: Bitmap) {
        // Drop frame if still busy
        if (busy) {
            cameraBmp.recycle()
            return
        }

        scope.launch {
            busy = true
            var square: Bitmap? = null
            var inputBmp: Bitmap? = null
            try {
                // 1) Center‐crop to square
                square = cameraBmp.centerCropSquare()
                val cropSize = square.width  // == height

                // 2) Brightness check
                val pxFull = IntArray(cropSize * cropSize)
                square.getPixels(pxFull, 0, cropSize, 0, 0, cropSize, cropSize)
                val avgBrightness = pxFull.map { c ->
                    (((c ushr 16) and 0xFF) * 0.299f +
                            ((c ushr 8)  and 0xFF) * 0.587f +
                            (c and 0xFF)        * 0.114f) / 255f
                }.average()
                if (avgBrightness < BRIGHTNESS_THRESHOLD) {
                    onFacesDetected(emptyList())
                    return@launch
                }

                // 3) Resize & normalize
                inputBmp = Bitmap.createScaledBitmap(square, INPUT_DIM, INPUT_DIM, true)
                val buf = ByteBuffer.allocateDirect(4 * INPUT_DIM * INPUT_DIM * 3)
                    .order(ByteOrder.nativeOrder())
                val px = IntArray(INPUT_DIM * INPUT_DIM)
                inputBmp.getPixels(px, 0, INPUT_DIM, 0, 0, INPUT_DIM, INPUT_DIM)
                px.forEach { c ->
                    buf.putFloat(((c ushr 16) and 0xFF) / 255f)
                    buf.putFloat(((c ushr 8)  and 0xFF) / 255f)
                    buf.putFloat((c and 0xFF) / 255f)
                }
                buf.rewind()

                // 4) Inference
                val outRegs   = Array(1) { Array(NUM_ANCHORS) { FloatArray(16) } }
                val outScores = Array(1) { Array(NUM_ANCHORS) { FloatArray(1) } }
                interpreter.runForMultipleInputsOutputs(
                    arrayOf(buf),
                    mapOf(IDX_REGRESSORS to outRegs, IDX_SCORES to outScores)
                )

                // 5) Decode, filter & reproject
                val dets = mutableListOf<Pair<Float, RectF>>()
                outScores[0].forEachIndexed { i, arr ->
                    val score = arr[0]
                    if (!score.isFinite() || score < SCORE_THRESHOLD) return@forEachIndexed

                    val a    = anchors[i]
                    val regs = outRegs[0][i]
                    val yC = regs[0] * a.h + a.cy
                    val xC = regs[1] * a.w + a.cx
                    val h  = exp(regs[2]) * a.h
                    val w  = exp(regs[3]) * a.w

                    val top    = ((yC - h/2f) * cropSize).coerceIn(0f, cropSize.toFloat())
                    val left   = ((xC - w/2f) * cropSize).coerceIn(0f, cropSize.toFloat())
                    val bottom = ((yC + h/2f) * cropSize).coerceIn(0f, cropSize.toFloat())
                    val right  = ((xC + w/2f) * cropSize).coerceIn(0f, cropSize.toFloat())

                    val areaFr = ((right - left) * (bottom - top)) / (cropSize * cropSize)
                    if (areaFr < MIN_FACE_AREA) return@forEachIndexed

                    val scale   = outputSize.width / cameraBmp.width.toFloat()
                    val dispH   = cameraBmp.height * scale
                    val yOffset = (outputSize.height - dispH) / 2f

                    dets += score to RectF(
                        left * scale,
                        top * scale + yOffset,
                        right * scale,
                        bottom * scale + yOffset
                    )
                }

                // 6) NMS & top‐1
                val finalBox = dets
                    .sortedByDescending { it.first }
                    .fold(mutableListOf<Pair<Float, RectF>>()) { kept, curr ->
                        if (kept.none { iou(it.second, curr.second) > IOU_THRESHOLD }) kept += curr
                        kept
                    }
                    .map { it.second }
                    .firstOrNull()
                    ?.let { listOf(it) }
                    ?: emptyList()

                Log.d("FaceDet", "Detected ${finalBox.size} face(s)")
                onFacesDetected(finalBox)

            } catch (e: Exception) {
                Log.e("FaceDet", "Error during detection", e)
                onFacesDetected(emptyList())
            } finally {
                busy = false
                // cleanup bitmaps
                inputBmp?.recycle()
                square?.recycle()
                cameraBmp.recycle()
            }
        }
    }

    private fun iou(a: RectF, b: RectF): Float {
        val l  = max(a.left, b.left)
        val t  = max(a.top,  b.top)
        val r  = min(a.right, b.right)
        val bt = min(a.bottom, b.bottom)
        if (r <= l || bt <= t) return 0f
        val inter = (r - l) * (bt - t)
        return inter / (a.width() * a.height() + b.width() * b.height() - inter)
    }
}
