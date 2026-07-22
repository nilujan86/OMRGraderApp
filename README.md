# OMR Grader (Android)

> **Corrections applied** (aligned with fixes previously made in the
> [CSEAlert](https://github.com/nilujan86/CSEAlert) project): added the
> committed Gradle wrapper (`gradlew`, `gradlew.bat`, `gradle-wrapper.jar`)
> so the project builds without any manual Gradle install; added a
> GitHub Actions `build.yml` that produces a downloadable debug APK with no
> local Android SDK setup; pinned Android Gradle Plugin to the same
> known-good `8.3.2` version; bumped `compileSdk`/`targetSdk` to `36`
> (Android 16) with the matching `suppressUnsupportedCompileSdk` flag; and
> added a `.gitignore` for build artifacts. GitHub's automated-access rules
> blocked me from reading CSEAlert's full commit history, so these are the
> concrete, verifiable fixes I could confirm from its `build.gradle` and
> README and apply here — flag anything else specific from that repo you
> want mirrored and I'll add it.


A native Android app (Kotlin) that grades multiple-choice answer sheets:
1. Capture/upload a photo of the **answer key** sheet.
2. Capture a photo of a **student's** sheet with the camera.
3. The app auto-detects the sheet's border, perspective-corrects it,
   reads which option (A/B/C/D...) is checked/filled for each question,
   compares to the key, and overlays a ✅/❌ on each question with a
   final score.

## How it works (pipeline)

1. **SheetDetector** – grayscale → blur → Canny edges → find the largest
   4-corner contour (the bold border printed on the template) → perspective
   warp to a fixed canonical size (1000×1400). No fiducial markers needed;
   it relies on detecting the sheet's own border, so lighting and a flat
   sheet matter more than perfect framing.
2. **GridAnalyzer** – divides the warped image into `numQuestions ×
   numOptions` cells (using the same layout constants as the printed
   template), thresholds each cell (Otsu), and measures what fraction of
   pixels are "dark". A cell above `markThreshold` (default 35%) counts as
   marked. Zero marks = blank, 2+ marks = "multiple marks" (flagged
   invalid).
3. **GradingEngine** – compares the key's marked option per question to
   the student's, counts correct answers, and draws check/cross marks plus
   a score banner on the student's (warped) image.

All of this runs with OpenCV (`org.opencv:opencv:4.9.0`, published on Maven
Central — no manual OpenCV SDK import needed).

## Printing the answer sheet template — **important**

Because there are no fiducial markers, the app finds the sheet by detecting
the **bold black rectangular border** printed around the grid, then maps
cells using fixed proportions. This means the **answer key and every
student sheet must be printed from the identical template** (same question
count / option count), or the cell positions won't line up.

Use the included generator to make a matching template:

```bash
cd templates
pip install pillow --break-system-packages
python generate_template.py --questions 20 --options 4 --out sheet.png
```

Print `sheet.png` at 100% scale (disable "fit to page" in your printer
dialog). Students fill in a tick/checkmark or shade the box for their
chosen option. Use the same file/settings for the teacher's answer key.

If you change `--questions`/`--options`, set the matching values in the
app's "Sheet Settings" card (Number of Questions / Options per Q) before
scanning.

## Building the app

### Via GitHub Actions (recommended — no local Android SDK setup)

1. Push this project to a GitHub repo (a workflow file is already included at
   `.github/workflows/build.yml`).
2. Go to the **Actions** tab → run the **Build APK** workflow (or just push
   to `main` — it runs automatically).
3. Download the debug APK from the run's **Artifacts** section and install
   it on a device (`adb install app-debug.apk`, or transfer + tap to
   install with "install unknown apps" allowed).

This builds with the committed Gradle wrapper (`./gradlew`), JDK 17, and
Android Gradle Plugin 8.3.2 — the same versions this project pins locally,
so CI and local builds stay in sync.

### Locally in Android Studio

1. Install **Android Studio** (Koala or newer) with JDK 17.
2. `File → Open` and select the `OMRGraderApp` folder.
3. Let Gradle sync (it uses the committed wrapper, so no manual Gradle
   install is needed — `./gradlew` will download the pinned Gradle 8.7
   distribution the first time you build).
4. Connect a physical Android device (recommended, for the camera) or use
   an emulator with a virtual camera, minSdk 24+.
5. Run the `app` configuration.

### If the OpenCV Maven Central artifact fails to resolve

OpenCV has published Android AARs directly to Maven Central since version
4.9.0 (`org.opencv:opencv`) — confirmed available at the pinned `4.9.0`
version used in `app/build.gradle`. If your Gradle sync can't find it (e.g.
very restricted network, or the coordinate changes in a future OpenCV
release), fall back to the classic approach:

1. Download the "OpenCV Android SDK" release from opencv.org.
2. `File → New → Import Module` in Android Studio, pointing at the SDK's
   `sdk` folder, and add it as a dependency of `app` instead of the Maven
   line in `app/build.gradle`.
3. Replace `OpenCVLoader.initLocal()` in `MainActivity.kt` with
   `OpenCVLoader.initDebug()` (the API used by the classic SDK).

## Project structure

```
app/src/main/java/com/omrgrader/app/
  MainActivity.kt              main flow: pick images, run grading
  ResultActivity.kt            shows annotated sheet + score
  camera/CameraCaptureActivity.kt   CameraX full-screen capture
  omr/
    GridConfig.kt               layout parameters (rows/cols/thresholds)
    SheetDetector.kt            border detection + perspective warp
    GridAnalyzer.kt             per-cell mark detection
    GradingEngine.kt            compare + annotate + score
  utils/ImageUtils.kt           bitmap/uri/mat conversions, save/export
templates/generate_template.py  printable answer-sheet generator
```

## Tuning tips

- **Marks not detected / detected when blank**: adjust `markThreshold` in
  `GridConfig.kt` (higher = requires darker/fuller marks).
- **Wrong cells picked up as marked**: increase `cellInsetFraction` so the
  analysis zone shrinks further away from the printed grid lines.
- **"Sheet not found" errors**: usually poor lighting, a folded/curled
  sheet, or the border partly out of frame. The camera screen's on-screen
  instruction reminds users to keep the whole border visible and flat.
- **More questions than fit on one page**: multi-page sheets aren't
  supported out of the box; either shrink cell height, use two columns, or
  extend `GridConfig`/`GridAnalyzer` for multi-page/multi-column layouts.

## Permissions

Only `CAMERA` is required (declared in `AndroidManifest.xml`); the app
requests it at runtime before opening the capture screen. Gallery uploads
use the system photo picker / `GetContent`, which needs no extra runtime
permission on modern Android versions.
