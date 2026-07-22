package com.omrgrader.app

import android.graphics.BitmapFactory
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.omrgrader.app.databinding.ActivityResultBinding
import com.omrgrader.app.utils.ImageUtils

class ResultActivity : AppCompatActivity() {

    private lateinit var binding: ActivityResultBinding

    companion object {
        const val EXTRA_IMAGE_PATH = "extra_image_path"
        const val EXTRA_CORRECT = "extra_correct"
        const val EXTRA_TOTAL = "extra_total"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityResultBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val imagePath = intent.getStringExtra(EXTRA_IMAGE_PATH)
        val correct = intent.getIntExtra(EXTRA_CORRECT, 0)
        val total = intent.getIntExtra(EXTRA_TOTAL, 0)

        binding.scoreText.text = "Score: $correct / $total"

        val bitmap = imagePath?.let { BitmapFactory.decodeFile(it) }
        bitmap?.let { binding.annotatedImageView.setImageBitmap(it) }

        binding.saveButton.setOnClickListener {
            if (bitmap != null) {
                val uri = ImageUtils.saveBitmapToGallery(this, bitmap, "omr_result_${System.currentTimeMillis()}.jpg")
                Toast.makeText(
                    this,
                    if (uri != null) "Saved to Pictures/OMRGrader" else "Failed to save",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}
