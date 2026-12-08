package com.example.pdf

import android.content.Context
import android.graphics.Typeface
import com.tom_roush.fontbox.ttf.TTFParser
import com.tom_roush.fontbox.ttf.TrueTypeFont
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.font.PDCIDFontType2
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDTrueTypeFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.IdentityHashMap
import java.util.TreeMap
import kotlin.math.abs

data class DocumentFontIndex(
  val reverseCodeBytesByFont: IdentityHashMap<PDFont, MutableMap<String, ByteArray>>,
  val unicodeToCharCodeByFont: IdentityHashMap<PDFont, MutableMap<String, Int>>,
  val fontsByCleanName: Map<String, List<PDFont>>,
)

/**
 * Extracts and caches usable TrueType fonts directly from embedded PDF font streams
 * (including Identity-H subset fonts missing a Unicode cmap), and encodes edited strings
 * back into original PDFont glyph codes via reverse ToUnicode mapping.
 */
object PdfFontPreserver {

  fun buildDocumentFontIndex(doc: PDDocument): DocumentFontIndex {
    val reverseBytes = IdentityHashMap<PDFont, MutableMap<String, ByteArray>>()
    val unicodeToCode = IdentityHashMap<PDFont, MutableMap<String, Int>>()
    val cleanNameMap = LinkedHashMap<String, MutableList<PDFont>>()
    val seenFonts = IdentityHashMap<PDFont, Boolean>()

    fun registerFont(font: PDFont) {
      if (seenFonts.containsKey(font)) return
      seenFonts[font] = true
      val clean = font.name?.substringAfter('+').orEmpty().trim()
      if (clean.isNotEmpty()) {
        cleanNameMap.getOrPut(clean.lowercase()) { mutableListOf() }.add(font)
      }
      reverseBytes.getOrPut(font) { HashMap() }
      unicodeToCode.getOrPut(font) { HashMap() }
    }

    fun scanTokens(tokens: List<Any>, resources: PDResources?, visitedForms: MutableSet<PDFormXObject>) {
      if (resources == null) return
      for (fName in resources.fontNames) {
        runCatching { resources.getFont(fName) }.getOrNull()?.let { registerFont(it) }
      }

      var currentFont: PDFont? = null
      for (i in tokens.indices) {
        val token = tokens[i]
        if (token is Operator) {
          when (token.name) {
            "Tf" -> {
              if (i >= 2 && tokens[i - 2] is COSName) {
                currentFont = runCatching { resources.getFont(tokens[i - 2] as COSName) }.getOrNull()
                if (currentFont != null) registerFont(currentFont)
              }
            }
            "Tj" -> {
              val prev = if (i >= 1) tokens[i - 1] else null
              val f = currentFont
              if (prev is COSString && f != null) {
                recordCosStringCodes(f, prev, reverseBytes, unicodeToCode)
              }
            }
            "TJ" -> {
              val prev = if (i >= 1) tokens[i - 1] else null
              val f = currentFont
              if (prev is COSArray && f != null) {
                for (elem in prev) {
                  if (elem is COSString) {
                    recordCosStringCodes(f, elem, reverseBytes, unicodeToCode)
                  }
                }
              }
            }
            "Do" -> {
              if (i >= 1 && tokens[i - 1] is COSName) {
                val xObj = runCatching { resources.getXObject(tokens[i - 1] as COSName) }.getOrNull()
                if (xObj is PDFormXObject && visitedForms.add(xObj)) {
                  runCatching {
                    val fp = PDFStreamParser(xObj)
                    fp.parse()
                    scanTokens(fp.tokens, xObj.resources ?: resources, visitedForms)
                  }
                }
              }
            }
          }
        }
      }
    }

    val visitedForms = HashSet<PDFormXObject>()
    for (page in doc.pages) {
      runCatching {
        val parser = PDFStreamParser(page)
        parser.parse()
        scanTokens(parser.tokens, page.resources, visitedForms)
      }
    }

    return DocumentFontIndex(
      reverseCodeBytesByFont = reverseBytes,
      unicodeToCharCodeByFont = unicodeToCode,
      fontsByCleanName = cleanNameMap,
    )
  }

