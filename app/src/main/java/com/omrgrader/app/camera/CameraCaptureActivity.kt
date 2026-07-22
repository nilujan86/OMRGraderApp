package com.omrgrader.app.camera

import android.net.Uri
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.omrgrader.app.databinding.ActivityCameraBinding
import com.omrgrader.app.utils.ImageUtils

/**
 * Simple full-screen camera capture activity. Launched for either the
 * answer-key photo or the student sheet photo (differentiated by an
 * intent extra used only for the on-screen instruction text).
 *
 * Returns the captured image's content Uri via setResult / RESULT_OK.
 */
class CameraCaptureActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCameraBinding
    private var imageCapture: ImageCapture? = null
    private lateinit var outputUri: Uri

    companion object {
        const val EXTRA_INSTRUCTION = "extra_instruction"
        const val EXTRA_FILE_NAME = "extra_file_name"
        const val RESULT_URI = "result_uri"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCameraBinding.inflate(layoutInflater)
        setContentView(binding.root)

        intent.getStringExtra(EXTRA_INSTRUCTION)?.let {
            binding.instructionText.text = it
        }

        val fileName = intent.getStringExtra(EXTRA_FILE_NAME) ?: "capture_${System.currentTimeMillis()}.jpg"
        outputUri = ImageUtils.createCaptureUri(this, fileName)

        startCamera()

        binding.captureButton.setOnClickListener { takePhoto() }
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val cameraProvider = providerFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(binding.previewView.surfaceProvider)
            }

            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .build()

            val selector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, selector, preview, imageCapture)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun takePhoto() {
        val capture = imageCapture ?: return

        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            contentResolver.openOutputStream(outputUri)!!
        ).build()

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    val resultIntent = android.content.Intent().apply {
                        putExtra(RESULT_URI, outputUri.toString())
                    }
                    setResult(RESULT_OK, resultIntent)
                    finish()
                }

                override fun onError(exception: ImageCaptureException) {
                    exception.printStackTrace()
                    setResult(RESULT_CANCELED)
                    finish()
                }
            }
        )
    }
}
