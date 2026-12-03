package com.teleportrait.camera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Button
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
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var zoomLabel: TextView
    private lateinit var statusText: TextView
    private lateinit var zoomSeek: SeekBar
    private lateinit var cameraExecutor: ExecutorService

    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var maxZoom = 1f
    private var currentZoom = 1f

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera() else {
                statusText.text = "NO CAMERA ACCESS"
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
        cameraExecutor = Executors.newSingleThreadExecutor()

        findViewById<android.view.View>(R.id.captureButton).setOnClickListener { takePhoto() }
        findViewById<android.view.View>(R.id.cameraSwitch).setOnClickListener {
            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            startCamera()
        }

        findViewById<Button>(R.id.zoom1).setOnClickListener { setZoom(1f) }
        findViewById<Button>(R.id.zoom2).setOnClickListener { setZoom(2f) }
        findViewById<Button>(R.id.zoom3).setOnClickListener { setZoom(3f) }
        zoomSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) setZoom(1f + (progress / 200f) * (min(3f, maxZoom) - 1f))
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) startCamera() else permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    private fun startCamera() {
        statusText.text = "STARTING"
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
                maxZoom = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f
                maxZoom = max(1f, maxZoom)
                currentZoom = 1f
                zoomSeek.progress = 0
                updateZoomUi()
                statusText.text = "READY"
            } catch (error: Exception) {
                statusText.text = "CAMERA ERROR"
                Toast.makeText(this, error.localizedMessage ?: "Unable to start camera.", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun setZoom(requested: Float) {
        val upperLimit = min(3f, maxZoom)
        currentZoom = requested.coerceIn(1f, max(1f, upperLimit))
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
        statusText.text = "CAPTURING"
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(System.currentTimeMillis())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "PortraitCamera_$timestamp.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PortraitCamera")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val output = ImageCapture.OutputFileOptions.Builder(
            contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ).build()

        capture.takePicture(output, ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                    result.savedUri?.let { uri ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val completed = ContentValues().apply {
                                put(MediaStore.Images.Media.IS_PENDING, 0)
                            }
                            contentResolver.update(uri, completed, null, null)
                        }
                    }
                    statusText.text = "SAVED"
                    Toast.makeText(this@MainActivity, "Photo saved to Pictures/PortraitCamera", Toast.LENGTH_SHORT).show()
                }

                override fun onError(exception: ImageCaptureException) {
                    statusText.text = "SAVE FAILED"
                    Toast.makeText(this@MainActivity, exception.localizedMessage ?: "Photo capture failed.", Toast.LENGTH_LONG).show()
                }
            })
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}