  private fun recordCosStringCodes(
    font: PDFont,
    cosStr: COSString,
    reverseBytes: IdentityHashMap<PDFont, MutableMap<String, ByteArray>>,
    unicodeToCode: IdentityHashMap<PDFont, MutableMap<String, Int>>,
  ) {
    val bytes = cosStr.bytes ?: return
    val bais = bytes.inputStream()
    val revMap = reverseBytes.getOrPut(font) { HashMap() }
    val codeMap = unicodeToCode.getOrPut(font) { HashMap() }
    while (bais.available() > 0) {
      val before = bais.available()
      val code = runCatching { font.readCode(bais) }.getOrNull() ?: break
      val after = bais.available()
      val byteLen = before - after
      if (byteLen <= 0) break
      val offset = bytes.size - before
      val rawSlice = bytes.copyOfRange(offset, offset + byteLen)
      val uni = runCatching { font.toUnicode(code) }.getOrNull()
      if (!uni.isNullOrEmpty()) {
        revMap.putIfAbsent(uni, rawSlice)
        codeMap.putIfAbsent(uni, code)
      }
    }
  }

  fun recordObservedTextPosition(
    font: PDFont,
    unicode: String,
    charCode: Int,
    fontIndex: DocumentFontIndex,
  ) {
    if (unicode.isEmpty()) return
    val codeMap = fontIndex.unicodeToCharCodeByFont.getOrPut(font) { HashMap() }
    codeMap.putIfAbsent(unicode, charCode)
    val revMap = fontIndex.reverseCodeBytesByFont.getOrPut(font) { HashMap() }
    if (!revMap.containsKey(unicode)) {
      val bytes = if (font is PDType0Font) {
        byteArrayOf(((charCode ushr 8) and 0xFF).toByte(), (charCode and 0xFF).toByte())
      } else {
        byteArrayOf((charCode and 0xFF).toByte())
      }
      revMap[unicode] = bytes
    }
  }

  /**
   * Produces a local `.ttf` file usable by Android `Typeface.createFromFile` for [font].
   * If the embedded TrueType subset stripped its Unicode `cmap` (common in Identity-H PDFs),
   * synthesizes a clean Windows BMP Unicode Format 4 `cmap` table from the PDF's observed
   * `(unicode -> GID)` mappings so live Compose editing matches the PDF font accurately.
   */
  fun extractUsableTtfPath(
    context: Context,
    font: PDFont,
    fontIndex: DocumentFontIndex,
  ): String? {
    val rawTtfBytes = extractEmbeddedTrueTypeBytes(font) ?: return null
    val parsedTtf = runCatching {
      TTFParser(true).parse(ByteArrayInputStream(rawTtfBytes))
    }.getOrNull() ?: return null

    val observedCodes = fontIndex.unicodeToCharCodeByFont[font].orEmpty()
    val unicodeToGid = TreeMap<Int, Int>()

    val existingCmap = runCatching { parsedTtf.getUnicodeCmap(false) }.getOrNull()
    if (existingCmap != null) {
      val ranges = listOf(0x0020..0x00FF, 0x0600..0x06FF, 0x2000..0x206F)
      for (range in ranges) {
        for (cp in range) {
          val gid = existingCmap.getGlyphId(cp)
          if (gid > 0) unicodeToGid[cp] = gid
        }
      }
      for ((uni, _) in observedCodes) {
        if (uni.length == 1) {
          val cp = uni[0].code
          if (cp in 1..0xFFFE && !unicodeToGid.containsKey(cp)) {
            val gid = existingCmap.getGlyphId(cp)
            if (gid > 0) unicodeToGid[cp] = gid
          }
        }
      }
    }

    var addedFromPdf = false
    for ((uni, charCode) in observedCodes) {
      if (uni.length == 1) {
        val cp = uni[0].code
        if (cp in 1..0xFFFE && !unicodeToGid.containsKey(cp)) {
          val gid = resolveCodeToGid(font, charCode)
          if (gid > 0) {
            unicodeToGid[cp] = gid
            addedFromPdf = true
          }
        }
      }
    }

    // For single-byte TrueType fonts, also scan 0..255 so standard ASCII mappings aren't missed
    if (font is PDTrueTypeFont) {
      for (code in 32..255) {
        val uni = runCatching { font.toUnicode(code) }.getOrNull() ?: continue
        if (uni.length == 1) {
          val cp = uni[0].code
          if (cp in 1..0xFFFE && !unicodeToGid.containsKey(cp)) {
            val gid = resolveCodeToGid(font, code)
            if (gid > 0) {
              unicodeToGid[cp] = gid
              addedFromPdf = true
            }
          }
        }
      }
    }

    if (unicodeToGid.isEmpty()) return null

    val finalTtfBytes = if (existingCmap != null && !addedFromPdf) {
      rawTtfBytes
    } else {
      runCatching { buildSfntWithUnicodeCmap(parsedTtf, unicodeToGid) }.getOrNull()
        ?: if (existingCmap != null) rawTtfBytes else null
    } ?: return null

    val hash = sha1Short(rawTtfBytes) + "_" + unicodeToGid.size
    val dir = File(context.cacheDir, "pdf_fonts").apply { mkdirs() }
    val outFile = File(dir, "font_$hash.ttf")
    if (!outFile.exists() || outFile.length() == 0L) {
      outFile.writeBytes(finalTtfBytes)
    }

    val tfValid = runCatching {
      Typeface.createFromFile(outFile) != null
    }.getOrDefault(false)
    return if (tfValid) outFile.absolutePath else null
  }

