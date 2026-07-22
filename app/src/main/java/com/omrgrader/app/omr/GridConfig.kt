package com.omrgrader.app.omr

import java.io.Serializable

/**
 * Describes the layout of the printed answer sheet template.
 *
 * The template must have a bold rectangular border drawn around the
 * grid area (this is what SheetDetector locates and perspective-corrects).
 * Inside that border the grid is divided evenly into [numQuestions] rows
 * and [numOptions] columns. Students place a tick / checkmark / filled
 * box inside the cell for the option they choose.
 *
 * marginTop/marginLeft/marginRight/marginBottom let you reserve space
 * inside the border for a header row (option labels A/B/C/D) and a
 * question-number column, expressed as a fraction (0..1) of the
 * warped image's height/width.
 */
data class GridConfig(
    val numQuestions: Int = 20,
    val numOptions: Int = 4,
    val optionLabels: List<String> = listOf("A", "B", "C", "D"),
    // canonical size we warp the detected sheet into
    val warpedWidth: Int = 1000,
    val warpedHeight: Int = 1400,
    // fraction of warped image reserved for header (option labels) at the top
    val headerFraction: Double = 0.05,
    // fraction of warped image width reserved on the left for question numbers
    val questionColFraction: Double = 0.12,
    // fraction of each cell shrunk on every side before analyzing (avoids grid lines)
    val cellInsetFraction: Double = 0.15,
    // fraction of cell pixels that must be "dark" for it to count as marked
    val markThreshold: Double = 0.35
) : Serializable
