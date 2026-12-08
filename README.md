# Offline PDF Editor

**Offline PDF Editor** (`com.ismailtg_pdf.editor.offlineapp`) is an Android Jetpack Compose application for viewing, directly editing, converting, merging, splitting, and organizing PDF documents **100% offline on-device**.

- **Platform:** Android (`minSdk 24`, `targetSdk 36`, `compileSdk 36`)
- **UI Framework:** Kotlin + Jetpack Compose (Material Design 3)
- **PDF Engine:** `pdfbox-android` with embedded TrueType font preservation (`PdfFontPreserver`)
- **Output Storage:** Direct Phone Memory export (`Downloads/OfflinePDFEditor/` for PDFs, `Pictures/OfflinePDFEditor/` for images)

---

## App Walkthrough

### 1. Launch & Privacy Gate (`IntroGateScreen`)
- Displays the app logo and version badge (`BuildConfig.VERSION_NAME`).
- Requires reviewing and accepting the Privacy Policy on first launch before entering the workspace.
- All PDFs, images, and edits remain strictly on the user's device.

### 2. Studio Home & Tools Hub (`HomeScreen`, `ToolsHubScreen`)
- Quick-launch cards for every PDF utility, recent documents, sample PDF creation, and direct access to **Settings & About**.
- Adaptive layout supports both bottom `NavigationBar` (phones) and side `NavigationRail` (tablets/foldables `>= 600dp`).

### 3. Direct Format-Preserving PDF Editor (`DirectEditorScreen`)
- **In-Place Inline Text Editing:** Tap any detected text line on the page to edit directly inside the live docked editor strip while preserving the original PDF font family, font weight, color, and baseline alignment.
- **Embedded Font Extraction & Preservation:** `PdfFontPreserver` extracts embedded TrueType fonts (synthesizing Unicode `cmap` tables for subset fonts when needed) and performs reverse `/ToUnicode` encoding so edited text matches original styling—including multilingual/Arabic/Latin documents.
- **Annotations & Markups:**
  - **Add Text:** Place new text boxes with custom size, color, font (`Auto`, `Sans`, `Serif`, `Mono`), and bold toggle.
  - **Highlight:** Highlight blocks or rectangular regions.
  - **Ink Draw:** Single-finger freehand drawing over zoomed pages.
- **Precision Controls:** Pinch-to-zoom (`1x`–`5x`), pan, Undo/Redo stack (up to 30 snapshots), toggleable text-box guides, and 1-tap **Save** directly to `Downloads/OfflinePDFEditor/`.

### 4. Converters (`PdfToImageScreen`, `ImageToPdfScreen`)
- **PDF to Image:** Pick a device or workspace PDF, select specific pages with thumbnails + fullscreen zoom preview, choose format (`PNG`, `JPEG`, `WEBP`) and resolution (`DPI`), and export to `Pictures/OfflinePDFEditor/`.
- **Image to PDF:** Uses the zero-permission Android Photo Picker (`PickMultipleVisualMedia`), supports page reordering, page size & margin presets, and optional lossless PNG embedding for crisp text.

### 5. Page Organizers (`MergePdfScreen`, `SplitPdfScreen`, `RotatePdfScreen`)
- **Merge PDFs:** Combine multiple PDFs in any custom queue order while preserving original fonts and layouts.
- **Split & Extract:** Extract selected pages into a new PDF or split into fixed page-count chunks.
- **Rotate & Organize:** Rotate individual or all pages (`-90°` / `+90°`), preview rotations fullscreen, reorder/remove pages, and save.

### 6. Workspace & File Sharing (`WorkspaceScreen`)
- Indexed locally with **Room** (`AppDatabase` / `WorkspaceDao`).
- Pin important documents, preview fullscreen with zoom, export via Storage Access Framework (`CreateDocument`), or share via `FileProvider`.

---

## Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Single-activity Compose entry point (edge-to-edge)
├── PdfStudioApplication.kt          # Initializes PDFBoxResourceLoader
├── ads/
│   └── AdManager.kt                 # Background AdMob init, Adaptive Banner & cooldown Interstitials
├── data/local/
│   ├── AppDatabase.kt               # Room database definition
│   ├── AppPreferences.kt            # DataStore privacy consent persistence
│   ├── WorkspaceDao.kt              # Room DAO queries
│   ├── WorkspaceDocumentEntity.kt   # Workspace item schema
│   └── WorkspaceRepository.kt       # MediaStore phone memory export, SAF & FileProvider helpers
├── pdf/
│   ├── DirectPdfEditorEngine.kt     # Direct content-stream text replacement & page rendering
│   ├── PdfConverterEngine.kt        # PDF <-> Image conversion engine
│   ├── PdfFontPreserver.kt          # Embedded TTF extraction, cmap synthesis & reverse encoding
│   ├── PdfModels.kt                 # Editor/tool domain models
│   └── PdfToolsEngine.kt            # Merge, split, rotate & sample PDF operations
├── ui/
│   ├── PdfStudioNavGraph.kt         # Adaptive Scaffold, NavHost, NavigationBar/Rail & Banner slot
│   ├── components/
│   │   ├── StudioComponents.kt      # Reusable cards, pickers & result banners
│   │   └── ZoomableComponents.kt    # Pinch-to-zoom PDF/image dialogs & viewport
│   └── screens/
│       ├── IntroGateScreen.kt
│       ├── HomeScreen.kt
│       ├── ToolsHubScreen.kt
│       ├── DirectEditorScreen.kt
│       ├── PdfToImageScreen.kt
│       ├── ImageToPdfScreen.kt
│       ├── MergePdfScreen.kt
│       ├── SplitPdfScreen.kt
│       ├── RotatePdfScreen.kt
│       ├── WorkspaceScreen.kt
│       └── SettingsScreen.kt
└── viewmodel/
    ├── StudioViewModel.kt
    ├── DirectEditorViewModel.kt
    ├── ConverterViewModel.kt
    └── PdfToolsViewModel.kt
```

---

## Tech Stack & Dependencies

- **Kotlin** (`2.4.21`) & **AGP** (`9.1.1`)
- **Jetpack Compose BOM** (`2024.09.00`) + Material 3 + Navigation Compose (`2.8.9`)
- **Room** (`2.7.0`) with KSP + **DataStore Preferences** (`1.1.7`)
- **PdfBox-Android** (`2.0.27.0`)
- **Coil Compose** (`2.7.0`)
- **Google Mobile Ads SDK** (`24.1.0`)

---

## Build & Release Setup

### Prerequisites
- Android SDK (`ANDROID_SDK_ROOT` configured; `compileSdk = 36`, `minSdk = 24`)
- Java 11+

### Build Debug APK
```bash
./gradlew :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk` (exported copy also maintained at `apk_export/Offline_PDF_Editor_signed.apk`).

### Build Signed Release App Bundle / APK (Local)
The `release` signing configuration in `app/build.gradle.kts` reads credentials from environment variables (`keyAlias = "upload"`):

```bash
export KEYSTORE_PATH="/path/to/my-upload-key.jks"
export STORE_PASSWORD="your-store-password"
export KEY_PASSWORD="your-key-password"

./gradlew :app:bundleRelease
# or
./gradlew :app:assembleRelease
```

### Automated GitHub Actions Release Workflow (`.github/workflows/android-release.yml`)
1. Generate a release keystore (if you do not already have one, using alias `upload`):
   ```bash
   keytool -genkey -v -keystore my-upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
   ```
2. Convert the `.jks` file to Base64:
   ```bash
   base64 -w 0 my-upload-key.jks
   ```
3. In your GitHub repository, go to **Settings → Secrets and variables → Actions** and add these 3 secrets:
   - `KEYSTORE_BASE64` — Base64 string of `my-upload-key.jks`
   - `STORE_PASSWORD` — Keystore password
   - `KEY_PASSWORD` — Key password for alias `upload`
4. Trigger **Android Release Build & Sign** manually from the **Actions** tab (`Run workflow`), or push a tag like `v1.0.0` to build and publish signed `.aab` and `.apk` files automatically.

### ProGuard / R8
Release keep rules are configured in `app/proguard-rules.pro` for `com.tom_roush.pdfbox.**`, `com.tom_roush.fontbox.**`, and `com.google.android.gms.ads.**`.

---

## Permissions & Play Policy Notes

- **Zero Broad Media Permissions:** Photo selection uses Android Photo Picker (`ActivityResultContracts.PickVisualMedia`); PDF opening/export uses Storage Access Framework (`OpenDocument` / `CreateDocument`); phone-memory saves on Android 10+ use scoped `MediaStore` (`WRITE_EXTERNAL_STORAGE` is strictly capped at `maxSdkVersion="28"`).
- **Network Permissions:** `INTERNET` and `ACCESS_NETWORK_STATE` are used for Google AdMob delivery when online; all PDF/image processing works offline and banner/interstitial slots fail silently with zero UI disruption when offline.

---

## Developer Info

- **Developer:** Ismail Nurul Islam
- **Country:** Bangladesh
- **Email:** ranahossain82@gmail.com
- **Website:** https://ismailtgdeveloper.blogspot.com
- **Privacy Policy:** https://ismailtgdeveloper.blogspot.com/p/privacy-policy-offline-pdf-editor.html