  private fun extractEmbeddedTrueTypeBytes(font: PDFont): ByteArray? {
    return when (font) {
      is PDType0Font -> {
        val cid = font.descendantFont as? PDCIDFontType2 ?: return null
        if (!cid.isEmbedded) return null
        cid.fontDescriptor?.fontFile2?.toByteArray()
      }
      is PDTrueTypeFont -> {
        if (!font.isEmbedded) return null
        font.fontDescriptor?.fontFile2?.toByteArray()
      }
      else -> null
    }
  }

  private fun resolveCodeToGid(font: PDFont, charCode: Int): Int = runCatching {
    when (font) {
      is PDType0Font -> font.codeToGID(charCode)
      is PDTrueTypeFont -> font.codeToGID(charCode)
      else -> 0
    }
  }.getOrDefault(0)

  private fun buildSfntWithUnicodeCmap(
    ttf: TrueTypeFont,
    unicodeToGid: TreeMap<Int, Int>,
  ): ByteArray? {
    val tableMap = ttf.tableMap
    val needed = listOf("head", "hhea", "maxp", "hmtx", "loca", "glyf")
    if (needed.any { !tableMap.containsKey(it) }) return null

    val rawTables = TreeMap<String, ByteArray>()
    for ((tag, table) in tableMap) {
      if (tag == "cmap" || tag == "DSIG") continue
      val bytes = runCatching { ttf.getTableBytes(table) }.getOrNull() ?: continue
      if (bytes.isNotEmpty()) {
        rawTables[tag] = bytes
      }
    }

    rawTables["cmap"] = buildFormat4CmapTable(unicodeToGid)

    val headBytes = rawTables["head"]?.copyOf() ?: return null
    if (headBytes.size < 12) return null
    // Zero checkSumAdjustment at offset 8 before computing overall font checksum
    headBytes[8] = 0
    headBytes[9] = 0
    headBytes[10] = 0
    headBytes[11] = 0
    rawTables["head"] = headBytes

    val numTables = rawTables.size
    var entrySelector = 0
    var maxPow2 = 1
    while (maxPow2 * 2 <= numTables) {
      maxPow2 *= 2
      entrySelector++
    }
    val searchRange = maxPow2 * 16
    val rangeShift = numTables * 16 - searchRange

    val headerAndDirSize = 12 + numTables * 16
    var currentOffset = headerAndDirSize
    val offsets = LinkedHashMap<String, Int>(numTables)
    val lengths = LinkedHashMap<String, Int>(numTables)
    val checksums = LinkedHashMap<String, Long>(numTables)

    for ((tag, bytes) in rawTables) {
      offsets[tag] = currentOffset
      lengths[tag] = bytes.size
      checksums[tag] = computeTableChecksum(bytes)
      val paddedLen = (bytes.size + 3) and -4
      currentOffset += paddedLen
    }

    val baos = ByteArrayOutputStream(currentOffset)
    val dos = DataOutputStream(baos)

    // SFNT header (TrueType 0x00010000)
    dos.writeInt(0x00010000)
    dos.writeShort(numTables)
    dos.writeShort(searchRange)
    dos.writeShort(entrySelector)
    dos.writeShort(rangeShift)

    // Table directory sorted alphabetically by tag
    for ((tag, _) in rawTables) {
      val tagBytes = tag.padEnd(4, ' ').take(4).toByteArray(Charsets.US_ASCII)
      dos.write(tagBytes)
      dos.writeInt((checksums[tag] ?: 0L).toInt())
      dos.writeInt(offsets[tag] ?: 0)
      dos.writeInt(lengths[tag] ?: 0)
    }

    // Table payloads padded to 4-byte boundaries
    for ((_, bytes) in rawTables) {
      dos.write(bytes)
      val pad = (4 - (bytes.size % 4)) % 4
      repeat(pad) { dos.writeByte(0) }
    }
    dos.flush()

    val fullBytes = baos.toByteArray()
    val totalChecksum = computeTableChecksum(fullBytes)
    val checkSumAdjustment = (0xB1B0AFBAL - totalChecksum) and 0xFFFFFFFFL
    val headOffset = offsets["head"] ?: return null
    fullBytes[headOffset + 8] = ((checkSumAdjustment ushr 24) and 0xFF).toByte()
    fullBytes[headOffset + 9] = ((checkSumAdjustment ushr 16) and 0xFF).toByte()
    fullBytes[headOffset + 10] = ((checkSumAdjustment ushr 8) and 0xFF).toByte()
    fullBytes[headOffset + 11] = (checkSumAdjustment and 0xFF).toByte()
    return fullBytes
  }

