package com.teleportrait.camera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.camera.view.PreviewView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var zoomLabel: TextView
    private lateinit var statusText: TextView
    private lateinit var zoomSeek: SeekBar
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var maxZoom = 1f
    private var currentZoom = 1f
    private var portraitMode = false
    private val imageExecutor = Executors.newSingleThreadExecutor()

    private val segmenter by lazy {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .enableRawSizeMask()
            .build()
        Segmentation.getClient(options)
    }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera() else {
                statusText.text = "●  CAMERA PERMISSION NEEDED"
                Toast.makeText(this, "Camera permission is required.", Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        previewView = findViewById(R.id.previewView)
        zoomLabel = findViewById(R.id.zoomLabel)
        statusText = findViewById(R.id.statusText)
        zoomSeek = findViewById(R.id.zoomSeek)

        findViewById<android.view.View>(R.id.captureButton).setOnClickListener { takePhoto() }
        findViewById<android.view.View>(R.id.cameraSwitch).setOnClickListener {
            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
            startCamera()
        }
        findViewById<TextView>(R.id.zoom1).setOnClickListener { setZoom(1f) }
        findViewById<TextView>(R.id.zoom2).setOnClickListener { setZoom(2f) }
        findViewById<TextView>(R.id.zoom3).setOnClickListener { setZoom(3f) }
        findViewById<TextView>(R.id.modePhoto).setOnClickListener { setPortraitMode(false) }
        findViewById<TextView>(R.id.modePortrait).setOnClickListener { setPortraitMode(true) }

        zoomSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) setZoom(1f + (progress / 200f) * (min(3f, maxZoom) - 1f))
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED) startCamera()
        else permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    private fun setPortraitMode(enabled: Boolean) {
        portraitMode = enabled
        findViewById<TextView>(R.id.modePhoto).setBackgroundResource(
            if (enabled) android.R.color.transparent else R.drawable.mode_selected)
        findViewById<TextView>(R.id.modePortrait).setBackgroundResource(
            if (enabled) R.drawable.mode_selected else android.R.color.transparent)
        findViewById<TextView>(R.id.modePhoto).setTextColor(
            if (enabled) 0xD0FFFFFF.toInt() else -1)
        findViewById<TextView>(R.id.modePortrait).setTextColor(
            if (enabled) -1 else 0xD0FFFFFF.toInt())
        findViewById<TextView>(R.id.portraitHint).visibility =
            if (enabled) android.view.View.VISIBLE else android.view.View.GONE
    }

    private fun startCamera() {
        statusText.text = "●  STARTING CAMERA"
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                if (!provider.hasCamera(selector)) {
                    lensFacing = CameraSelector.LENS_FACING_BACK
                    Toast.makeText(this, "Selected camera is unavailable.", Toast.LENGTH_SHORT).show()
                    return@addListener
                }
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setJpegQuality(96)
                    .build()
                provider.unbindAll()
                camera = provider.bindToLifecycle(this, selector, preview, imageCapture)
                maxZoom = max(1f, camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f)
                currentZoom = 1f
                zoomSeek.progress = 0
                updateZoomUi()
                statusText.text = "●  CAMERA READY"
            } catch (error: Exception) {
                statusText.text = "●  CAMERA ERROR"
                Toast.makeText(this, error.localizedMessage ?: "Unable to start camera.", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun setZoom(requested: Float) {
        currentZoom = requested.coerceIn(1f, max(1f, min(3f, maxZoom)))
        camera?.cameraControl?.setZoomRatio(currentZoom)
        updateZoomUi()
    }

    private fun updateZoomUi() {
        zoomLabel.text = String.format(Locale.US, "%.1f×", currentZoom)
        val range = max(0.01f, min(3f, maxZoom) - 1f)
        zoomSeek.progress = (((currentZoom - 1f) / range) * 200f).toInt().coerceIn(0, 200)
    }

    private fun takePhoto() {
        val capture = imageCapture ?: run {
            Toast.makeText(this, "Camera is not ready yet.", Toast.LENGTH_SHORT).show()
            return
        }
        statusText.text = if (portraitMode) "●  CREATING PORTRAIT" else "●  CAPTURING PHOTO"
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "TelePortrait_$stamp.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/TelePortrait")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val output = ImageCapture.OutputFileOptions.Builder(
            contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values).build()

        capture.takePicture(output, ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                    val uri = result.savedUri
                    if (uri == null) {
                        statusText.text = "●  SAVE FAILED"
                        return
                    }
                    if (portraitMode) applyPortraitBlur(uri)
                    else finishSave(uri, "Photo saved to Pictures/TelePortrait")
                }
                override fun onError(exception: ImageCaptureException) {
                    statusText.text = "●  CAPTURE FAILED"
                    Toast.makeText(this@MainActivity, exception.localizedMessage ?: "Photo capture failed.", Toast.LENGTH_LONG).show()
                }
            })
    }

    private fun applyPortraitBlur(uri: android.net.Uri) {
        try {
            val input = InputImage.fromFilePath(this, uri)
            segmenter.process(input)
                .addOnSuccessListener { mask ->
                    imageExecutor.execute {
                        try {
                            val source = contentResolver.openInputStream(uri)?.use {
                                BitmapFactory.decodeStream(it)
                            } ?: throw IllegalStateException("Could not read captured photo")
                            val maskBuffer = mask.buffer
                            maskBuffer.rewind()
                            val mw = mask.width
                            val mh = mask.height
                            val pixels = IntArray(source.width * source.height)
                            source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
                            val maskValues = FloatArray(mw * mh)
                            maskBuffer.asFloatBuffer().get(maskValues)
                            val radius = 10
                            val blurred = boxBlur(pixels, source.width, source.height, radius)
                            for (y in 0 until source.height) {
                                val my = (y.toFloat() / source.height * mh).toInt().coerceIn(0, mh - 1)
                                for (x in 0 until source.width) {
                                    val mx = (x.toFloat() / source.width * mw).toInt().coerceIn(0, mw - 1)
                                    val i = y * source.width + x
                                    val alpha = ((maskValues[my * mw + mx] - 0.12f) / 0.65f).coerceIn(0f, 1f)
                                    pixels[i] = blend(blurred[i], pixels[i], alpha)
                                }
                            }
                            val resultBitmap = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
                            resultBitmap.setPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
                            contentResolver.openOutputStream(uri, "wt")?.use {
                                resultBitmap.compress(Bitmap.CompressFormat.JPEG, 94, it)
                            } ?: throw IllegalStateException("Could not save portrait image")
                            source.recycle()
                            resultBitmap.recycle()
                            runOnUiThread { finishSave(uri, "Portrait photo saved with background blur") }
                        } catch (e: Exception) {
                            runOnUiThread {
                                finishSave(uri, "Portrait effect unavailable; original photo saved")
                            }
                        }
                    }
                }
                .addOnFailureListener {
                    finishSave(uri, "Portrait effect unavailable; original photo saved")
                }
        } catch (e: Exception) {
            finishSave(uri, "Portrait effect unavailable; original photo saved")
        }
    }

    private fun blend(background: Int, foreground: Int, amount: Float): Int {
        val inv = 1f - amount
        val r = (((background shr 16) and 255) * inv + ((foreground shr 16) and 255) * amount).toInt()
        val g = (((background shr 8) and 255) * inv + ((foreground shr 8) and 255) * amount).toInt()
        val b = ((background and 255) * inv + (foreground and 255) * amount).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun boxBlur(src: IntArray, width: Int, height: Int, radius: Int): IntArray {
        val temp = IntArray(src.size)
        val out = IntArray(src.size)
        for (y in 0 until height) {
            var sr = 0; var sg = 0; var sb = 0
            for (k in -radius..radius) {
                val c = src[y * width + k.coerceIn(0, width - 1)]
                sr += (c shr 16) and 255; sg += (c shr 8) and 255; sb += c and 255
            }
            for (x in 0 until width) {
                temp[y * width + x] = (0xFF shl 24) or ((sr / (2 * radius + 1)) shl 16) or
                    ((sg / (2 * radius + 1)) shl 8) or (sb / (2 * radius + 1))
                val remove = src[y * width + (x - radius).coerceIn(0, width - 1)]
                val add = src[y * width + (x + radius + 1).coerceIn(0, width - 1)]
                sr += ((add shr 16) and 255) - ((remove shr 16) and 255)
                sg += ((add shr 8) and 255) - ((remove shr 8) and 255)
                sb += (add and 255) - (remove and 255)
            }
        }
        for (x in 0 until width) {
            var sr = 0; var sg = 0; var sb = 0
            for (k in -radius..radius) {
                val c = temp[k.coerceIn(0, height - 1) * width + x]
                sr += (c shr 16) and 255; sg += (c shr 8) and 255; sb += c and 255
            }
            for (y in 0 until height) {
                out[y * width + x] = (0xFF shl 24) or ((sr / (2 * radius + 1)) shl 16) or
                    ((sg / (2 * radius + 1)) shl 8) or (sb / (2 * radius + 1))
                val remove = temp[(y - radius).coerceIn(0, height - 1) * width + x]
                val add = temp[(y + radius + 1).coerceIn(0, height - 1) * width + x]
                sr += ((add shr 16) and 255) - ((remove shr 16) and 255)
                sg += ((add shr 8) and 255) - ((remove shr 8) and 255)
                sb += (add and 255) - (remove and 255)
            }
        }
        return out
    }

    private fun finishSave(uri: android.net.Uri, message: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val completed = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            contentResolver.update(uri, completed, null, null)
        }
        statusText.text = "●  PHOTO SAVED"
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        imageExecutor.shutdown()
        segmenter.close()
    }
}