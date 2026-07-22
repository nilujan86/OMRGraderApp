package com.omrgrader.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.omrgrader.app.camera.CameraCaptureActivity
import com.omrgrader.app.databinding.ActivityMainBinding
import com.omrgrader.app.omr.GradingEngine
import com.omrgrader.app.omr.GridAnalyzer
import com.omrgrader.app.omr.GridConfig
import com.omrgrader.app.omr.SheetDetector
import com.omrgrader.app.utils.ImageUtils
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.opencv.android.OpenCVLoader
import org.opencv.core.Mat

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private var keyImageUri: Uri? = null
    private var studentImageUri: Uri? = null

    // ---- activity result launchers ----

    private val cameraKeyLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val uriString = result.data?.getStringExtra(CameraCaptureActivity.RESULT_URI)
            uriString?.let { onKeyImageSelected(Uri.parse(it)) }
        }
    }

    private val cameraStudentLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val uriString = result.data?.getStringExtra(CameraCaptureActivity.RESULT_URI)
            uriString?.let { onStudentImageSelected(Uri.parse(it)) }
        }
    }

    private val galleryKeyLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { onKeyImageSelected(it) }
    }

    private val galleryStudentLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { onStudentImageSelected(it) }
    }

    private val cameraPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchPendingCamera()
    }

    private var pendingCameraTarget: CameraTarget? = null
    private enum class CameraTarget { KEY, STUDENT }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (!OpenCVLoader.initLocal()) {
            binding.statusText.text = "Failed to initialize OpenCV. Check the OpenCV dependency in build.gradle."
        }

        binding.captureKeyButton.setOnClickListener { requestCamera(CameraTarget.KEY) }
        binding.uploadKeyButton.setOnClickListener { galleryKeyLauncher.launch("image/*") }

        binding.captureStudentButton.setOnClickListener { requestCamera(CameraTarget.STUDENT) }
        binding.uploadStudentButton.setOnClickListener { galleryStudentLauncher.launch("image/*") }

        binding.gradeButton.setOnClickListener { runGrading() }
    }

    private fun requestCamera(target: CameraTarget) {
        pendingCameraTarget = target
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            launchPendingCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchPendingCamera() {
        val target = pendingCameraTarget ?: return
        val (instruction, fileName, launcher) = when (target) {
            CameraTarget.KEY -> Triple(
                "Capture the ANSWER KEY sheet. Fit the whole border in frame.",
                "answer_key_${System.currentTimeMillis()}.jpg",
                cameraKeyLauncher
            )
            CameraTarget.STUDENT -> Triple(
                "Capture the STUDENT sheet. Fit the whole border in frame.",
                "student_${System.currentTimeMillis()}.jpg",
                cameraStudentLauncher
            )
        }
        val intent = Intent(this, CameraCaptureActivity::class.java).apply {
            putExtra(CameraCaptureActivity.EXTRA_INSTRUCTION, instruction)
            putExtra(CameraCaptureActivity.EXTRA_FILE_NAME, fileName)
        }
        launcher.launch(intent)
    }

    private fun onKeyImageSelected(uri: Uri) {
        keyImageUri = uri
        binding.keyImagePreview.setImageBitmap(ImageUtils.loadBitmapFromUri(this, uri, 800))
        updateGradeButtonState()
    }

    private fun onStudentImageSelected(uri: Uri) {
        studentImageUri = uri
        binding.studentImagePreview.setImageBitmap(ImageUtils.loadBitmapFromUri(this, uri, 800))
        updateGradeButtonState()
    }

    private fun updateGradeButtonState() {
        binding.gradeButton.isEnabled = keyImageUri != null && studentImageUri != null
    }

    private fun currentGridConfig(): GridConfig {
        val numQuestions = binding.numQuestionsInput.text.toString().toIntOrNull() ?: 20
        val numOptions = binding.numOptionsInput.text.toString().toIntOrNull() ?: 4
        val labels = ('A' until ('A' + numOptions)).map { it.toString() }
        return GridConfig(numQuestions = numQuestions, numOptions = numOptions, optionLabels = labels)
    }

    private fun runGrading() {
        val keyUri = keyImageUri ?: return
        val studentUri = studentImageUri ?: return
        val config = currentGridConfig()

        binding.statusText.text = "Processing..."
        binding.gradeButton.isEnabled = false

        lifecycleScope.launch(Dispatchers.Default) {
            try {
                val keyBitmap = ImageUtils.loadBitmapFromUri(this@MainActivity, keyUri)
                val studentBitmap = ImageUtils.loadBitmapFromUri(this@MainActivity, studentUri)

                val keyMat: Mat = ImageUtils.bitmapToBgrMat(keyBitmap)
                val studentMat: Mat = ImageUtils.bitmapToBgrMat(studentBitmap)

                val warpedKey = SheetDetector.detectAndWarp(keyMat, config)
                val warpedStudent = SheetDetector.detectAndWarp(studentMat, config)

                val keyMarks = GridAnalyzer.analyze(warpedKey, config)
                val studentMarks = GridAnalyzer.analyze(warpedStudent, config)

                val report = GradingEngine.grade(keyMarks, studentMarks)
                val annotatedMat = GradingEngine.annotate(warpedStudent, config, report)
                val annotatedBitmap: Bitmap = ImageUtils.bgrMatToBitmap(annotatedMat)

                val tempFile = java.io.File(cacheDir, "annotated_${System.currentTimeMillis()}.jpg")
                java.io.FileOutputStream(tempFile).use {
                    annotatedBitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)
                }

                keyMat.release(); studentMat.release(); warpedKey.release(); warpedStudent.release(); annotatedMat.release()

                runOnUiThread {
                    binding.statusText.text = ""
                    binding.gradeButton.isEnabled = true
                    val intent = Intent(this@MainActivity, ResultActivity::class.java).apply {
                        putExtra(ResultActivity.EXTRA_IMAGE_PATH, tempFile.absolutePath)
                        putExtra(ResultActivity.EXTRA_CORRECT, report.correctCount)
                        putExtra(ResultActivity.EXTRA_TOTAL, report.totalQuestions)
                    }
                    startActivity(intent)
                }
            } catch (e: SheetDetector.SheetNotFoundException) {
                runOnUiThread {
                    binding.statusText.text = e.message
                    binding.gradeButton.isEnabled = true
                }
            } catch (e: Exception) {
                runOnUiThread {
                    binding.statusText.text = "Error: ${e.message}"
                    binding.gradeButton.isEnabled = true
                }
            }
        }
    }
}
