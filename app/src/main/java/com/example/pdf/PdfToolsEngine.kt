package com.example.pdf

import com.example.data.local.WorkspaceRepository
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class PdfToolsEngine(
  private val repository: WorkspaceRepository,
) {
  suspend fun mergePdfs(
    inputFiles: List<File>,
    outputName: String,
    onProgress: (String) -> Unit,
  ): File = withContext(Dispatchers.IO) {
    require(inputFiles.size >= 2) { "Select at least 2 PDF files to merge." }
    val outFile = repository.createUniquePdfFile(outputName)

    onProgress("Merging ${inputFiles.size} documents while preserving original fonts...")
    val merger = PDFMergerUtility()
    merger.destinationFileName = outFile.absolutePath
    inputFiles.forEach { merger.addSource(it) }
    merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())

    val totalPages = PDDocument.load(outFile).use { it.numberOfPages }
    repository.registerDocument(
      file = outFile,
      mimeType = "application/pdf",
      toolTag = "Merged PDF",
      pageCount = totalPages,
    )
    outFile
  }

  suspend fun extractPagesAsPdf(
    inputFile: File,
    selectedPageIndicesZeroBased: List<Int>,
    outputName: String,
  ): File = withContext(Dispatchers.IO) {
    require(selectedPageIndicesZeroBased.isNotEmpty()) { "Select at least one page to extract." }
    val outFile = repository.createUniquePdfFile(outputName)

    PDDocument.load(inputFile).use { sourceDoc ->
      PDDocument().use { targetDoc ->
        selectedPageIndicesZeroBased.forEach { pageIndex ->
          if (pageIndex in 0 until sourceDoc.numberOfPages) {
            targetDoc.importPage(sourceDoc.getPage(pageIndex))
          }
        }
        require(targetDoc.numberOfPages > 0) { "No valid pages selected." }
        targetDoc.save(outFile)
      }
    }

    repository.registerDocument(
      file = outFile,
      mimeType = "application/pdf",
      toolTag = "Split / Extracted",
      pageCount = selectedPageIndicesZeroBased.size,
    )
    outFile
  }

  suspend fun splitEveryNPages(
    inputFile: File,
    chunkSize: Int,
    baseName: String,
    onProgress: (Int, Int) -> Unit,
  ): List<File> = withContext(Dispatchers.IO) {
    require(chunkSize >= 1) { "Pages per split must be at least 1." }
    val outputs = mutableListOf<File>()
    val cleanBase = baseName.removeSuffix(".pdf").ifBlank { "split" }

    PDDocument.load(inputFile).use { sourceDoc ->
      val total = sourceDoc.numberOfPages
      val totalChunks = (total + chunkSize - 1) / chunkSize
      var chunkIdx = 0
      var start = 0
      while (start < total) {
        chunkIdx++
        onProgress(chunkIdx, totalChunks)
        val end = minOf(start + chunkSize, total)
        val outFile = repository.createUniquePdfFile("${cleanBase}_part$chunkIdx")
        PDDocument().use { chunkDoc ->
          for (p in start until end) {
            chunkDoc.importPage(sourceDoc.getPage(p))
          }
          chunkDoc.save(outFile)
        }
        repository.registerDocument(
          file = outFile,
          mimeType = "application/pdf",
          toolTag = "Split Part",
          pageCount = end - start,
        )
        outputs.add(outFile)
        start = end
      }
    }
    outputs
  }

  suspend fun rotateAndOrganizePdf(
    inputFile: File,
    orderedPagesWithDeltaRotation: List<Pair<Int, Int>>,
    outputName: String,
  ): File = withContext(Dispatchers.IO) {
    require(orderedPagesWithDeltaRotation.isNotEmpty()) { "At least one page must remain." }
    val outFile = repository.createUniquePdfFile(outputName)

    PDDocument.load(inputFile).use { sourceDoc ->
      PDDocument().use { targetDoc ->
        orderedPagesWithDeltaRotation.forEach { (origIdx, deltaRot) ->
          if (origIdx in 0 until sourceDoc.numberOfPages) {
            val imported = targetDoc.importPage(sourceDoc.getPage(origIdx))
            val normalized = ((imported.rotation + deltaRot) % 360 + 360) % 360
            imported.rotation = normalized
          }
        }
        targetDoc.save(outFile)
      }
    }

    repository.registerDocument(
      file = outFile,
      mimeType = "application/pdf",
      toolTag = "Rotated / Organized",
      pageCount = orderedPagesWithDeltaRotation.size,
    )
    outFile
  }

  fun parsePageRanges(rangeInput: String, totalPages: Int): List<Int> {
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
        token.toIntOrNull()?.let { p ->
          if (p in 1..totalPages) result.add(p - 1)
        }
      }
    }
    return result.toList()
  }
}
