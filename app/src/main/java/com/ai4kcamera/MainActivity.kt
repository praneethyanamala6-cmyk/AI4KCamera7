package com.ai4kcamera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Size
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor

class MainActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var btnCapture: Button
    private lateinit var btnMode: Button
    private lateinit var mainExecutor: Executor

    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null

    private var isVideoMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        previewView = findViewById(R.id.previewView)
        btnCapture = findViewById(R.id.btnCapture)
        btnMode = findViewById(R.id.btnMode)
        mainExecutor = ContextCompat.getMainExecutor(this)

        btnCapture.setOnClickListener {
            if (isVideoMode) toggleVideo() else takePhoto()
        }

        btnMode.setOnClickListener {
            isVideoMode = !isVideoMode
            val message = if (isVideoMode) R.string.toast_video_mode else R.string.toast_photo_mode
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }

        if (allPermissionsGranted()) {
            startCamera()
        } else {
            requestCameraPermissions()
        }
    }

    private fun requestCameraPermissions() {
        val shouldExplain = ActivityCompat.shouldShowRequestPermissionRationale(
            this, Manifest.permission.CAMERA
        )
        if (shouldExplain) {
            Toast.makeText(this, R.string.toast_camera_permission, Toast.LENGTH_LONG).show()
        }
        ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, REQUEST_CODE_PERMISSIONS)
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = try {
                cameraProviderFuture.get()
            } catch (e: Exception) {
                // Camera is unavailable (no hardware, or another app holds it).
                Toast.makeText(
                    this, getString(R.string.toast_capture_error, e.message ?: "camera unavailable"),
                    Toast.LENGTH_LONG
                ).show()
                return@addListener
            }

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            // Locals, not the nullable fields: Kotlin will not smart-cast a var property
            // after assignment, so these must be non-null to satisfy bindToLifecycle.
            val imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setResolutionSelector(fourKResolutionSelector())
                .build()
            val videoCapture = VideoCapture.withOutput(
                Recorder.Builder()
                    .setQualitySelector(fourKQualitySelector())
                    .build()
            )
            this.imageCapture = imageCapture
            this.videoCapture = videoCapture

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture,
                    videoCapture
                )
            } catch (e: Exception) {
                Toast.makeText(
                    this, getString(R.string.toast_capture_error, e.message ?: "bind failed"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }, mainExecutor)
    }

    /** Prefer a true 3840x2160 still, falling back to the closest larger/smaller size. */
    private fun fourKResolutionSelector(): ResolutionSelector =
        ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(
                    Size(3840, 2160),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                )
            )
            .build()

    /** Prefer UHD video, degrading to FHD/HD on devices that cannot record 4K. */
    private fun fourKQualitySelector(): QualitySelector =
        QualitySelector.fromOrderedList(
            listOf(Quality.UHD, Quality.FHD, Quality.HD),
            FallbackStrategy.higherQualityOrLowerThan(Quality.HD)
        )

    private fun takePhoto() {
        val imageCapture = imageCapture ?: run {
            Toast.makeText(this, R.string.toast_camera_not_ready, Toast.LENGTH_SHORT).show()
            return
        }

        val name = "AI4K_${timestamp()}"
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/AI4KCamera")
            }
        }

        val outputOptions = ImageCapture.OutputFileOptions
            .Builder(
                contentResolver,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            )
            .build()

        imageCapture.takePicture(
            outputOptions,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    Toast.makeText(
                        this@MainActivity, R.string.toast_photo_saved, Toast.LENGTH_LONG
                    ).show()
                }

                override fun onError(exc: ImageCaptureException) {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.toast_capture_error, exc.message ?: "unknown error"),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        )
    }

    private fun toggleVideo() {
        val active = recording
        if (active != null) {
            active.stop()
            recording = null
            return
        }

        val videoCapture = videoCapture ?: run {
            Toast.makeText(this, R.string.toast_camera_not_ready, Toast.LENGTH_SHORT).show()
            return
        }

        val name = "AI4K_VID_${timestamp()}"
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/AI4KCamera")
            }
        }
        val output = MediaStoreOutputOptions
            .Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(contentValues)
            .build()

        try {
            recording = videoCapture.output
                .prepareRecording(this, output)
                .withAudioEnabled()
                .start(mainExecutor) { event ->
                    if (event is VideoRecordEvent.Finalize) {
                        if (event.hasError()) {
                            Toast.makeText(
                                this,
                                getString(R.string.toast_video_error, event.error),
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Toast.makeText(
                                this, R.string.toast_video_saved, Toast.LENGTH_LONG
                            ).show()
                        }
                        recording = null
                    }
                }
        } catch (e: SecurityException) {
            Toast.makeText(this, R.string.toast_audio_permission, Toast.LENGTH_LONG).show()
        } catch (e: IllegalArgumentException) {
            Toast.makeText(
                this, getString(R.string.toast_capture_error, e.message ?: "invalid output"),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    private fun allPermissionsGranted() = REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CODE_PERMISSIONS) return
        if (allPermissionsGranted()) {
            startCamera()
        } else {
            Toast.makeText(this, R.string.toast_camera_permission, Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        // Finalise any in-flight recording so the file is not left truncated.
        recording?.stop()
        recording = null
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_CODE_PERMISSIONS = 1001

        private val REQUIRED_PERMISSIONS = arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO
        )
    }
}
