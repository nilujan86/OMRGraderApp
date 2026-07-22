package com.omrgrader.app.omr

import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.imgproc.Imgproc

/** Result of analyzing one question row on the sheet */
data class QuestionMark(
    val questionIndex: Int,       // 0-based
    val markedOptionIndex: Int?,  // null if blank, -1 if multiple marks detected
    val optionFillRatios: List<Double>
)

object GridAnalyzer {

    /**
     * Splits the warped sheet into the question grid and determines which
     * option (if any) is marked in each row.
     */
    fun analyze(warped: Mat, config: GridConfig): List<QuestionMark> {
        val gray = Mat()
        Imgproc.cvtColor(warped, gray, Imgproc.COLOR_BGR2GRAY)

        val thresh = Mat()
        Imgproc.GaussianBlur(gray, gray, org.opencv.core.Size(3.0, 3.0), 0.0)
        Imgproc.threshold(
            gray, thresh, 0.0, 255.0,
            Imgproc.THRESH_BINARY_INV + Imgproc.THRESH_OTSU
        )

        val gridTop = (config.headerFraction * config.warpedHeight).toInt()
        val gridLeft = (config.questionColFraction * config.warpedWidth).toInt()
        val gridWidth = config.warpedWidth - gridLeft
        val gridHeight = config.warpedHeight - gridTop

        val rowHeight = gridHeight.toDouble() / config.numQuestions
        val colWidth = gridWidth.toDouble() / config.numOptions

        val results = ArrayList<QuestionMark>()

        for (q in 0 until config.numQuestions) {
            val rowTop = gridTop + (q * rowHeight).toInt()
            val rowH = rowHeight.toInt().coerceAtLeast(1)

            val ratios = ArrayList<Double>()
            for (opt in 0 until config.numOptions) {
                val colLeft = gridLeft + (opt * colWidth).toInt()
                val colW = colWidth.toInt().coerceAtLeast(1)

                // inset the cell to avoid counting printed grid lines
                val insetX = (colW * config.cellInsetFraction).toInt()
                val insetY = (rowH * config.cellInsetFraction).toInt()

                val cellRect = Rect(
                    (colLeft + insetX).coerceIn(0, thresh.cols() - 1),
                    (rowTop + insetY).coerceIn(0, thresh.rows() - 1),
                    (colW - 2 * insetX).coerceAtLeast(1),
                    (rowH - 2 * insetY).coerceAtLeast(1)
                )

                val safeRect = safeSubRect(cellRect, thresh)
                val cell = Mat(thresh, safeRect)
                val darkPixels = Core.countNonZero(cell)
                val totalPixels = safeRect.width * safeRect.height
                val ratio = if (totalPixels > 0) darkPixels.toDouble() / totalPixels else 0.0
                ratios.add(ratio)
                cell.release()
            }

            val markedIndices = ratios.indices.filter { ratios[it] >= config.markThreshold }
            val markedOption = when {
                markedIndices.isEmpty() -> null
                markedIndices.size == 1 -> markedIndices[0]
                else -> -1 // multiple marks -> invalid
            }

            results.add(QuestionMark(q, markedOption, ratios))
        }

        gray.release()
        thresh.release()

        return results
    }

    private fun safeSubRect(r: Rect, mat: Mat): Rect {
        val x = r.x.coerceIn(0, mat.cols() - 1)
        val y = r.y.coerceIn(0, mat.rows() - 1)
        val w = r.width.coerceAtMost(mat.cols() - x)
        val h = r.height.coerceAtMost(mat.rows() - y)
        return Rect(x, y, w.coerceAtLeast(1), h.coerceAtLeast(1))
    }
}
