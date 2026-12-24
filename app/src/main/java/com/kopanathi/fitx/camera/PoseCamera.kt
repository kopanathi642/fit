package com.kopanathi.fitx.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import com.kopanathi.fitx.core.Body
import com.kopanathi.fitx.core.Pt
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Finds the body in camera pictures. Everything happens on the phone; no picture is saved or sent anywhere. */
class PoseFinder(
    private val app: Context,
    private val mode: RunningMode,
    private val onResult: (PoseLandmarkerResult, Int, Int) -> Unit = { _, _, _ -> },
    private val onError: (String) -> Unit = {}
) {
    private var finder: PoseLandmarker? = null

    @Volatile private var width = 1

    @Volatile private var height = 1

    fun open(gpu: Boolean): Boolean {
        fun build(d: Delegate): PoseLandmarker {
            val o = PoseLandmarker.PoseLandmarkerOptions.builder().setBaseOptions(
                BaseOptions.builder().setModelAssetPath(MODEL).setDelegate(d).build()
            ).setRunningMode(
                mode
            ).setNumPoses(
                1
            ).setMinPoseDetectionConfidence(.55f).setMinPosePresenceConfidence(.55f).setMinTrackingConfidence(.55f)
            if (mode == RunningMode.LIVE_STREAM) o.setResultListener { r, _ ->
                onResult(r, width, height)
            }.setErrorListener { e ->
                log(e)
                onError("The camera coach stopped. You can go on without it and enter your reps yourself.")
            }
            return PoseLandmarker.createFromOptions(app, o.build())
        }
        // the graphics chip is faster, but not every phone can use it for this
        finder = (if (gpu) runCatching { build(Delegate.GPU) }.onFailure(::log).getOrNull() else null)
            ?: runCatching { build(Delegate.CPU) }.onFailure(::log).getOrNull()
        if (finder == null) onError("The camera coach can't start on this phone. You can train without it and enter your reps yourself.")
        return finder != null
    }

    private fun log(e: Throwable) {
        android.util.Log.w("FitXCamera", "The body tracker reported a problem", e)
    }

    fun live(b: Bitmap, ms: Long) {
        width = b.width
        height = b.height
        finder?.detectAsync(BitmapImageBuilder(b).build(), ms)
    }

    fun still(b: Bitmap): Body? = finder?.detect(BitmapImageBuilder(b).build())?.let { body(it, b.width, b.height, 0L) }

    fun close() {
        runCatching { finder?.close() }
        finder = null
    }

    companion object {
        const val MODEL = "pose_landmarker_lite.task"

        fun body(r: PoseLandmarkerResult, w: Int, h: Int, ms: Long): Body? {
            val a = r.landmarks().firstOrNull() ?: return null
            val wl = r.worldLandmarks().firstOrNull()
            if (a.size < 33) return null
            return Body(
                a.mapIndexed { i, p ->
                    val q = wl?.getOrNull(i)
                    Pt(
                        p.x(),
                        p.y(),
                        minOf(p.visibility().orElse(0f), p.presence().orElse(1f)),
                        q?.x() ?: 0f,
                        q?.y() ?: 0f,
                        q?.z() ?: 0f
                    )
                },
                ms,
                w.toFloat() / h
            )
        }
    }
}

/** The live camera with body tracking. */
class PoseCamera(
    private val app: Context,
    private val onBody: (Body?, Long) -> Unit,
    private val onProblem: (String) -> Unit
) {
    private var pool: ExecutorService? = null
    private var provider: ProcessCameraProvider? = null
    private val notes = app.getSharedPreferences("camera", Context.MODE_PRIVATE)

    // made, used and closed on the camera thread only
    @Volatile private var finder: PoseFinder? = null

    @Volatile private var alive = false
    private var lastMs = 0L
    private var usedGpu = false

    fun start(owner: LifecycleOwner, view: PreviewView, front: Boolean) {
        alive = true
        val pool = pool ?: Executors.newSingleThreadExecutor().also { pool = it }
        pool.execute {
            if (finder == null && alive) {
                // A few phones have a faulty graphics driver that closes the whole app. After two sudden ends in a row, use the processor.
                val suddenEnds = notes.getInt(GPU_ENDS, 0)
                val gpu = suddenEnds < 2
                if (gpu) notes.edit().putInt(GPU_ENDS, suddenEnds + 1).commit()
                val f = PoseFinder(app, RunningMode.LIVE_STREAM, { r, w, h ->
                    if (alive) onBody(PoseFinder.body(r, w, h, r.timestampMs()), r.timestampMs())
                }, { if (alive) onProblem(it) })
                if (f.open(gpu)) finder = f
                usedGpu = gpu
            }
        }
        val future = ProcessCameraProvider.getInstance(app)
        future.addListener({
            if (!alive) return@addListener
            try {
                val p = future.get()
                provider = p
                val want = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val other = if (front) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                val pick = if (p.hasCamera(want)) want else if (p.hasCamera(other)) other else {
                    onProblem("This phone has no camera that FitX can use.")
                    return@addListener
                }
                val size = ResolutionSelector.Builder().setAspectRatioStrategy(
                    AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                ).setResolutionStrategy(
                    ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                ).build()
                val preview = Preview.Builder().setResolutionSelector(
                    ResolutionSelector.Builder().setAspectRatioStrategy(
                        AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                    ).build()
                ).build().also {
                    it.surfaceProvider = view.surfaceProvider
                }
                val look = ImageAnalysis.Builder().setResolutionSelector(
                    size
                ).setBackpressureStrategy(
                    ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                ).setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build().also {
                    it.setAnalyzer(pool, ::analyse)
                }
                p.unbindAll()
                p.bindToLifecycle(owner, pick, preview, look)
            } catch (e: Exception) {
                onProblem("The camera could not start. Close other camera apps and try again.")
            }
        }, ContextCompat.getMainExecutor(app))
    }

    private fun analyse(image: ImageProxy) {
        image.use {
            val f = finder ?: return
            if (!alive) return
            val ms = SystemClock.uptimeMillis().let { if (it <= lastMs) lastMs + 1 else it }
            lastMs = ms
            val raw = it.toBitmap()
            val turn = it.imageInfo.rotationDegrees
            val b = if (turn == 0) raw else Bitmap.createBitmap(
                raw,
                0,
                0,
                raw.width,
                raw.height,
                Matrix().apply {
                    postRotate(turn.toFloat())
                },
                true
            )
            runCatching { f.live(b, ms) }
        }
    }

    fun stop() {
        alive = false
        runCatching { provider?.unbindAll() }
        pool?.execute {
            finder?.close()
            finder = null
            if (usedGpu) notes.edit().remove(GPU_ENDS).apply()
        }
        pool?.shutdown()
        pool = null
    }

    private companion object {
        const val GPU_ENDS = "sudden_ends_with_gpu"
    }
}