  private fun buildFormat4CmapTable(unicodeToGid: TreeMap<Int, Int>): ByteArray {
    // Group consecutive (code, gid) pairs into contiguous Format 4 segments
    data class Segment(val startCode: Int, val endCode: Int, val idDelta: Int)
    val segments = mutableListOf<Segment>()
    var segStart = -1
    var segEnd = -1
    var prevGid = -1
    for ((cp, gid) in unicodeToGid) {
      if (cp !in 1..0xFFFE) continue
      if (segStart == -1) {
        segStart = cp
        segEnd = cp
        prevGid = gid
      } else if (cp == segEnd + 1 && gid == prevGid + 1) {
        segEnd = cp
        prevGid = gid
      } else {
        segments.add(Segment(segStart, segEnd, (prevGid - segEnd) and 0xFFFF))
        segStart = cp
        segEnd = cp
        prevGid = gid
      }
    }
    if (segStart != -1) {
      segments.add(Segment(segStart, segEnd, (prevGid - segEnd) and 0xFFFF))
    }
    // Required terminator segment
    segments.add(Segment(0xFFFF, 0xFFFF, 1))

    val segCount = segments.size
    val segCountX2 = segCount * 2
    var entrySelector = 0
    var maxPow2 = 1
    while (maxPow2 * 2 <= segCount) {
      maxPow2 *= 2
      entrySelector++
    }
    val searchRange = 2 * maxPow2
    val rangeShift = segCountX2 - searchRange
    val subtableLength = 16 + segCount * 8

    val baos = ByteArrayOutputStream(12 + subtableLength)
    val dos = DataOutputStream(baos)

    // cmap table header: version=0, numTables=1
    dos.writeShort(0)
    dos.writeShort(1)
    // Encoding record: Windows Unicode BMP (3, 1), offset = 12
    dos.writeShort(3)
    dos.writeShort(1)
    dos.writeInt(12)

    // Format 4 subtable
    dos.writeShort(4)
    dos.writeShort(subtableLength)
    dos.writeShort(0) // language
    dos.writeShort(segCountX2)
    dos.writeShort(searchRange)
    dos.writeShort(entrySelector)
    dos.writeShort(rangeShift)

    for (s in segments) dos.writeShort(s.endCode)
    dos.writeShort(0) // reservedPad
    for (s in segments) dos.writeShort(s.startCode)
    for (s in segments) dos.writeShort(s.idDelta)
    for (i in 0 until segCount) dos.writeShort(0) // idRangeOffset = 0 for all segments

    dos.flush()
    return baos.toByteArray()
  }

