package com.example.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.data.local.WorkspaceRepository
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

class PdfConverterEngine(
  private val context: Context,
  private val repository: WorkspaceRepository,
) {
  suspend fun getPdfPageCount(pdfFile: File): Int = withContext(Dispatchers.IO) {
    ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
      PdfRenderer(pfd).use { renderer -> renderer.pageCount }
    }
  }

  suspend fun renderPdfThumbnails(
    pdfFile: File,
    maxWidthPx: Int = 260,
  ): List<PdfPageThumbnail> = withContext(Dispatchers.IO) {
    val result = mutableListOf<PdfPageThumbnail>()
    val pdDoc = PDDocument.load(pdfFile)
    try {
    ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
      PdfRenderer(pfd).use { renderer ->
        val pageCount = renderer.pageCount
        val adaptiveWidth = when {
          pageCount > 120 -> min(maxWidthPx, 120)
          pageCount > 50 -> min(maxWidthPx, 160)
          else -> maxWidthPx
        }
        for (i in 0 until pageCount) {
          currentCoroutineContext().ensureActive()
          val bitmap = renderer.openPage(i).use { page ->
            val scale = adaptiveWidth.toFloat() / page.width.coerceAtLeast(1)
            val w = (page.width * scale).toInt().coerceIn(32, adaptiveWidth)
            val h = (page.height * scale).toInt().coerceIn(32, (adaptiveWidth * 2.2f).toInt())
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
          }
          val baseRotation = if (i < pdDoc.numberOfPages) pdDoc.getPage(i).rotation else 0
          result.add(
            PdfPageThumbnail(
              originalPageIndex = i,
              currentRotationDelta = 0,
              baseRotation = baseRotation,
              bitmap = bitmap,
            )
          )
        }
      }
    }
    } finally {
      pdDoc.close()
    }
    result
  }

  suspend fun pdfToImages(
    pdfFile: File,
    selectedPageIndices: List<Int>,
    dpi: ExportDpi,
    format: ImageOutputFormat,
    baseOutputName: String,
    onProgress: (Int, Int) -> Unit,
  ): List<File> = withContext(Dispatchers.IO) {
    val generated = mutableListOf<File>()
    val cleanBase = baseOutputName.removeSuffix(".pdf").ifBlank { "page" }

    ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
      PdfRenderer(pfd).use { renderer ->
        val validPages = selectedPageIndices.filter { it in 0 until renderer.pageCount }
        val total = validPages.size.coerceAtLeast(1)
        validPages.forEachIndexed { idx, pageIndex ->
          currentCoroutineContext().ensureActive()
          onProgress(idx + 1, total)
          val bitmap = renderer.openPage(pageIndex).use { page ->
            val scale = dpi.dpi / 72f
            val capLongSide = safeBitmapTargetLongSide(4000)
            val width = (page.width * scale).toInt().coerceIn(100, capLongSide)
            val height = (page.height * scale).toInt().coerceIn(100, (capLongSide * 1.35f).toInt())
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
          }
          val outFile = repository.createUniqueImageFile(
            "${cleanBase}_p${pageIndex + 1}",
            format.extension
          )
          FileOutputStream(outFile).use { fos ->
            val compressFormat = when (format) {
              ImageOutputFormat.PNG -> Bitmap.CompressFormat.PNG
              ImageOutputFormat.JPEG -> Bitmap.CompressFormat.JPEG
            }
            val quality = if (format == ImageOutputFormat.PNG) 100 else 92
            bitmap.compress(compressFormat, quality, fos)
          }
          bitmap.recycle()
          repository.registerDocument(
            file = outFile,
            mimeType = format.mimeType,
            toolTag = "PDF to ${format.extension.uppercase()}",
            pageCount = 1,
          )
          generated.add(outFile)
        }
      }
    }
    generated
  }

  suspend fun imagesToPdf(
    imageUris: List<Uri>,
    outputName: String,
    pageSize: PageSizePreset,
    margin: PageMarginPreset,
    useLossless: Boolean,
    onProgress: (Int, Int) -> Unit,
  ): File = withContext(Dispatchers.IO) {
    val outFile = repository.createUniquePdfFile(outputName)
    val document = PDDocument()
    try {
      val total = imageUris.size.coerceAtLeast(1)
      imageUris.forEachIndexed { idx, uri ->
        currentCoroutineContext().ensureActive()
        onProgress(idx + 1, total)
        val bitmap = decodeOrientedBitmap(uri, maxDimension = safeBitmapTargetLongSide(3600))
          ?: throw IllegalStateException("Could not decode image #${idx + 1}")

        try {
          val pdImage = if (useLossless) {
            LosslessFactory.createFromImage(document, bitmap)
          } else {
            JPEGFactory.createFromImage(document, bitmap, 0.95f)
          }

          val rect = when (pageSize) {
            PageSizePreset.A4_PORTRAIT -> PDRectangle.A4
            PageSizePreset.US_LETTER -> PDRectangle.LETTER
            PageSizePreset.FIT_IMAGE -> {
              val m = margin.marginPt * 2f
              PDRectangle(bitmap.width.toFloat() + m, bitmap.height.toFloat() + m)
            }
          }

          val page = PDPage(rect)
          document.addPage(page)

          val marginPt = margin.marginPt
          val availW = (rect.width - marginPt * 2f).coerceAtLeast(1f)
          val availH = (rect.height - marginPt * 2f).coerceAtLeast(1f)
          val scale = min(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
          val drawW = bitmap.width * scale
          val drawH = bitmap.height * scale
          val drawX = (rect.width - drawW) / 2f
          val drawY = (rect.height - drawH) / 2f

          PDPageContentStream(document, page).use { cs ->
            cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
          }
        } finally {
          bitmap.recycle()
        }
      }
      document.save(outFile)
    } finally {
      document.close()
    }

    repository.registerDocument(
      file = outFile,
      mimeType = "application/pdf",
      toolTag = "Image to PDF",
      pageCount = imageUris.size,
    )
    outFile
  }

  private fun decodeOrientedBitmap(uri: Uri, maxDimension: Int): Bitmap? {
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use {
      BitmapFactory.decodeStream(it, null, boundsOpts)
    }
    var sampleSize = 1
    while (
      boundsOpts.outWidth / sampleSize > maxDimension ||
      boundsOpts.outHeight / sampleSize > maxDimension
    ) {
      sampleSize *= 2
    }

    val decodeOpts = BitmapFactory.Options().apply {
      inSampleSize = sampleSize
      inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val rawBitmap = context.contentResolver.openInputStream(uri)?.use {
      BitmapFactory.decodeStream(it, null, decodeOpts)
    } ?: return null

    val orientation = runCatching {
      context.contentResolver.openInputStream(uri)?.use { stream ->
        ExifInterface(stream).getAttributeInt(
          ExifInterface.TAG_ORIENTATION,
          ExifInterface.ORIENTATION_NORMAL
        )
      } ?: ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val degrees = when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> 90f
      ExifInterface.ORIENTATION_ROTATE_180 -> 180f
      ExifInterface.ORIENTATION_ROTATE_270 -> 270f
      else -> 0f
    }

    if (degrees == 0f) return rawBitmap
    val matrix = Matrix().apply { postRotate(degrees) }
    val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
    if (rotated != rawBitmap) rawBitmap.recycle()
    return rotated
  }
}
