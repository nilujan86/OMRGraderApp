"""
Generates a printable answer-sheet template (PNG) that matches the
GridConfig used by the Android app's SheetDetector / GridAnalyzer.

Usage:
    pip install pillow --break-system-packages
    python generate_template.py --questions 20 --options 4 --out sheet_20q.png

Print the output at 100% scale (no "fit to page" scaling) on A4 or Letter.
Use the SAME generated file (same --questions/--options) for both the
answer key and every student sheet.
"""
import argparse
from PIL import Image, ImageDraw, ImageFont

# Must match GridConfig defaults in the Android app (GridConfig.kt)
WARPED_WIDTH = 1000
WARPED_HEIGHT = 1400
HEADER_FRACTION = 0.05
QUESTION_COL_FRACTION = 0.12
BORDER_MARGIN = 40  # extra page margin outside the detected border, purely cosmetic


def generate(num_questions: int, num_options: int, out_path: str):
    labels = [chr(ord('A') + i) for i in range(num_options)]

    page_w = WARPED_WIDTH + 2 * BORDER_MARGIN
    page_h = WARPED_HEIGHT + 2 * BORDER_MARGIN + 80  # extra space for title text

    img = Image.new("RGB", (page_w, page_h), "white")
    draw = ImageDraw.Draw(img)

    try:
        font = ImageFont.truetype("DejaVuSans-Bold.ttf", 28)
        font_small = ImageFont.truetype("DejaVuSans.ttf", 22)
    except Exception:
        font = ImageFont.load_default()
        font_small = font

    draw.text((BORDER_MARGIN, 15), "ANSWER SHEET", fill="black", font=font)
    draw.text((BORDER_MARGIN, 50), "Name: ____________________   Roll No: ________", fill="black", font=font_small)

    ox, oy = BORDER_MARGIN, BORDER_MARGIN + 80

    # Outer border -- this is the rectangle SheetDetector locates
    draw.rectangle(
        [ox, oy, ox + WARPED_WIDTH, oy + WARPED_HEIGHT],
        outline="black", width=6
    )

    grid_top = oy + int(HEADER_FRACTION * WARPED_HEIGHT)
    grid_left = ox + int(QUESTION_COL_FRACTION * WARPED_WIDTH)
    grid_width = WARPED_WIDTH - int(QUESTION_COL_FRACTION * WARPED_WIDTH)
    grid_height = WARPED_HEIGHT - int(HEADER_FRACTION * WARPED_HEIGHT)

    row_h = grid_height / num_questions
    col_w = grid_width / num_options

    # header row with option labels
    for c, label in enumerate(labels):
        cx = grid_left + c * col_w + col_w / 2
        draw.text((cx - 8, oy + 8), label, fill="black", font=font_small)

    # grid lines + question numbers + cells
    for q in range(num_questions + 1):
        y = grid_top + q * row_h
        draw.line([(grid_left, y), (grid_left + grid_width, y)], fill="black", width=2)

    for c in range(num_options + 1):
        x = grid_left + c * col_w
        draw.line([(x, grid_top), (x, grid_top + grid_height)], fill="black", width=2)

    # vertical line separating question-number column from grid
    draw.line([(ox, grid_top), (ox, oy + WARPED_HEIGHT)], fill="black", width=2)
    draw.line([(grid_left, oy), (grid_left, grid_top)], fill="black", width=2)

    for q in range(num_questions):
        y = grid_top + q * row_h + row_h / 2
        draw.text((ox + 10, y - 12), str(q + 1), fill="black", font=font_small)

    img.save(out_path, "PNG")
    print(f"Saved template to {out_path}")
    print(f"Grid: {num_questions} questions x {num_options} options")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--questions", type=int, default=20)
    parser.add_argument("--options", type=int, default=4)
    parser.add_argument("--out", type=str, default="answer_sheet_template.png")
    args = parser.parse_args()
    generate(args.questions, args.options, args.out)
