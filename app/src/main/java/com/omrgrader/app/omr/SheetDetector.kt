package com.omrgrader.app.omr

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max

/**
 * Finds the large rectangular grid border printed on the answer sheet template
 * and perspective-warps it into a fixed canonical size so cells can be
 * addressed by simple row/column math afterwards.
 */
object SheetDetector {

    class SheetNotFoundException(message: String) : Exception(message)

    /**
     * @param src input image (BGR, as loaded from a photo)
     * @param config target grid config, used for output canvas size
     * @return warped, perspective-corrected Mat (BGR) of size config.warpedWidth x config.warpedHeight
     */
    fun detectAndWarp(src: Mat, config: GridConfig): Mat {
        val gray = Mat()
        Imgproc.cvtColor(src, gray, Imgproc.COLOR_BGR2GRAY)

        val blurred = Mat()
        Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)

        val edges = Mat()
        Imgproc.Canny(blurred, edges, 50.0, 150.0)

        // dilate to close small gaps in the border
        val dilated = Mat()
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
        Imgproc.dilate(edges, dilated, kernel)

        val contours = ArrayList<MatOfPoint>()
        val hierarchy = Mat()
        Imgproc.findContours(
            dilated, contours, hierarchy,
            Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE
        )

        if (contours.isEmpty()) {
            throw SheetNotFoundException("No contours found. Make sure the whole answer sheet border is visible and well lit.")
        }

        // pick the largest 4-point-approximable contour
        var best: MatOfPoint2f? = null
        var bestArea = 0.0
        val imageArea = src.rows() * src.cols()

        for (c in contours) {
            val area = Imgproc.contourArea(c)
            if (area < imageArea * 0.15) continue // ignore small stuff

            val c2f = MatOfPoint2f(*c.toArray())
            val peri = Imgproc.arcLength(c2f, true)
            val approx = MatOfPoint2f()
            Imgproc.approxPolyDP(c2f, approx, 0.02 * peri, true)

            if (approx.total() == 4L && area > bestArea) {
                bestArea = area
                best = approx
            }
        }

        val quad = best ?: throw SheetNotFoundException(
            "Could not find the answer sheet's rectangular border. " +
                "Make sure all four corners of the printed border are visible, flat, and well lit."
        )

        val orderedPoints = orderCorners(quad.toArray())

        val srcPts = MatOfPoint2f(*orderedPoints)
        val dstPts = MatOfPoint2f(
            Point(0.0, 0.0),
            Point((config.warpedWidth - 1).toDouble(), 0.0),
            Point((config.warpedWidth - 1).toDouble(), (config.warpedHeight - 1).toDouble()),
            Point(0.0, (config.warpedHeight - 1).toDouble())
        )

        val transform = Imgproc.getPerspectiveTransform(srcPts, dstPts)
        val warped = Mat()
        Imgproc.warpPerspective(
            src, warped, transform,
            Size(config.warpedWidth.toDouble(), config.warpedHeight.toDouble())
        )

        gray.release(); blurred.release(); edges.release(); dilated.release(); hierarchy.release()

        return warped
    }

    /** Orders 4 arbitrary points as top-left, top-right, bottom-right, bottom-left */
    private fun orderCorners(pts: Array<Point>): Array<Point> {
        val sums = pts.map { it.x + it.y }
        val diffs = pts.map { it.y - it.x }

        val topLeft = pts[sums.indexOf(sums.min())]
        val bottomRight = pts[sums.indexOf(sums.max())]
        val topRight = pts[diffs.indexOf(diffs.min())]
        val bottomLeft = pts[diffs.indexOf(diffs.max())]

        return arrayOf(topLeft, topRight, bottomRight, bottomLeft)
    }
}
