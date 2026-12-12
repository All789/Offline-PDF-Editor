package com.example.pdf

import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Translates low-level PDFBox / PdfRenderer / I/O exceptions into clear user-facing messages
 * while preserving coroutine cooperative cancellation.
 */
fun friendlyPdfError(err: Throwable, fallback: String): String {
  if (err is CancellationException) throw err
  val msg = err.message.orEmpty()
  return when {
    err is InvalidPasswordException ||
      msg.contains("password", ignoreCase = true) ||
      msg.contains("encrypted", ignoreCase = true) ->
      "This PDF is password-protected or encrypted. Unlock it first before opening."
    err is OutOfMemoryError ->
      "Not enough memory to render this document at full resolution. Try a smaller file."
    err is FileNotFoundException ->
      "The selected file could not be found on your device."
    err is SecurityException ->
      "Permission denied while accessing the selected file."
    msg.contains("cannot create document", ignoreCase = true) ||
      msg.contains("file not in PDF format", ignoreCase = true) ||
      msg.contains("End-of-File", ignoreCase = true) ->
      "This file does not appear to be a valid or readable PDF."
    err is IOException && msg.isBlank() ->
      fallback
    msg.isNotBlank() -> msg
    else -> fallback
  }
}

/**
 * Caps rasterized PDF page dimensions based on available JVM heap so ARGB_8888 bitmaps
 * stay crisp without triggering OutOfMemoryError on lower-memory devices.
 */
fun safeBitmapTargetLongSide(requestedPx: Int): Int {
  val maxHeapMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L)
  val cap = when {
    maxHeapMb <= 192L -> 1800
    maxHeapMb <= 256L -> 2400
    maxHeapMb <= 384L -> 3000
    else -> 3600
  }
  return requestedPx.coerceIn(200, cap)
}