  private fun computeTableChecksum(bytes: ByteArray): Long {
    var sum = 0L
    var i = 0
    while (i < bytes.size) {
      val b0 = (bytes[i].toInt() and 0xFF).toLong() shl 24
      val b1 = if (i + 1 < bytes.size) (bytes[i + 1].toInt() and 0xFF).toLong() shl 16 else 0L
      val b2 = if (i + 2 < bytes.size) (bytes[i + 2].toInt() and 0xFF).toLong() shl 8 else 0L
      val b3 = if (i + 3 < bytes.size) (bytes[i + 3].toInt() and 0xFF).toLong() else 0L
      sum = (sum + b0 + b1 + b2 + b3) and 0xFFFFFFFFL
      i += 4
    }
    return sum
  }

  private fun sha1Short(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-1").digest(bytes)
    return digest.take(8).joinToString("") { "%02x".format(it) }
  }

  /**
   * Encodes [text] into raw glyph bytes for [font], falling back to the font's observed
   * reverse ToUnicode mapping when standard `font.encode` rejects Identity-H subset fonts
   * without a TrueType cmap.
   */
  fun encodeStringForPdfFont(
    font: PDFont,
    text: String,
    fontIndex: DocumentFontIndex,
  ): ByteArray? {
    val direct = runCatching { font.encode(text) }.getOrNull()
    if (direct != null) return direct

    val revMap = fontIndex.reverseCodeBytesByFont[font].orEmpty()
    val out = ByteArrayOutputStream()
    for (ch in text) {
      val chStr = ch.toString()
      val chBytes = encodeSingleCharBytes(font, chStr, revMap) ?: return null
      out.write(chBytes)
    }
    val bytes = out.toByteArray()
    val verified = decodeCosString(COSString(bytes), font)
    return if (verified == text) bytes else null
  }

  private fun encodeSingleCharBytes(
    font: PDFont,
    chStr: String,
    revMap: Map<String, ByteArray>,
  ): ByteArray? {
    val direct = runCatching { font.encode(chStr) }.getOrNull()
    if (direct != null) return direct
    val mapped = revMap[chStr]
    if (mapped != null) return mapped
    if (font is PDType0Font) {
      val ucs2Bytes = runCatching { font.cMapUCS2?.getCodesFromUnicode(chStr) }.getOrNull()
      if (ucs2Bytes != null && ucs2Bytes.isNotEmpty()) {
        if (decodeCosString(COSString(ucs2Bytes), font) == chStr) return ucs2Bytes
      }
    }
    return null
  }

  fun decodeCosString(cosStr: COSString, font: PDFont): String {
    val bais = cosStr.bytes.inputStream()
    val sb = StringBuilder()
    while (bais.available() > 0) {
      val code = runCatching { font.readCode(bais) }.getOrNull() ?: break
      runCatching { font.toUnicode(code) }.getOrNull()?.let { sb.append(it) }
    }
    return sb.toString()
  }

