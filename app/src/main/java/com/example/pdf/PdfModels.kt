package com.example.pdf

import android.graphics.Bitmap
import android.graphics.Color

enum class ImageOutputFormat(val label: String, val extension: String, val mimeType: String) {
  PNG("PNG (Lossless)", "png", "image/png"),
  JPEG("JPEG (Compact)", "jpg", "image/jpeg"),
}

enum class ExportDpi(val dpi: Int, val label: String) {
  STANDARD_150(150, "150 DPI • Fast"),
  HIGH_200(200, "200 DPI • Sharp"),
  PRINT_300(300, "300 DPI • Print"),
}

enum class PageSizePreset(val label: String) {
  FIT_IMAGE("Fit to Image"),
  A4_PORTRAIT("A4 Portrait"),
  US_LETTER("US Letter"),
}

enum class PageMarginPreset(val label: String, val marginPt: Float) {
  NONE("No Margin", 0f),
  COMPACT("Compact (16 pt)", 16f),
  STANDARD("Standard (36 pt)", 36f),
}

enum class EditorToolMode(val label: String) {
  EDIT_TEXT("Edit Text"),
  ADD_TEXT("Add Text"),
  HIGHLIGHT("Highlight"),
  INK("Draw / Sign"),
}

enum class EditorFontChoice(val label: String) {
  PRESERVE_ORIGINAL("Original Font"),
  SANS("Clean Sans"),
  SERIF("Classic Serif"),
  MONO("Monospace"),
}

data class PdfPageThumbnail(
  val originalPageIndex: Int,
  val currentRotationDelta: Int = 0,
  val baseRotation: Int = 0,
  val bitmap: Bitmap? = null,
)

data class PdfTextBlock(
  val id: String,
  val pageIndex: Int,
  val originalText: String,
  val editedText: String,
  /** Left X in PDF user space (0 = left edge of CropBox) */
  val pdfX: Float,
  /** Bottom Y of bounding box in PDF user space (0 = bottom edge of CropBox) */
  val pdfY: Float,
  val pdfWidth: Float,
  val pdfHeight: Float,
  /** Exact text baseline Y in PDF user space */
  val baselineY: Float,
  val fontSizePt: Float,
  val fontName: String,
  val isBold: Boolean,
  val isItalic: Boolean,
  val isMonospace: Boolean = false,
  val isSerif: Boolean = false,
  val fontWeight: Int = if (isBold) 700 else 400,
  val embeddedFontPath: String? = null,
  val textColorInt: Int = Color.BLACK,
  val backgroundColorInt: Int = Color.WHITE,
  val isDeleted: Boolean = false,
  val fontOverride: EditorFontChoice = EditorFontChoice.PRESERVE_ORIGINAL,
  val customColorInt: Int? = null,
  val customFontSizePt: Float? = null,
) {
  val isModified: Boolean
    get() = isDeleted || editedText != originalText || customColorInt != null || customFontSizePt != null || fontOverride != EditorFontChoice.PRESERVE_ORIGINAL
}

data class PdfAddedText(
  val id: String,
  val pageIndex: Int,
  val text: String,
  val pdfX: Float,
  val pdfY: Float,
  val fontSizePt: Float,
  val colorInt: Int,
  val fontChoice: EditorFontChoice,
  val isBold: Boolean = false,
)

data class PdfHighlightItem(
  val id: String,
  val pageIndex: Int,
  val pdfX: Float,
  val pdfY: Float,
  val pdfWidth: Float,
  val pdfHeight: Float,
  val colorInt: Int,
)

data class PdfInkStroke(
  val id: String,
  val pageIndex: Int,
  val points: List<Pair<Float, Float>>,
  val strokeWidthPt: Float,
  val colorInt: Int,
)

data class EditorPageData(
  val pageIndex: Int,
  val totalPages: Int,
  val pageWidthPt: Float,
  val pageHeightPt: Float,
  val renderedBitmap: Bitmap,
  val textBlocks: List<PdfTextBlock>,
)
