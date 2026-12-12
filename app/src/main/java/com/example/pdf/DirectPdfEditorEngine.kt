package com.example.pdf

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.R
import com.example.data.local.WorkspaceRepository
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.contentstream.operator.color.SetNonStrokingColor
import com.tom_roush.pdfbox.contentstream.operator.color.SetNonStrokingColorN
import com.tom_roush.pdfbox.contentstream.operator.color.SetNonStrokingColorSpace
import com.tom_roush.pdfbox.contentstream.operator.color.SetNonStrokingDeviceCMYKColor
import com.tom_roush.pdfbox.contentstream.operator.color.SetNonStrokingDeviceGrayColor
import com.tom_roush.pdfbox.contentstream.operator.color.SetNonStrokingDeviceRGBColor
import com.tom_roush.pdfbox.contentstream.operator.color.SetStrokingColor
import com.tom_roush.pdfbox.contentstream.operator.color.SetStrokingColorN
import com.tom_roush.pdfbox.contentstream.operator.color.SetStrokingColorSpace
import com.tom_roush.pdfbox.contentstream.operator.color.SetStrokingDeviceCMYKColor
import com.tom_roush.pdfbox.contentstream.operator.color.SetStrokingDeviceGrayColor
import com.tom_roush.pdfbox.contentstream.operator.color.SetStrokingDeviceRGBColor
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.IdentityHashMap
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Direct Format-Preserving Offline PDF Editor Engine.
 *
 * Extracts exact text runs, font metadata, sizes, and coordinates from existing PDF pages
 * without rasterizing the document. When saving edits, it attempts direct content-stream
 * token replacement with the original PDFont first, falling back to exact background-matched
 * vector masking + matched/embedded font placement at the exact baseline when subsetted
 * fonts lack newly added glyphs.
 */
