package com.example.data.local

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class WorkspaceRepository(private val context: Context) {
  private val dao = AppDatabase.getInstance(context).workspaceDao()

  val allDocuments: Flow<List<WorkspaceDocumentEntity>> = dao.observeAll()
  val pdfDocuments: Flow<List<WorkspaceDocumentEntity>> = dao.observePdfs()

  fun getPdfsDir(): File = File(context.filesDir, "workspace/pdfs").apply { mkdirs() }
  fun getImagesDir(): File = File(context.filesDir, "workspace/images").apply { mkdirs() }
  fun getTempDir(): File = File(context.cacheDir, "pdf_work_temp").apply { mkdirs() }

  fun canAutoSaveToPublicPhoneMemory(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      true
    } else {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.WRITE_EXTERNAL_STORAGE,
      ) == PackageManager.PERMISSION_GRANTED
    }
  }

  fun pruneStaleCacheFiles(maxAgeMs: Long = 24L * 60L * 60L * 1000L) {
    val cutoff = System.currentTimeMillis() - maxAgeMs
    runCatching {
      getTempDir().listFiles()?.forEach { file ->
        if (file.isFile && file.lastModified() < cutoff) {
          file.delete()
        }
      }
    }
    runCatching {
      val fontCacheDir = File(context.cacheDir, "pdf_fonts")
      val fontFiles = fontCacheDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }.orEmpty()
      if (fontFiles.size > 40) {
        fontFiles.drop(40).forEach { it.delete() }
      }
    }
  }

  fun createUniquePdfFile(baseName: String): File {
    val sanitized = baseName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "document" }
    val nameNoExt = sanitized.removeSuffix(".pdf")
    var candidate = File(getPdfsDir(), "$nameNoExt.pdf")
    var index = 1
    while (candidate.exists()) {
      candidate = File(getPdfsDir(), "${nameNoExt}_$index.pdf")
      index++
    }
    return candidate
  }

  fun createUniqueImageFile(baseName: String, ext: String): File {
    val sanitized = baseName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "page" }
    val safeExt = ext.replace(Regex("[^a-zA-Z0-9]"), "").ifBlank { "png" }
    var candidate = File(getImagesDir(), "$sanitized.$safeExt")
    var index = 1
    while (candidate.exists()) {
      candidate = File(getImagesDir(), "${sanitized}_$index.$safeExt")
      index++
    }
    return candidate
  }

  suspend fun copyUriToTempFile(uri: Uri, prefix: String = "input"): File = withContext(Dispatchers.IO) {
    val rawName = resolveDisplayName(uri) ?: "${prefix}_${System.currentTimeMillis()}.pdf"
    val leafName = rawName.substringAfterLast('/').substringAfterLast('\\')
    val sanitized = leafName.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('.').ifBlank { "${prefix}.pdf" }
    val tempDir = getTempDir()
    val target = File(tempDir, "${System.currentTimeMillis()}_$sanitized")
    require(target.canonicalPath.startsWith(tempDir.canonicalPath + File.separator)) {
      "Invalid file path."
    }
    context.contentResolver.openInputStream(uri)?.use { input ->
      FileOutputStream(target).use { output -> input.copyTo(output) }
    } ?: throw IllegalStateException("Unable to open selected file stream.")
    if (target.length() <= 0L) {
      target.delete()
      throw IllegalStateException("Selected file is empty.")
    }
    target
  }

  fun resolveDisplayName(uri: Uri): String? {
    if (uri.scheme == "file") {
      return uri.lastPathSegment
    }
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) cursor.getString(idx) else null
        } else null
      }
    }.getOrNull()
  }

  /**
   * Saves the file directly into public Phone Memory when permitted:
   * - PDFs -> Downloads/OfflinePDFEditor/
   * - Images -> Pictures/OfflinePDFEditor/
   * Uses zero-permission MediaStore on Android 10+ (API 29+), and requires
   * WRITE_EXTERNAL_STORAGE on Android 7-9 (API 24-28).
   */
  suspend fun saveDirectToPhoneMemory(sourceFile: File, mimeType: String): String = withContext(Dispatchers.IO) {
    val isImage = mimeType.startsWith("image/")
    val folderName = "OfflinePDFEditor"

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val resolver = context.contentResolver
      val collection = if (isImage) {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
      } else {
        MediaStore.Downloads.EXTERNAL_CONTENT_URI
      }
      val relativePath = if (isImage) {
        "${Environment.DIRECTORY_PICTURES}/$folderName"
      } else {
        "${Environment.DIRECTORY_DOWNLOADS}/$folderName"
      }

      val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, sourceFile.name)
        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
        put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
      }

      val itemUri = resolver.insert(collection, values)
        ?: throw IllegalStateException("Could not create file in phone memory.")

      try {
        resolver.openOutputStream(itemUri)?.use { out ->
          FileInputStream(sourceFile).use { input -> input.copyTo(out) }
        } ?: throw IllegalStateException("Unable to write to phone memory.")

        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(itemUri, values, null, null)
      } catch (e: Exception) {
        runCatching { resolver.delete(itemUri, null, null) }
        throw e
      }
      return@withContext "$relativePath/${sourceFile.name}"
    } else {
      if (!canAutoSaveToPublicPhoneMemory()) {
        throw SecurityException("Storage permission not granted on Android 9 or lower.")
      }
      @Suppress("DEPRECATION")
      val baseDir = Environment.getExternalStoragePublicDirectory(
        if (isImage) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOWNLOADS
      )
      val outDir = File(baseDir, folderName).apply { mkdirs() }
      val destFile = File(outDir, sourceFile.name)
      FileInputStream(sourceFile).use { input ->
        FileOutputStream(destFile).use { output -> input.copyTo(output) }
      }
      MediaScannerConnection.scanFile(
        context,
        arrayOf(destFile.absolutePath),
        arrayOf(mimeType),
        null,
      )
      return@withContext destFile.absolutePath
    }
  }

  suspend fun registerDocument(
    file: File,
    mimeType: String,
    toolTag: String,
    pageCount: Int,
  ): WorkspaceDocumentEntity = withContext(Dispatchers.IO) {
    // Mirror saved PDF / Image directly to Phone Memory when permission/API allows
    if (canAutoSaveToPublicPhoneMemory()) {
      runCatching { saveDirectToPhoneMemory(file, mimeType) }
    }

    val existing = dao.findByPath(file.absolutePath)
    val entity = WorkspaceDocumentEntity(
      id = existing?.id ?: 0L,
      fileName = file.name,
      filePath = file.absolutePath,
      mimeType = mimeType,
      toolTag = toolTag,
      pageCount = pageCount,
      fileSizeBytes = file.length(),
      createdAt = System.currentTimeMillis(),
      isPinned = existing?.isPinned ?: false,
    )
    val rowId = dao.insert(entity)
    entity.copy(id = if (entity.id != 0L) entity.id else rowId)
  }

  suspend fun togglePin(doc: WorkspaceDocumentEntity) = withContext(Dispatchers.IO) {
    dao.setPinned(doc.id, !doc.isPinned)
  }

  suspend fun deleteDocument(doc: WorkspaceDocumentEntity) = withContext(Dispatchers.IO) {
    runCatching { File(doc.filePath).delete() }
    dao.deleteById(doc.id)
  }

  suspend fun exportFileToUri(sourceFile: File, targetUri: Uri) = withContext(Dispatchers.IO) {
    context.contentResolver.openOutputStream(targetUri)?.use { out ->
      FileInputStream(sourceFile).use { input -> input.copyTo(out) }
    } ?: throw IllegalStateException("Unable to open destination output stream.")
  }

  fun createShareIntent(file: File, mimeType: String): Intent {
    val contentUri = FileProvider.getUriForFile(
      context,
      "${context.packageName}.fileprovider",
      file
    )
    return Intent(Intent.ACTION_SEND).apply {
      type = mimeType
      putExtra(Intent.EXTRA_STREAM, contentUri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  }
}