  fun measureWidthWithIndex(
    font: PDFont,
    text: String,
    fontSizePt: Float,
    fontIndex: DocumentFontIndex,
  ): Float? {
    val bytes = encodeStringForPdfFont(font, text, fontIndex) ?: return null
    return measureEncodedBytesWidth(font, bytes, fontSizePt)
  }

  fun measureEncodedBytesWidth(font: PDFont, bytes: ByteArray, fontSizePt: Float): Float {
    val bais = bytes.inputStream()
    var widthThousand = 0f
    while (bais.available() > 0) {
      val code = runCatching { font.readCode(bais) }.getOrNull() ?: break
      val w = runCatching { font.getWidth(code) }.getOrDefault(500f)
      widthThousand += w
    }
    return (widthThousand / 1000f) * fontSizePt
  }

  /**
   * Draws [line] in PDF content stream preserving the exact original PDFont per character
   * wherever possible (including Identity-H reverse ToUnicode encoding and same-family PDFonts
   * across other pages), falling back per-run only for glyphs not present anywhere in that family.
   */
  fun drawLinePreservingFonts(
    cs: PDPageContentStream,
    primaryFont: PDFont?,
    sameFamilyFonts: List<PDFont>,
    fallbackFont: PDFont,
    line: String,
    fontSizePt: Float,
    hScale: Float,
    x: Float,
    baselineY: Float,
    fontIndex: DocumentFontIndex,
  ) {
    if (line.isEmpty()) return

    val candidates = buildList {
      if (primaryFont != null) add(primaryFont)
      sameFamilyFonts.forEach { if (it !== primaryFont) add(it) }
    }

    data class CharPlacement(val font: PDFont, val rawBytes: ByteArray?, val text: String)

    val placements = line.map { ch ->
      val chStr = ch.toString()
      var chosen: CharPlacement? = null
      for (cand in candidates) {
        val revMap = fontIndex.reverseCodeBytesByFont[cand].orEmpty()
        val enc = encodeSingleCharBytes(cand, chStr, revMap)
        if (enc != null) {
          chosen = CharPlacement(cand, enc, chStr)
          break
        }
      }
      chosen ?: CharPlacement(fallbackFont, null, chStr)
    }

    // Coalesce consecutive characters that use the same font and encoding mode
    data class FontRun(val font: PDFont, val usesRawBytes: Boolean, val bytes: ByteArrayOutputStream, val text: StringBuilder)
    val runs = mutableListOf<FontRun>()
    for (p in placements) {
      val usesRaw = p.rawBytes != null
      val last = runs.lastOrNull()
      if (last != null && last.font === p.font && last.usesRawBytes == usesRaw) {
        if (p.rawBytes != null) last.bytes.write(p.rawBytes)
        last.text.append(p.text)
      } else {
        val bos = ByteArrayOutputStream()
        if (p.rawBytes != null) bos.write(p.rawBytes)
        runs.add(FontRun(p.font, usesRaw, bos, StringBuilder(p.text)))
      }
    }

    var cursorX = x
    for (run in runs) {
      val runText = run.text.toString()
      val runBytes = run.bytes.toByteArray()
      val runWidthPt = if (run.usesRawBytes) {
        measureEncodedBytesWidth(run.font, runBytes, fontSizePt)
      } else {
        runCatching { run.font.getStringWidth(runText) / 1000f * fontSizePt }
          .getOrElse { runText.length * fontSizePt * 0.55f }
      }

      cs.beginText()
      cs.setFont(run.font, fontSizePt)
      if (abs(hScale - 1f) > 0.015f) {
        cs.setHorizontalScaling(hScale * 100f)
      }
      cs.newLineAtOffset(cursorX, baselineY)
      if (run.usesRawBytes) {
        val hex = runBytes.joinToString("") { "%02X".format(it) }
        cs.appendRawCommands("<$hex> Tj\n")
      } else {
        cs.showText(runText)
      }
      if (abs(hScale - 1f) > 0.015f) {
        cs.setHorizontalScaling(100f)
      }
      cs.endText()

      cursorX += runWidthPt * hScale
    }
  }
}