class DirectPdfEditorEngine(
  private val context: Context,
  private val repository: WorkspaceRepository,
) {

  suspend fun loadEditorPage(
    pdfFile: File,
    pageIndex: Int,
    renderWidthPx: Int = 1280,
  ): EditorPageData = withContext(Dispatchers.IO) {
    val renderedBitmap: Bitmap
    val totalPages: Int

    ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
      PdfRenderer(pfd).use { renderer ->
        totalPages = renderer.pageCount
        require(totalPages > 0) { "PDF contains no pages." }
        val safeIdx = pageIndex.coerceIn(0, totalPages - 1)
        val cappedLongSide = safeBitmapTargetLongSide(renderWidthPx)
        renderedBitmap = renderer.openPage(safeIdx).use { page ->
          val longSide = max(page.width, page.height).coerceAtLeast(1)
          val scale = cappedLongSide.toFloat() / longSide.toFloat()
          val w = (page.width * scale).toInt().coerceAtLeast(1)
          val h = (page.height * scale).toInt().coerceAtLeast(1)
          val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
          Canvas(bmp).drawColor(Color.WHITE)
          page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          bmp
        }
      }
    }

    val safeIdx = pageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
    val extracted = PDDocument.load(pdfFile).use { doc ->
      val fontIndex = PdfFontPreserver.buildDocumentFontIndex(doc)
      val pdPage = doc.getPage(safeIdx)
      val crop = pdPage.cropBox ?: pdPage.mediaBox
      val rot = ((pdPage.rotation % 360) + 360) % 360
      val displayW = if (rot == 90 || rot == 270) crop.height else crop.width
      val displayH = if (rot == 90 || rot == 270) crop.width else crop.height

      val stripper = LayoutTextStripper(safeIdx, displayW, displayH, fontIndex)
      stripper.startPage = safeIdx + 1
      stripper.endPage = safeIdx + 1
      stripper.getText(doc)

      val ttfPathCache = IdentityHashMap<PDFont, String?>()
      val sampledBlocks = stripper.blocks.map { block ->
        val bg = sampleBackgroundColor(renderedBitmap, block, displayW, displayH)
        val alpha = stripper.blockAlphas[block.id] ?: 1f
        val vectorColor = if (block.textColorInt != Color.TRANSPARENT) {
          blendOverBackground(block.textColorInt, bg, alpha)
        } else {
          Color.TRANSPARENT
        }
        val fg = if (vectorColor != Color.TRANSPARENT &&
          abs(luminance(vectorColor) - luminance(bg)) > 16f
        ) {
          vectorColor
        } else {
          val sampled = sampleTextColor(renderedBitmap, block, displayW, displayH, bg)
          if (sampled != Color.TRANSPARENT) sampled else if (vectorColor != Color.TRANSPARENT) vectorColor else Color.rgb(34, 34, 34)
        }
        val verifiedWeight = when {
          !block.isBold -> block.fontWeight
          verifyBoldStrokeWeight(renderedBitmap, block, displayW, displayH, bg, block.fontName) -> block.fontWeight
          else -> 400
        }
        val blockFont = stripper.blockFonts[block.id]
        val ttfPath = if (blockFont != null) {
          if (ttfPathCache.containsKey(blockFont)) {
            ttfPathCache[blockFont]
          } else {
            val resolved = PdfFontPreserver.extractUsableTtfPath(context, blockFont, fontIndex)
            ttfPathCache[blockFont] = resolved
            resolved
          }
        } else null

        block.copy(
          backgroundColorInt = bg,
          textColorInt = fg,
          fontWeight = verifiedWeight,
          isBold = verifiedWeight >= 600,
          embeddedFontPath = ttfPath,
        )
      }

      Triple(displayW, displayH, sampledBlocks)
    }

    EditorPageData(
      pageIndex = safeIdx,
      totalPages = totalPages,
      pageWidthPt = extracted.first,
      pageHeightPt = extracted.second,
      renderedBitmap = renderedBitmap,
      textBlocks = extracted.third,
    )
  }

  private class LayoutTextStripper(
    private val pageIndex: Int,
    private val displayWidthPt: Float,
    private val displayHeightPt: Float,
    private val fontIndex: DocumentFontIndex,
  ) : PDFTextStripper() {

    val blocks = mutableListOf<PdfTextBlock>()
    val blockFonts = HashMap<String, PDFont>()
    val blockAlphas = HashMap<String, Float>()
    private val positionColors = IdentityHashMap<TextPosition, Int>()
    private val positionAlphas = IdentityHashMap<TextPosition, Float>()
    private val positionStrokeBold = IdentityHashMap<TextPosition, Boolean>()

    init {
      sortByPosition = true
      // PDFTextStripper's base LegacyPDFStreamEngine omits color operators, causing
      // graphicsState.nonStrokingColor to always default to pure black (0x000000).
      // Register all PDF color operators so exact RGB/CMYK/Gray vector colors are preserved.
      addOperator(SetStrokingColorSpace())
      addOperator(SetNonStrokingColorSpace())
      addOperator(SetStrokingDeviceCMYKColor())
      addOperator(SetNonStrokingDeviceCMYKColor())
      addOperator(SetNonStrokingDeviceRGBColor())
      addOperator(SetStrokingDeviceRGBColor())
      addOperator(SetNonStrokingDeviceGrayColor())
      addOperator(SetStrokingDeviceGrayColor())
      addOperator(SetStrokingColor())
      addOperator(SetStrokingColorN())
      addOperator(SetNonStrokingColor())
      addOperator(SetNonStrokingColorN())
    }

    override fun processTextPosition(text: TextPosition) {
      val tpFont = text.font
      val tpUni = text.unicode
      val tpCodes = text.characterCodes
      if (tpFont != null && !tpUni.isNullOrEmpty() && tpCodes != null && tpCodes.isNotEmpty()) {
        PdfFontPreserver.recordObservedTextPosition(tpFont, tpUni, tpCodes[0], fontIndex)
      }
      val mode = runCatching { graphicsState.textState.renderingMode }.getOrNull()
      val isStrokeOnly = mode == RenderingMode.STROKE || mode == RenderingMode.STROKE_CLIP
      val isInvisible = mode == RenderingMode.NEITHER || mode == RenderingMode.NEITHER_CLIP
      val rgbInt = if (isInvisible) {
        Color.TRANSPARENT
      } else {
        runCatching {
          val gs = graphicsState
          val pdColor = if (isStrokeOnly) gs.strokingColor else gs.nonStrokingColor
          if (pdColor.isPattern || pdColor.colorSpace == null) {
            Color.TRANSPARENT
          } else {
            val rgb = pdColor.toRGB()
            (0xFF shl 24) or (rgb and 0xFFFFFF)
          }
        }.getOrDefault(Color.TRANSPARENT)
      }
      if (rgbInt != Color.TRANSPARENT) {
        positionColors[text] = rgbInt
        val alpha = runCatching {
          if (isStrokeOnly) graphicsState.alphaConstant.toFloat()
          else graphicsState.nonStrokeAlphaConstant.toFloat()
        }.getOrDefault(1f).coerceIn(0f, 1f)
        positionAlphas[text] = alpha
      }
      if (mode == RenderingMode.FILL_STROKE || mode == RenderingMode.FILL_STROKE_CLIP) {
        positionStrokeBold[text] = true
      }
      super.processTextPosition(text)
    }

    override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
      if (textPositions.isEmpty() || text.isBlank()) return

      // Split into visually cohesive line segments if there are huge horizontal tab gaps,
      // or an explicit mid-line color/style change on non-whitespace glyphs.
      val segments = mutableListOf<MutableList<TextPosition>>()
      var currentSeg = mutableListOf<TextPosition>()
      var lastVisibleStyled: TextPosition? = null

      for (tp in textPositions) {
        if (tp.unicode.isNullOrEmpty()) continue
        val tpVisible = !tp.unicode.isNullOrBlank()
        if (currentSeg.isEmpty()) {
          currentSeg.add(tp)
          if (tpVisible) lastVisibleStyled = tp
        } else {
          val prev = currentSeg.last()
          val prevEnd = prev.xDirAdj + prev.widthDirAdj
          val gap = tp.xDirAdj - prevEnd
          val spaceThreshold = max(prev.widthOfSpace * 3.2f, prev.fontSizeInPt * 1.4f)
          val sameLine = abs(tp.yDirAdj - prev.yDirAdj) < max(prev.fontSizeInPt * 0.45f, 3f)
          val sameFontSize = abs(tp.fontSizeInPt - prev.fontSizeInPt) < 1.5f

          val ref = lastVisibleStyled
          val sameColorAndWeight = if (!tpVisible || ref == null) {
            true
          } else {
            val c1 = positionColors[ref]
            val c2 = positionColors[tp]
            val colorMatch = if (c1 != null && c2 != null) colorDistance(c1, c2) <= 32 else true
            val styleMatch = if (ref.font === tp.font) {
              true
            } else {
              val n1 = ref.font?.name?.substringAfter('+').orEmpty().lowercase()
              val n2 = tp.font?.name?.substringAfter('+').orEmpty().lowercase()
              (n1.contains("bold") == n2.contains("bold")) &&
                ((n1.contains("italic") || n1.contains("oblique")) == (n2.contains("italic") || n2.contains("oblique")))
            }
            colorMatch && styleMatch
          }

          if (sameLine && sameFontSize && gap < spaceThreshold && sameColorAndWeight) {
            currentSeg.add(tp)
            if (tpVisible) lastVisibleStyled = tp
          } else {
            segments.add(currentSeg)
            currentSeg = mutableListOf(tp)
            lastVisibleStyled = if (tpVisible) tp else null
          }
        }
      }
      if (currentSeg.isNotEmpty()) segments.add(currentSeg)

      for (seg in segments) {
        val rawStr = seg.joinToString("") { it.unicode }.trimEnd()
        if (rawStr.isBlank()) continue

        val first = seg.first()
        val last = seg.last()
        val leftX = max(0f, seg.minOf { it.xDirAdj })
        val rightX = min(displayWidthPt, max(last.xDirAdj + last.widthDirAdj, leftX + 4f))
        val baselineFromTop = seg.map { it.yDirAdj }.average().toFloat()

        val fontNameRaw = first.font?.name ?: "Helvetica"
        val cleanFontName = fontNameRaw.substringAfter('+')
        val lower = cleanFontName.lowercase()
        val descriptor = first.font?.fontDescriptor
        val fontWeightDesc = descriptor?.fontWeight ?: 0f
        val explicitRegular = lower.contains("regular") || lower.contains("normal") ||
          lower.contains("light") || lower.contains("book")
        val explicitMedium = lower.contains("medium") || lower.contains("-med")
        val explicitSemiBold = lower.contains("semibold") || lower.contains("demibold")
        val explicitHeavyBold = lower.contains("extrabold") || lower.contains("heavy") ||
          lower.endsWith("black") || lower.contains("-black") || lower.contains("_black") ||
          (lower.contains("bold") && !explicitSemiBold)
        val strokeBold = seg.any { positionStrokeBold[it] == true }
        val resolvedWeightInt = when {
          explicitHeavyBold || strokeBold -> 700
          explicitSemiBold -> 600
          explicitMedium -> 500
          explicitRegular -> 400
          fontWeightDesc >= 680f -> 700
          fontWeightDesc >= 560f -> 600
          fontWeightDesc >= 480f -> 500
          fontWeightDesc > 0f -> 400
          descriptor?.isForceBold == true -> 600
          else -> 400
        }
        val isBold = resolvedWeightInt >= 600
        val isItalic = (descriptor?.isItalic == true) ||
          lower.contains("italic") || lower.contains("oblique")

        // Only detect fixed-pitch by advance width when BOTH narrow & wide letters are present
        // (avoids falsely classifying proportional tabular digits/IBANs as monospace).
        val letterPositions = seg.filter {
          val ch = it.unicode?.firstOrNull()
          ch != null && ch.isLetter() && it.widthDirAdj > 0.2f
        }
        val hasNarrowLetter = letterPositions.any { (it.unicode.firstOrNull() ?: ' ') in "iltIrfj" }
        val hasWideLetter = letterPositions.any { (it.unicode.firstOrNull() ?: ' ') in "mwMWGOQ" }
        val isFixedPitchByWidth = if (letterPositions.size >= 6 && hasNarrowLetter && hasWideLetter) {
          val widths = letterPositions.map { it.widthDirAdj }
          val avgW = widths.average().toFloat()
          val spread = (widths.maxOrNull() ?: 0f) - (widths.minOrNull() ?: 0f)
          avgW > 0.5f && (spread / avgW) < 0.12f
        } else false

        val isMonospace = (descriptor?.isFixedPitch == true) ||
          lower.contains("courier") || lower.contains("mono") || lower.contains("consol") ||
          lower.contains("typewriter") || lower.contains("fixed") || lower.contains("menlo") ||
          lower.contains("inconsolata") || lower.contains("jetbrains") || isFixedPitchByWidth

        val isSerif = !isMonospace && (
          (descriptor?.isSerif == true) ||
            lower.contains("times") || lower.contains("serif") || lower.contains("georgia") ||
            lower.contains("garamond") || lower.contains("cambria") || lower.contains("palatino") ||
            lower.contains("roman") || lower.contains("tinos") || lower.contains("baskerville") ||
            lower.contains("caslon") || lower.contains("century") || lower.contains("charter") ||
            lower.contains("minion") || lower.contains("bookman") || lower.contains("book antiqua")
          )

        val matchedBaseFont = when {
          isMonospace -> if (isBold) PDType1Font.COURIER_BOLD else PDType1Font.COURIER
          isSerif -> if (isBold) PDType1Font.TIMES_BOLD else PDType1Font.TIMES_ROMAN
          else -> if (isBold) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA
        }

        val pdfWidth = (rightX - leftX).coerceAtLeast(8f)
        val rawFontSize = first.fontSizeInPt.coerceAtLeast(1f)
        val unitWidth = runCatching { matchedBaseFont.getStringWidth(rawStr) / 1000f }.getOrDefault(0f)
        val widthEstPt = if (unitWidth > 0.5f && rawStr.length >= 3) pdfWidth / unitWidth else rawFontSize

        val actualGlyphH = seg.maxOf { it.heightDir }
        val hasAscenderOrCap = rawStr.any { ch ->
          ch.isUpperCase() || ch.isDigit() || ch in "bdfhkltBDFHKLT!?"
        }
        val capDivisor = when {
          isMonospace && hasAscenderOrCap -> 0.62f
          hasAscenderOrCap -> 0.72f
          else -> 0.52f
        }
        val heightEstPt = if (actualGlyphH > 1.5f) actualGlyphH / capDivisor else rawFontSize

        val fontSize = when {
          rawFontSize > max(widthEstPt, heightEstPt) * 1.25f ->
            ((widthEstPt + heightEstPt) / 2f).coerceIn(5.5f, 72f)
          rawFontSize < min(widthEstPt, heightEstPt) * 0.72f ->
            ((widthEstPt + heightEstPt) / 2f).coerceIn(5.5f, 72f)
          unitWidth > 0.5f && rawStr.length >= 6 && rawFontSize > widthEstPt * 1.18f ->
            widthEstPt.coerceIn(5.5f, 72f)
          else -> rawFontSize.coerceIn(5.5f, 72f)
        }

        val effectiveH = max(actualGlyphH * 1.06f, fontSize * 0.80f)

        // Tight vertical bounds around actual glyphs including full descender depth
        val topFromTop = (baselineFromTop - effectiveH).coerceAtLeast(0f)
        val bottomFromTop = (baselineFromTop + fontSize * 0.21f).coerceAtMost(displayHeightPt)

        // Convert to bottom-left origin coordinates matching page display size
        val pdfYBottom = (displayHeightPt - bottomFromTop).coerceAtLeast(0f)
        val pdfBaselineY = (displayHeightPt - baselineFromTop).coerceAtLeast(0f)
        val pdfHeight = (bottomFromTop - topFromTop).coerceAtLeast(fontSize * 0.92f)

        val firstVisible = seg.firstOrNull { !it.unicode.isNullOrBlank() }
        val exactVectorColor = firstVisible?.let { positionColors[it] } ?: Color.TRANSPARENT
        val exactAlpha = firstVisible?.let { positionAlphas[it] } ?: 1f

        val blockId = UUID.randomUUID().toString()
        first.font?.let { blockFonts[blockId] = it }
        blockAlphas[blockId] = exactAlpha
        blocks.add(
          PdfTextBlock(
            id = blockId,
            pageIndex = pageIndex,
            originalText = rawStr,
            editedText = rawStr,
            pdfX = leftX,
            pdfY = pdfYBottom,
            pdfWidth = pdfWidth,
            pdfHeight = pdfHeight,
            baselineY = pdfBaselineY,
            fontSizePt = fontSize,
            fontName = cleanFontName,
            isBold = isBold,
            isItalic = isItalic,
            isMonospace = isMonospace,
            isSerif = isSerif,
            fontWeight = resolvedWeightInt,
            textColorInt = exactVectorColor,
          )
        )
      }
    }
  }

  private fun sampleBackgroundColor(
    bitmap: Bitmap,
    block: PdfTextBlock,
    pageW: Float,
    pageH: Float,
  ): Int {
    val scaleX = bitmap.width / pageW.coerceAtLeast(1f)
    val scaleY = bitmap.height / pageH.coerceAtLeast(1f)

    val topPx = ((pageH - (block.pdfY + block.pdfHeight)) * scaleY).toInt()
    val bottomPx = ((pageH - block.pdfY) * scaleY).toInt()
    val leftPx = (block.pdfX * scaleX).toInt()
    val rightPx = ((block.pdfX + block.pdfWidth) * scaleX).toInt()

    val maxX = bitmap.width - 1
    val maxY = bitmap.height - 1
    val midY = ((topPx + bottomPx) / 2).coerceIn(0, maxY)
    val upperY = (topPx + ((bottomPx - topPx) * 0.35f).toInt()).coerceIn(0, maxY)
    val lowerY = (topPx + ((bottomPx - topPx) * 0.72f).toInt()).coerceIn(0, maxY)

    val samples = ArrayList<Int>(40)

    fun addPx(x: Int, y: Int) {
      samples.add(bitmap.getPixel(x.coerceIn(0, maxX), y.coerceIn(0, maxY)))
    }

    // Close perimeter ring around the text box (1-3px outside edges)
    addPx(leftPx - 2, upperY)
    addPx(leftPx - 2, midY)
    addPx(leftPx - 2, lowerY)
    addPx(leftPx - 5, midY)
    addPx(rightPx + 2, upperY)
    addPx(rightPx + 2, midY)
    addPx(rightPx + 2, lowerY)
    addPx(rightPx + 5, midY)

    val hSpan = (rightPx - leftPx).coerceAtLeast(4)
    for (i in 0..5) {
      val x = leftPx + (hSpan * i) / 5
      addPx(x, topPx - 2)
      addPx(x, bottomPx + 2)
    }

    // Interior whitespace samples across the box (immune to stepping outside colored table cells)
    for (i in 1..14) {
      val x = leftPx + (hSpan * i) / 15
      addPx(x, upperY)
      addPx(x, lowerY)
    }

    return dominantClusterMedianColor(samples)
  }

  private fun sampleTextColor(
    bitmap: Bitmap,
    block: PdfTextBlock,
    pageW: Float,
    pageH: Float,
    bgColor: Int,
  ): Int {
    val scaleX = bitmap.width / pageW.coerceAtLeast(1f)
    val scaleY = bitmap.height / pageH.coerceAtLeast(1f)
    val leftPx = (block.pdfX * scaleX).toInt().coerceIn(0, bitmap.width - 1)
    val rightPx = ((block.pdfX + block.pdfWidth) * scaleX).toInt().coerceIn(leftPx + 1, bitmap.width)
    val topPx = ((pageH - (block.pdfY + block.pdfHeight)) * scaleY).toInt().coerceIn(0, bitmap.height - 1)
    val bottomPx = ((pageH - block.pdfY) * scaleY).toInt().coerceIn(topPx + 1, bitmap.height)

    val bgLum = luminance(bgColor)
    val stepX = max(1, (rightPx - leftPx) / 64)
    val stepY = max(1, (bottomPx - topPx) / 20)
    val candidates = mutableListOf<Pair<Float, Int>>()

    for (x in leftPx until rightPx step stepX) {
      for (y in topPx until bottomPx step stepY) {
        val px = bitmap.getPixel(x, y)
        val diff = abs(luminance(px) - bgLum)
        if (diff > 22f) {
          candidates.add(diff to px)
        }
      }
    }
    if (candidates.isEmpty()) return Color.TRANSPARENT
    val topCluster = candidates.sortedByDescending { it.first }
      .take(max(3, candidates.size / 4))
      .map { it.second }
    val reds = topCluster.map { Color.red(it) }.sorted()
    val greens = topCluster.map { Color.green(it) }.sorted()
    val blues = topCluster.map { Color.blue(it) }.sorted()
    val mid = topCluster.size / 2
    return Color.rgb(reds[mid], greens[mid], blues[mid])
  }

  private fun verifyBoldStrokeWeight(
    bitmap: Bitmap,
    block: PdfTextBlock,
    pageW: Float,
    pageH: Float,
    bgColor: Int,
    fontName: String,
  ): Boolean {
    val lower = fontName.lowercase()
    if (lower.contains("bold") || lower.contains("semibold") || lower.contains("heavy") ||
      lower.endsWith("black") || lower.contains("-black") || lower.contains("_black")
    ) {
      return true
    }
    val scaleX = bitmap.width / pageW.coerceAtLeast(1f)
    val scaleY = bitmap.height / pageH.coerceAtLeast(1f)
    val leftPx = (block.pdfX * scaleX).toInt().coerceIn(0, bitmap.width - 1)
    val rightPx = ((block.pdfX + block.pdfWidth) * scaleX).toInt().coerceIn(leftPx + 1, bitmap.width)
    val topPx = ((pageH - (block.pdfY + block.pdfHeight)) * scaleY).toInt().coerceIn(0, bitmap.height - 1)
    val bottomPx = ((pageH - block.pdfY) * scaleY).toInt().coerceIn(topPx + 1, bitmap.height)
    val bgLum = luminance(bgColor)
    var total = 0
    var dark = 0
    val stepX = max(1, (rightPx - leftPx) / 36)
    val stepY = max(1, (bottomPx - topPx) / 10)
    for (x in leftPx until rightPx step stepX) {
      for (y in topPx until bottomPx step stepY) {
        total++
        if (abs(luminance(bitmap.getPixel(x, y)) - bgLum) > 45f) dark++
      }
    }
    return total > 0 && (dark.toFloat() / total) >= 0.36f
  }

  private fun luminance(c: Int): Float =
    0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)

  companion object {
    internal fun colorDistance(c1: Int, c2: Int): Int =
      abs(((c1 ushr 16) and 0xFF) - ((c2 ushr 16) and 0xFF)) +
        abs(((c1 ushr 8) and 0xFF) - ((c2 ushr 8) and 0xFF)) +
        abs((c1 and 0xFF) - (c2 and 0xFF))

    internal fun blendOverBackground(fgRgb: Int, bgRgb: Int, alpha: Float): Int {
      val a = alpha.coerceIn(0f, 1f)
      if (a >= 0.99f) return (0xFF shl 24) or (fgRgb and 0xFFFFFF)
      val fr = (fgRgb ushr 16) and 0xFF
      val fg = (fgRgb ushr 8) and 0xFF
      val fb = fgRgb and 0xFF
      val br = (bgRgb ushr 16) and 0xFF
      val bg = (bgRgb ushr 8) and 0xFF
      val bb = bgRgb and 0xFF
      val r = (fr * a + br * (1f - a)).roundToInt().coerceIn(0, 255)
      val g = (fg * a + bg * (1f - a)).roundToInt().coerceIn(0, 255)
      val b = (fb * a + bb * (1f - a)).roundToInt().coerceIn(0, 255)
      return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    internal fun dominantClusterMedianColor(samples: List<Int>): Int {
      if (samples.isEmpty()) return 0xFFFFFFFF.toInt()
      val buckets = HashMap<Int, MutableList<Int>>()
      for (c in samples) {
        val r = (c ushr 16) and 0xFF
        val g = (c ushr 8) and 0xFF
        val b = c and 0xFF
        val key = ((r shr 2) shl 12) or ((g shr 2) shl 6) or (b shr 2)
        buckets.getOrPut(key) { ArrayList() }.add(c)
      }
      val winningBucket = buckets.values.maxByOrNull { it.size } ?: samples
      val seed = winningBucket.first()
      val sr = (seed ushr 16) and 0xFF
      val sg = (seed ushr 8) and 0xFF
      val sb = seed and 0xFF
      val cluster = samples.filter { c ->
        val dr = abs(((c ushr 16) and 0xFF) - sr)
        val dg = abs(((c ushr 8) and 0xFF) - sg)
        val db = abs((c and 0xFF) - sb)
        dr + dg + db <= 12
      }.ifEmpty { winningBucket }
      val reds = cluster.map { (it ushr 16) and 0xFF }.sorted()
      val greens = cluster.map { (it ushr 8) and 0xFF }.sorted()
      val blues = cluster.map { it and 0xFF }.sorted()
      val mid = cluster.size / 2
      return (0xFF shl 24) or (reds[mid] shl 16) or (greens[mid] shl 8) or blues[mid]
    }
  }

  /**
   * Saves all format-preserving direct edits, added text, highlights, and vector ink strokes
   * directly into a valid offline PDF file while leaving all untouched content and fonts intact.
   */
  suspend fun saveEditedPdf(
    sourcePdf: File,
    outputName: String,
    editedBlocksByPage: Map<Int, List<PdfTextBlock>>,
    addedTextsByPage: Map<Int, List<PdfAddedText>>,
    highlightsByPage: Map<Int, List<PdfHighlightItem>>,
    inkStrokesByPage: Map<Int, List<PdfInkStroke>>,
  ): File = withContext(Dispatchers.IO) {
    val outFile = repository.createUniquePdfFile(outputName)
    PDDocument.load(sourcePdf).use { doc ->
      val fontIndex = PdfFontPreserver.buildDocumentFontIndex(doc)
      var unicodeSansFont: PDType0Font? = null
      var unicodeMonoFont: PDType0Font? = null
      var metricSansFont: PDType0Font? = null
      var metricSerifFont: PDType0Font? = null
      var metricMonoFont: PDType0Font? = null

      @SuppressLint("ResourceType")
      fun loadFontStream(docRef: PDDocument, fontResId: Int): PDType0Font {
        return context.resources.openRawResource(fontResId).use {
          PDType0Font.load(docRef, it)
        }
      }

      fun getUnicodeSans(): PDType0Font {
        unicodeSansFont?.let { return it }
        return loadFontStream(doc, R.font.plus_jakarta_sans).also { unicodeSansFont = it }
      }

      fun getUnicodeMono(): PDType0Font {
        unicodeMonoFont?.let { return it }
        return loadFontStream(doc, R.font.jetbrains_mono).also { unicodeMonoFont = it }
      }

      fun getMetricSans(): PDType0Font {
        metricSansFont?.let { return it }
        return loadFontStream(doc, R.font.arimo).also { metricSansFont = it }
      }

      fun getMetricSerif(): PDType0Font {
        metricSerifFont?.let { return it }
        return loadFontStream(doc, R.font.tinos).also { metricSerifFont = it }
      }

      fun getMetricMono(): PDType0Font {
        metricMonoFont?.let { return it }
        return loadFontStream(doc, R.font.cousine).also { metricMonoFont = it }
      }

      val touchedPages = (
        editedBlocksByPage.keys +
          addedTextsByPage.keys +
          highlightsByPage.keys +
          inkStrokesByPage.keys
        ).distinct()

      for (pageIdx in touchedPages) {
        if (pageIdx !in 0 until doc.numberOfPages) continue
        val page = doc.getPage(pageIdx)
        val allPageBlocks = editedBlocksByPage[pageIdx].orEmpty()
        val modifiedBlocks = allPageBlocks.filter { it.isModified }
        val occurrenceCounts = allPageBlocks.groupingBy { it.originalText.trim() }.eachCount()

        val crop = page.cropBox ?: page.mediaBox
        val rot = ((page.rotation % 360) + 360) % 360
        val displayW = if (rot == 90 || rot == 270) crop.height else crop.width
        val displayH = if (rot == 90 || rot == 270) crop.width else crop.height
        val rightMarginPt = min(14f, displayW * 0.03f)

        // 1) Attempt exact in-stream operator replacement only for unique single-line edits that stay inside bounds
        val remainingBlocks = mutableListOf<PdfTextBlock>()
        for (block in modifiedBlocks) {
          val maxSingleLineW = (displayW - block.pdfX - rightMarginPt).coerceAtLeast(24f)
          val estEditedW = block.pdfWidth * (block.editedText.length.coerceAtLeast(1).toFloat() / block.originalText.length.coerceAtLeast(1))
          val fitsInSingleLine = !block.editedText.contains('\n') &&
            (estEditedW * 1.04f) <= maxSingleLineW
          val isUniqueOnPage = (occurrenceCounts[block.originalText.trim()] ?: 0) <= 1

          val replacedInStream = if (!block.isDeleted &&
            isUniqueOnPage &&
            fitsInSingleLine &&
            block.customColorInt == null &&
            block.customFontSizePt == null &&
            block.fontOverride == EditorFontChoice.PRESERVE_ORIGINAL
          ) {
            tryDirectStreamTextReplacement(doc, page, block.originalText, block.editedText, fontIndex)
          } else {
            false
          }
          if (!replacedInStream) {
            remainingBlocks.add(block)
          }
        }

        val pageHighlights = highlightsByPage[pageIdx].orEmpty()
        val pageAddedTexts = addedTextsByPage[pageIdx].orEmpty()
        val pageInk = inkStrokesByPage[pageIdx].orEmpty()

        if (remainingBlocks.isEmpty() && pageHighlights.isEmpty() && pageAddedTexts.isEmpty() && pageInk.isEmpty()) {
          continue
        }

        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
          // Normalize coordinate transform so display-space coordinates align even on rotated pages
          cs.saveGraphicsState()
          applyDisplaySpaceTransform(cs, crop, rot)

          // 2) Precision format-preserving edits wrapped safely inside page bounds
          for (block in remainingBlocks) {
            val maxBlockWidthPt = (displayW - block.pdfX - rightMarginPt).coerceAtLeast(24f)
            val padX = 0.7f
            val padY = 0.5f
            setNonStrokingIntColor(cs, block.backgroundColorInt)
            cs.addRect(
              (block.pdfX - padX).coerceAtLeast(0f),
              (block.pdfY - padY).coerceAtLeast(0f),
              min(block.pdfWidth + padX * 2f, maxBlockWidthPt + padX),
              block.pdfHeight + padY * 2f,
            )
            cs.fill()

            if (!block.isDeleted && block.editedText.isNotEmpty()) {
              val targetSize = block.customFontSizePt ?: block.fontSizePt
              val targetColor = block.customColorInt ?: block.textColorInt

              val sameFamilyFonts = if (block.fontOverride == EditorFontChoice.PRESERVE_ORIGINAL) {
                findSameFamilyPdfFonts(page, block.fontName, fontIndex)
              } else {
                emptyList()
              }
              val primaryOrigFont = sameFamilyFonts.firstOrNull()

              val fallbackFont = resolveFallbackFontForBlock(
                block = block,
                text = block.editedText,
                getMetricSans = ::getMetricSans,
                getMetricSerif = ::getMetricSerif,
                getMetricMono = ::getMetricMono,
                getUnicodeSans = ::getUnicodeSans,
                getUnicodeMono = ::getUnicodeMono,
              )

              val origWidthWithPrimary = primaryOrigFont?.let {
                PdfFontPreserver.measureWidthWithIndex(it, block.originalText, targetSize, fontIndex)
              }
              val origWidthAtSize = origWidthWithPrimary
                ?: measureTextWidthPt(fallbackFont, block.originalText, targetSize)

              val hScale = if (block.customFontSizePt == null &&
                block.fontOverride == EditorFontChoice.PRESERVE_ORIGINAL &&
                block.originalText.length >= 3 &&
                origWidthAtSize > 2f
              ) {
                (block.pdfWidth / origWidthAtSize).coerceIn(0.75f, 1.15f)
              } else {
                1f
              }

              val wrapMeasureFont = primaryOrigFont?.takeIf { origWidthWithPrimary != null } ?: fallbackFont
              val wrappedLines = wrapPdfTextLines(
                text = block.editedText,
                font = wrapMeasureFont,
                fontSizePt = targetSize,
                maxWidthPt = maxBlockWidthPt / hScale,
                fontIndex = fontIndex,
              )
              val lineStep = targetSize * 1.18f

              wrappedLines.forEachIndexed { idx, line ->
                val lineBaselineY = (block.baselineY - idx * lineStep).coerceAtLeast(4f)
                val lineW = (PdfFontPreserver.measureWidthWithIndex(wrapMeasureFont, line, targetSize, fontIndex)
                  ?: measureTextWidthPt(fallbackFont, line, targetSize)) * hScale
                if (idx > 0 || lineW > block.pdfWidth) {
                  setNonStrokingIntColor(cs, block.backgroundColorInt)
                  cs.addRect(
                    (block.pdfX - padX).coerceAtLeast(0f),
                    (lineBaselineY - targetSize * 0.22f).coerceAtLeast(0f),
                    min(lineW + padX * 2f, maxBlockWidthPt + padX),
                    targetSize * 1.08f,
                  )
                  cs.fill()
                }
                if (line.isNotEmpty()) {
                  setNonStrokingIntColor(cs, targetColor)
                  if (block.fontOverride == EditorFontChoice.PRESERVE_ORIGINAL && sameFamilyFonts.isNotEmpty()) {
                    PdfFontPreserver.drawLinePreservingFonts(
                      cs = cs,
                      primaryFont = primaryOrigFont,
                      sameFamilyFonts = sameFamilyFonts,
                      fallbackFont = fallbackFont,
                      line = line,
                      fontSizePt = targetSize,
                      hScale = hScale,
                      x = block.pdfX,
                      baselineY = lineBaselineY,
                      fontIndex = fontIndex,
                    )
                  } else {
                    cs.beginText()
                    cs.setFont(fallbackFont, targetSize)
                    if (abs(hScale - 1f) > 0.015f) {
                      cs.setHorizontalScaling(hScale * 100f)
                    }
                    cs.newLineAtOffset(block.pdfX, lineBaselineY)
                    cs.showText(line)
                    if (abs(hScale - 1f) > 0.015f) {
                      cs.setHorizontalScaling(100f)
                    }
                    cs.endText()
                  }
                }
              }
            }
          }

          // 3) Translucent vector highlights
          if (pageHighlights.isNotEmpty()) {
            val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.34f }
            cs.saveGraphicsState()
            cs.setGraphicsStateParameters(gs)
            for (hl in pageHighlights) {
              setNonStrokingIntColor(cs, hl.colorInt)
              cs.addRect(hl.pdfX, hl.pdfY, hl.pdfWidth, hl.pdfHeight)
              cs.fill()
            }
            cs.restoreGraphicsState()
          }

          // 4) Newly inserted vector text annotations (wrapped strictly inside page width)
          for (added in pageAddedTexts) {
            if (added.text.isBlank()) continue
            val font = resolveFontForChoice(
              choice = added.fontChoice,
              isBold = added.isBold,
              text = added.text,
              getMetricSans = ::getMetricSans,
              getMetricSerif = ::getMetricSerif,
              getMetricMono = ::getMetricMono,
              getUnicodeSans = ::getUnicodeSans,
              getUnicodeMono = ::getUnicodeMono,
            )
            setNonStrokingIntColor(cs, added.colorInt)
            val maxAddedWidthPt = (displayW - added.pdfX - rightMarginPt).coerceAtLeast(24f)
            val lines = wrapPdfTextLines(added.text, font, added.fontSizePt, maxAddedWidthPt)
            val lineHeight = added.fontSizePt * 1.25f
            lines.forEachIndexed { lineIdx, line ->
              if (line.isNotEmpty()) {
                cs.beginText()
                cs.setFont(font, added.fontSizePt)
                cs.newLineAtOffset(added.pdfX, (added.pdfY - lineIdx * lineHeight).coerceAtLeast(4f))
                cs.showText(line)
                cs.endText()
              }
            }
          }

          // 5) Freehand vector ink / signature strokes
          for (stroke in pageInk) {
            if (stroke.points.size < 2) continue
            setStrokingIntColor(cs, stroke.colorInt)
            cs.setLineWidth(stroke.strokeWidthPt)
            cs.setLineCapStyle(1) // Round cap
            cs.setLineJoinStyle(1) // Round join
            val firstPt = stroke.points.first()
            cs.moveTo(firstPt.first.coerceIn(0f, displayW), firstPt.second.coerceIn(0f, displayH))
            for (pt in stroke.points.drop(1)) {
              cs.lineTo(pt.first.coerceIn(0f, displayW), pt.second.coerceIn(0f, displayH))
            }
            cs.stroke()
          }

          cs.restoreGraphicsState()
        }
      }

      doc.save(outFile)
    }

    val finalPageCount = PDDocument.load(outFile).use { it.numberOfPages }
    repository.registerDocument(
      file = outFile,
      mimeType = "application/pdf",
      toolTag = "Direct Edited",
      pageCount = finalPageCount,
    )
    outFile
  }

  /**
   * Attempts true in-place content stream replacement of a matching `Tj` or `TJ` operator
   * using the page's exact embedded/standard `PDFont`. Returns true only if the exact string
   * token was found AND the original font can encode every character of `newText`.
   */
  private fun tryDirectStreamTextReplacement(
    doc: PDDocument,
    page: PDPage,
    oldText: String,
    newText: String,
    fontIndex: DocumentFontIndex,
  ): Boolean {
    return runCatching {
      val parser = PDFStreamParser(page)
      parser.parse()
      val tokens = parser.tokens
      val resources = page.resources
      if (resources != null && replaceTokensInList(tokens, resources, oldText, newText, fontIndex)) {
        val updatedStream = PDStream(doc)
        updatedStream.createOutputStream(COSName.FLATE_DECODE).use { out ->
          ContentStreamWriter(out).writeTokens(tokens)
        }
        page.setContents(updatedStream)
        return true
      }
      if (resources != null) {
        val visited = HashSet<PDFormXObject>()
        if (replaceInFormXObjects(resources, oldText, newText, visited, fontIndex)) {
          return true
        }
      }
      false
    }.getOrDefault(false)
  }

  private fun replaceInFormXObjects(
    resources: PDResources,
    oldText: String,
    newText: String,
    visited: MutableSet<PDFormXObject>,
    fontIndex: DocumentFontIndex,
  ): Boolean {
    for (name in resources.xObjectNames) {
      val xObj = runCatching { resources.getXObject(name) }.getOrNull() ?: continue
      if (xObj is PDFormXObject && visited.add(xObj)) {
        val formParser = PDFStreamParser(xObj)
        formParser.parse()
        val formTokens = formParser.tokens
        val formRes = xObj.resources ?: resources
        if (replaceTokensInList(formTokens, formRes, oldText, newText, fontIndex)) {
          xObj.contentStream.createOutputStream(COSName.FLATE_DECODE).use { out ->
            ContentStreamWriter(out).writeTokens(formTokens)
          }
          return true
        }
        if (xObj.resources != null && replaceInFormXObjects(xObj.resources, oldText, newText, visited, fontIndex)) {
          return true
        }
      }
    }
    return false
  }

  private fun replaceTokensInList(
    tokens: MutableList<Any>,
    resources: PDResources,
    oldText: String,
    newText: String,
    fontIndex: DocumentFontIndex,
  ): Boolean {
    val trimmedOld = oldText.trim()
    var currentFont: PDFont? = null
    var currentFontSize = 12f
    data class TextOpSpan(val tokenIdx: Int, val opName: String, val font: PDFont, val decoded: String)
    var btRun = mutableListOf<TextOpSpan>()

    fun flushBtRun(): Boolean {
      if (btRun.size >= 2) {
        val combined = btRun.joinToString("") { it.decoded }
        if (combined == oldText || combined.trim() == trimmedOld) {
          val firstSpan = btRun.first()
          if (btRun.all { it.font === firstSpan.font }) {
            val lead = combined.takeWhile { it == ' ' }
            val trail = combined.takeLastWhile { it == ' ' }
            val finalStr = if (combined == oldText) newText else "$lead${newText.trim()}$trail"
            val encoded = PdfFontPreserver.encodeStringForPdfFont(firstSpan.font, finalStr, fontIndex)
            if (encoded != null) {
              val firstArg = tokens[firstSpan.tokenIdx - 1]
              if (firstArg is COSString) {
                firstArg.setValue(encoded)
              } else if (firstArg is COSArray) {
                firstArg.clear()
                firstArg.add(COSString(encoded))
              }
              for (other in btRun.drop(1)) {
                val otherArg = tokens[other.tokenIdx - 1]
                if (otherArg is COSString) {
                  otherArg.setValue(ByteArray(0))
                } else if (otherArg is COSArray) {
                  otherArg.clear()
                }
              }
              return true
            }
          }
        }
      }
      btRun = mutableListOf()
      return false
    }

    for (i in tokens.indices) {
      val token = tokens[i]
      if (token is Operator) {
        when (token.name) {
          "BT", "ET", "Tm", "T*", "TD" -> {
            if (flushBtRun()) return true
          }
          "Td" -> {
            val dy = if (i >= 1 && tokens[i - 1] is COSNumber) (tokens[i - 1] as COSNumber).floatValue() else 1f
            val dx = if (i >= 2 && tokens[i - 2] is COSNumber) (tokens[i - 2] as COSNumber).floatValue() else 0f
            if (abs(dy) >= 0.5f || dx < -2f || dx > currentFontSize * 1.5f) {
              if (flushBtRun()) return true
            }
          }
          "rg", "RG", "g", "G", "k", "K", "sc", "SC", "scn", "SCN", "cs", "CS" -> {
            if (flushBtRun()) return true
          }
          "Tf" -> {
            if (flushBtRun()) return true
            if (i >= 1 && tokens[i - 1] is COSNumber) {
              currentFontSize = (tokens[i - 1] as COSNumber).floatValue().coerceAtLeast(1f)
            }
            if (i >= 2 && tokens[i - 2] is COSName) {
              val fontKey = tokens[i - 2] as COSName
              currentFont = runCatching { resources.getFont(fontKey) }.getOrNull()
            }
          }
          "Tj" -> {
            val prev = if (i >= 1) tokens[i - 1] else null
            val font = currentFont
            if (prev is COSString && font != null) {
              val decoded = PdfFontPreserver.decodeCosString(prev, font)
              if (decoded == oldText || decoded.trim() == trimmedOld) {
                val lead = decoded.takeWhile { it == ' ' }
                val trail = decoded.takeLastWhile { it == ' ' }
                val finalStr = if (decoded == oldText) newText else "$lead${newText.trim()}$trail"
                val encoded = PdfFontPreserver.encodeStringForPdfFont(font, finalStr, fontIndex)
                if (encoded != null) {
                  prev.setValue(encoded)
                  return true
                }
              } else if (decoded.isNotEmpty()) {
                btRun.add(TextOpSpan(i, "Tj", font, decoded))
              }
            }
          }
          "TJ" -> {
            val prev = if (i >= 1) tokens[i - 1] else null
            val font = currentFont
            if (prev is COSArray && font != null) {
              val sb = StringBuilder()
              for (elem in prev) {
                if (elem is COSString) {
                  sb.append(PdfFontPreserver.decodeCosString(elem, font))
                }
              }
              val decoded = sb.toString()
              if (decoded == oldText || decoded.trim() == trimmedOld) {
                val lead = decoded.takeWhile { it == ' ' }
                val trail = decoded.takeLastWhile { it == ' ' }
                val finalStr = if (decoded == oldText) newText else "$lead${newText.trim()}$trail"
                val encoded = PdfFontPreserver.encodeStringForPdfFont(font, finalStr, fontIndex)
                if (encoded != null) {
                  prev.clear()
                  prev.add(COSString(encoded))
                  return true
                }
              } else if (decoded.isNotEmpty()) {
                btRun.add(TextOpSpan(i, "TJ", font, decoded))
              }
            }
          }
        }
      }
    }
    if (flushBtRun()) return true
    return false
  }

  private fun canEncode(font: PDFont, text: String): Boolean {
    return runCatching {
      font.encode(text)
      true
    }.getOrDefault(false)
  }

  private fun findSameFamilyPdfFonts(
    page: PDPage,
    cleanFontName: String,
    fontIndex: DocumentFontIndex,
  ): List<PDFont> {
    val result = mutableListOf<PDFont>()
    val seen = IdentityHashMap<PDFont, Boolean>()
    val res = page.resources
    if (res != null) {
      for (name in res.fontNames) {
        val f = runCatching { res.getFont(name) }.getOrNull() ?: continue
        val candClean = f.name?.substringAfter('+').orEmpty().trim()
        if (candClean.equals(cleanFontName, ignoreCase = true) && !seen.containsKey(f)) {
          seen[f] = true
          result.add(f)
        }
      }
    }
    fontIndex.fontsByCleanName[cleanFontName.lowercase()].orEmpty().forEach { f ->
      if (!seen.containsKey(f)) {
        seen[f] = true
        result.add(f)
      }
    }
    return result
  }

  private fun resolveFallbackFontForBlock(
    block: PdfTextBlock,
    text: String,
    getMetricSans: () -> PDType0Font,
    getMetricSerif: () -> PDType0Font,
    getMetricMono: () -> PDType0Font,
    getUnicodeSans: () -> PDType0Font,
    getUnicodeMono: () -> PDType0Font,
  ): PDFont {
    if (block.fontOverride == EditorFontChoice.PRESERVE_ORIGINAL) {
      val matchedType1 = when {
        block.isMonospace -> when {
          block.isBold && block.isItalic -> PDType1Font.COURIER_BOLD_OBLIQUE
          block.isBold -> PDType1Font.COURIER_BOLD
          block.isItalic -> PDType1Font.COURIER_OBLIQUE
          else -> PDType1Font.COURIER
        }
        block.isSerif -> when {
          block.isBold && block.isItalic -> PDType1Font.TIMES_BOLD_ITALIC
          block.isBold -> PDType1Font.TIMES_BOLD
          block.isItalic -> PDType1Font.TIMES_ITALIC
          else -> PDType1Font.TIMES_ROMAN
        }
        else -> when {
          block.isBold && block.isItalic -> PDType1Font.HELVETICA_BOLD_OBLIQUE
          block.isBold -> PDType1Font.HELVETICA_BOLD
          block.isItalic -> PDType1Font.HELVETICA_OBLIQUE
          else -> PDType1Font.HELVETICA
        }
      }
      if (canEncode(matchedType1, text)) return matchedType1
      val metricMatched = when {
        block.isMonospace -> getMetricMono()
        block.isSerif -> getMetricSerif()
        else -> getMetricSans()
      }
      if (canEncode(metricMatched, text)) return metricMatched
      val unicodeMatched = if (block.isMonospace) getUnicodeMono() else getUnicodeSans()
      return if (canEncode(unicodeMatched, text)) unicodeMatched else matchedType1
    }

    return resolveFontForChoice(
      choice = block.fontOverride,
      isBold = block.isBold,
      text = text,
      getMetricSans = getMetricSans,
      getMetricSerif = getMetricSerif,
      getMetricMono = getMetricMono,
      getUnicodeSans = getUnicodeSans,
      getUnicodeMono = getUnicodeMono,
    )
  }

  private fun measureTextWidthPt(
    font: PDFont,
    text: String,
    fontSizePt: Float,
    fontIndex: DocumentFontIndex? = null,
  ): Float {
    if (fontIndex != null) {
      PdfFontPreserver.measureWidthWithIndex(font, text, fontSizePt, fontIndex)?.let { return it }
    }
    return runCatching { font.getStringWidth(text) / 1000f * fontSizePt }
      .getOrElse { text.length * fontSizePt * 0.55f }
  }

  private fun wrapPdfTextLines(
    text: String,
    font: PDFont,
    fontSizePt: Float,
    maxWidthPt: Float,
    fontIndex: DocumentFontIndex? = null,
  ): List<String> {
    val result = mutableListOf<String>()
    val safeMax = maxWidthPt.coerceAtLeast(fontSizePt * 2f)
    for (paragraph in text.split("\n")) {
      if (paragraph.isEmpty()) {
        result.add("")
        continue
      }
      val words = paragraph.split(Regex("(?<=\\s)|(?=\\s+)"))
      val current = StringBuilder()
      for (token in words) {
        if (token.isEmpty()) continue
        val candidate = current.toString() + token
        if (current.isNotEmpty() && measureTextWidthPt(font, candidate.trimEnd(), fontSizePt, fontIndex) > safeMax) {
          result.add(current.toString().trimEnd())
          current.clear()
          val trimmed = token.trimStart()
          if (measureTextWidthPt(font, trimmed, fontSizePt, fontIndex) > safeMax) {
            // Hard-break a single long token that exceeds max page width
            for (ch in trimmed) {
              if (current.isNotEmpty() && measureTextWidthPt(font, current.toString() + ch, fontSizePt, fontIndex) > safeMax) {
                result.add(current.toString())
                current.clear()
              }
              current.append(ch)
            }
          } else {
            current.append(trimmed)
          }
        } else {
          if (current.isEmpty() && token.isBlank()) continue
          current.append(token)
        }
      }
      if (current.isNotEmpty()) {
        result.add(current.toString().trimEnd())
      }
    }
    return if (result.isEmpty()) listOf("") else result
  }

  private fun resolveFontForChoice(
    choice: EditorFontChoice,
    isBold: Boolean,
    text: String,
    getMetricSans: () -> PDType0Font,
    getMetricSerif: () -> PDType0Font,
    getMetricMono: () -> PDType0Font,
    getUnicodeSans: () -> PDType0Font,
    getUnicodeMono: () -> PDType0Font,
  ): PDFont {
    val type1Candidate = when (choice) {
      EditorFontChoice.SERIF -> if (isBold) PDType1Font.TIMES_BOLD else PDType1Font.TIMES_ROMAN
      EditorFontChoice.MONO -> if (isBold) PDType1Font.COURIER_BOLD else PDType1Font.COURIER
      EditorFontChoice.SANS, EditorFontChoice.PRESERVE_ORIGINAL ->
        if (isBold) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA
    }
    if (canEncode(type1Candidate, text)) return type1Candidate
    val metricCandidate = when (choice) {
      EditorFontChoice.SERIF -> getMetricSerif()
      EditorFontChoice.MONO -> getMetricMono()
      EditorFontChoice.SANS, EditorFontChoice.PRESERVE_ORIGINAL -> getMetricSans()
    }
    if (canEncode(metricCandidate, text)) return metricCandidate
    val unicodeFallback = if (choice == EditorFontChoice.MONO) getUnicodeMono() else getUnicodeSans()
    return if (canEncode(unicodeFallback, text)) unicodeFallback else type1Candidate
  }

  private fun applyDisplaySpaceTransform(
    cs: PDPageContentStream,
    crop: PDRectangle,
    rotation: Int,
  ) {
    // Translate to CropBox origin first, then rotate if page has rotation metadata
    when (rotation) {
      90 -> {
        cs.transform(com.tom_roush.pdfbox.util.Matrix(0f, -1f, 1f, 0f, crop.lowerLeftX, crop.upperRightY))
      }
      180 -> {
        cs.transform(com.tom_roush.pdfbox.util.Matrix(-1f, 0f, 0f, -1f, crop.upperRightX, crop.upperRightY))
      }
      270 -> {
        cs.transform(com.tom_roush.pdfbox.util.Matrix(0f, 1f, -1f, 0f, crop.upperRightX, crop.lowerLeftY))
      }
      else -> {
        if (crop.lowerLeftX != 0f || crop.lowerLeftY != 0f) {
          cs.transform(com.tom_roush.pdfbox.util.Matrix.getTranslateInstance(crop.lowerLeftX, crop.lowerLeftY))
        }
      }
    }
  }

  private fun setNonStrokingIntColor(cs: PDPageContentStream, colorInt: Int) {
    cs.setNonStrokingColor(
      Color.red(colorInt) / 255f,
      Color.green(colorInt) / 255f,
      Color.blue(colorInt) / 255f,
    )
  }

  private fun setStrokingIntColor(cs: PDPageContentStream, colorInt: Int) {
    cs.setStrokingColor(
      Color.red(colorInt) / 255f,
      Color.green(colorInt) / 255f,
      Color.blue(colorInt) / 255f,
    )
  }

  /**
   * Generates a clean multi-section editable PDF locally so users can immediately test
   * Direct Format-Preserving Editing even without external files on the device.
   */
  suspend fun createSampleEditablePdf(outputName: String = "Sample_Invoice_Studio"): File =
    withContext(Dispatchers.IO) {
      val outFile = repository.createUniquePdfFile(outputName)
      PDDocument().use { doc ->
        val page = PDPage(PDRectangle.A4)
        doc.addPage(page)

        PDPageContentStream(doc, page).use { cs ->
          // Header banner tint
          cs.setNonStrokingColor(0.96f, 0.94f, 0.91f)
          cs.addRect(36f, 700f, 523f, 105f)
          cs.fill()

          // Accent bar
          cs.setNonStrokingColor(0.784f, 0.243f, 0.169f)
          cs.addRect(36f, 700f, 6f, 105f)
          cs.fill()

          // Title
          cs.setNonStrokingColor(0.09f, 0.10f, 0.12f)
          cs.beginText()
          cs.setFont(PDType1Font.HELVETICA_BOLD, 22f)
          cs.newLineAtOffset(56f, 765f)
          cs.showText("STUDIO PROJECT PROPOSAL")
          cs.endText()

          // Subtitle
          cs.setNonStrokingColor(0.32f, 0.35f, 0.40f)
          cs.beginText()
          cs.setFont(PDType1Font.HELVETICA, 11f)
          cs.newLineAtOffset(56f, 742f)
          cs.showText("Document ID: STU-2026-048  |  Prepared Offline")
          cs.endText()

          cs.beginText()
          cs.setFont(PDType1Font.TIMES_ITALIC, 11f)
          cs.newLineAtOffset(56f, 720f)
          cs.showText("Tap any line of text in Direct Editor to modify without altering layout.")
          cs.endText()

          // Section 1
          cs.setNonStrokingColor(0.14f, 0.32f, 0.48f)
          cs.beginText()
          cs.setFont(PDType1Font.HELVETICA_BOLD, 14f)
          cs.newLineAtOffset(40f, 650f)
          cs.showText("1. Client & Deliverable Summary")
          cs.endText()

          cs.setNonStrokingColor(0.10f, 0.10f, 0.10f)
          val lines = listOf(
            "Client Organization: Northwind Design Collective",
            "Primary Contact: Nadia Rahman",
            "Delivery Window: 14 Business Days",
            "Estimated Budget: $2,450.00 USD",
          )
          lines.forEachIndexed { idx, line ->
            cs.beginText()
            cs.setFont(PDType1Font.TIMES_ROMAN, 12f)
            cs.newLineAtOffset(40f, 622f - idx * 22f)
            cs.showText(line)
            cs.endText()
          }

          // Divider
          cs.setStrokingColor(0.84f, 0.81f, 0.76f)
          cs.setLineWidth(1f)
          cs.moveTo(40f, 520f)
          cs.lineTo(555f, 520f)
          cs.stroke()

          // Section 2
          cs.setNonStrokingColor(0.14f, 0.32f, 0.48f)
          cs.beginText()
          cs.setFont(PDType1Font.HELVETICA_BOLD, 14f)
          cs.newLineAtOffset(40f, 492f)
          cs.showText("2. Milestone Schedule")
          cs.endText()

          val rows = listOf(
            "Phase 01 - Typography & Brand Kit .............. Approved",
            "Phase 02 - Vector Layout & Print Proof ........... In Review",
            "Phase 03 - Final Offline Archive Export .......... Scheduled",
          )
          cs.setNonStrokingColor(0.15f, 0.15f, 0.18f)
          rows.forEachIndexed { idx, row ->
            cs.beginText()
            cs.setFont(PDType1Font.COURIER, 11f)
            cs.newLineAtOffset(40f, 462f - idx * 24f)
            cs.showText(row)
            cs.endText()
          }

          // Footer note
          cs.setNonStrokingColor(0.45f, 0.45f, 0.48f)
          cs.beginText()
          cs.setFont(PDType1Font.HELVETICA, 10f)
          cs.newLineAtOffset(40f, 70f)
          cs.showText("Authorized Signature: _______________________   Date: 25 Nov 2026")
          cs.endText()
        }
        doc.save(outFile)
      }
      repository.registerDocument(
        file = outFile,
        mimeType = "application/pdf",
        toolTag = "Sample Document",
        pageCount = 1,
      )
      outFile
    }
}
