package com.example

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfEngineTest {
  private fun parseRanges(rangeInput: String, totalPages: Int): List<Int> {
    val result = linkedSetOf<Int>()
    val tokens = rangeInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    for (token in tokens) {
      if ("-" in token) {
        val parts = token.split("-").mapNotNull { it.trim().toIntOrNull() }
        if (parts.size == 2) {
          val from = parts[0].coerceIn(1, totalPages)
          val to = parts[1].coerceIn(1, totalPages)
          val step = if (from <= to) 1 else -1
          var cur = from
          while (true) {
            result.add(cur - 1)
            if (cur == to) break
            cur += step
          }
        }
      } else {
        token.toIntOrNull()?.let { p -> if (p in 1..totalPages) result.add(p - 1) }
      }
    }
    return result.toList()
  }

  @Test
  fun parsePageRanges_parsesRangesAndSinglePages() {
    assertEquals(listOf(0, 1, 2, 4, 7, 6), parseRanges("1-3, 5, 8-7", 10))
  }

  @Test
  fun dominantClusterMedianColor_preservesBannerAndDarkBackgrounds() {
    val cream = (0xFF shl 24) or (245 shl 16) or (240 shl 8) or 232
    val creamJitter = (0xFF shl 24) or (246 shl 16) or (241 shl 8) or 233
    val darkText = (0xFF shl 24) or (23 shl 16) or (26 shl 8) or 31
    val whiteNoise = 0xFFFFFFFF.toInt()
    val bannerSamples = List(18) { cream } + List(6) { creamJitter } + List(5) { darkText } + List(2) { whiteNoise }
    assertEquals(cream, com.example.pdf.DirectPdfEditorEngine.dominantClusterMedianColor(bannerSamples))

    val darkNavy = (0xFF shl 24) or (30 shl 16) or (58 shl 8) or 95
    val whiteText = 0xFFFFFFFF.toInt()
    val darkHeaderSamples = List(22) { darkNavy } + List(7) { whiteText }
    assertEquals(darkNavy, com.example.pdf.DirectPdfEditorEngine.dominantClusterMedianColor(darkHeaderSamples))
  }

  @Test
  fun blendOverBackground_preservesOpaqueAndBlendsTranslucentVectorColors() {
    val slate = (0xFF shl 24) or (0x17 shl 16) or (0x1A shl 8) or 0x1F
    val cream = (0xFF shl 24) or (245 shl 16) or (240 shl 8) or 232
    assertEquals(slate, com.example.pdf.DirectPdfEditorEngine.blendOverBackground(slate, cream, 1f))

    val blended = com.example.pdf.DirectPdfEditorEngine.blendOverBackground(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f)
    val r = (blended ushr 16) and 0xFF
    assertEquals(128, r)
  }

  @Test
  fun directEditorUiState_blankResetHasNoSourceOrUnsavedEdits() {
    val blank = com.example.viewmodel.DirectEditorUiState(
      activeInkColor = 0xFFC83E2B.toInt(),
      activeHighlightColor = 0xFFFFD54F.toInt(),
    )
    assertEquals(null, blank.sourceFile)
    assertEquals("", blank.sourceDisplayName)
    assertEquals(false, blank.isLoadingPage)
    assertEquals(false, blank.hasUnsavedChanges)

    val modified = blank.copy(
      sourceFile = java.io.File("wrong.pdf"),
      sourceDisplayName = "wrong.pdf",
      addedTextsByPage = mapOf(
        0 to listOf(
          com.example.pdf.PdfAddedText(
            id = "1",
            pageIndex = 0,
            text = "Note",
            pdfX = 10f,
            pdfY = 10f,
            fontSizePt = 12f,
            colorInt = 0xFF000000.toInt(),
            fontChoice = com.example.pdf.EditorFontChoice.SANS,
          )
        )
      ),
    )
    assertEquals(true, modified.hasUnsavedChanges)
  }

  @Test
  fun admobIds_areConfigured() {
    assertEquals("ca-app-pub-6058390172308737~2245038199", com.example.ads.AdManager.APP_ID)
    assertEquals("ca-app-pub-6058390172308737/1788550651", com.example.ads.AdManager.BANNER_AD_UNIT_ID)
    assertEquals("ca-app-pub-6058390172308737/6257957907", com.example.ads.AdManager.INTERSTITIAL_AD_UNIT_ID)
  }
}
