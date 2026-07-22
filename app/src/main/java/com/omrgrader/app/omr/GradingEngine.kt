package com.omrgrader.app.omr

import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc

enum class QuestionStatus { CORRECT, WRONG, BLANK, MULTIPLE_MARKS, KEY_INVALID }

data class QuestionResult(
    val questionIndex: Int,
    val correctOption: Int?,     // from answer key, null/-1 if key itself unclear
    val studentOption: Int?,     // -1 means multiple marks
    val status: QuestionStatus
)

data class GradingReport(
    val results: List<QuestionResult>,
    val correctCount: Int,
    val totalQuestions: Int
) {
    val scorePercent: Double
        get() = if (totalQuestions == 0) 0.0 else (correctCount.toDouble() / totalQuestions) * 100.0
}

object GradingEngine {

    fun grade(key: List<QuestionMark>, student: List<QuestionMark>): GradingReport {
        val n = minOf(key.size, student.size)
        val results = ArrayList<QuestionResult>()
        var correct = 0

        for (i in 0 until n) {
            val keyOpt = key[i].markedOptionIndex
            val studentOpt = student[i].markedOptionIndex

            val status = when {
                keyOpt == null || keyOpt == -1 -> QuestionStatus.KEY_INVALID
                studentOpt == null -> QuestionStatus.BLANK
                studentOpt == -1 -> QuestionStatus.MULTIPLE_MARKS
                studentOpt == keyOpt -> QuestionStatus.CORRECT
                else -> QuestionStatus.WRONG
            }

            if (status == QuestionStatus.CORRECT) correct++

            results.add(
                QuestionResult(
                    questionIndex = i,
                    correctOption = keyOpt,
                    studentOption = studentOpt,
                    status = status
                )
            )
        }

        return GradingReport(results, correct, n)
    }

    /**
     * Draws a green check next to correctly answered rows and a red cross
     * next to incorrectly answered / blank / multiple-marked rows, directly
     * on the warped student sheet image. Returns an annotated copy.
     */
    fun annotate(warpedStudent: Mat, config: GridConfig, report: GradingReport): Mat {
        val annotated = warpedStudent.clone()

        val gridTop = (config.headerFraction * config.warpedHeight).toInt()
        val gridLeft = (config.questionColFraction * config.warpedWidth).toInt()
        val gridWidth = config.warpedWidth - gridLeft
        val gridHeight = config.warpedHeight - gridTop
        val rowHeight = gridHeight.toDouble() / config.numQuestions

        val markX = (gridLeft * 0.5).toInt().coerceAtLeast(10)

        for (r in report.results) {
            val rowCenterY = gridTop + ((r.questionIndex + 0.5) * rowHeight).toInt()
            val color = if (r.status == QuestionStatus.CORRECT)
                Scalar(0.0, 170.0, 0.0) else Scalar(0.0, 0.0, 220.0)

            if (r.status == QuestionStatus.CORRECT) {
                drawCheck(annotated, Point(markX.toDouble(), rowCenterY.toDouble()), color)
            } else {
                drawCross(annotated, Point(markX.toDouble(), rowCenterY.toDouble()), color)
            }
        }

        // Header banner with score
        val banner = "Score: ${report.correctCount}/${report.totalQuestions} (${"%.1f".format(report.scorePercent)}%)"
        Imgproc.putText(
            annotated, banner, Point(10.0, (gridTop * 0.6).coerceAtLeast(20.0)),
            Imgproc.FONT_HERSHEY_SIMPLEX, 0.8, Scalar(0.0, 0.0, 0.0), 2
        )

        return annotated
    }

    private fun drawCheck(mat: Mat, center: Point, color: Scalar) {
        val s = 14.0
        Imgproc.line(mat, Point(center.x - s, center.y), Point(center.x - s / 3, center.y + s), color, 3)
        Imgproc.line(mat, Point(center.x - s / 3, center.y + s), Point(center.x + s, center.y - s), color, 3)
    }

    private fun drawCross(mat: Mat, center: Point, color: Scalar) {
        val s = 12.0
        Imgproc.line(mat, Point(center.x - s, center.y - s), Point(center.x + s, center.y + s), color, 3)
        Imgproc.line(mat, Point(center.x - s, center.y + s), Point(center.x + s, center.y - s), color, 3)
    }
}
