package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.WorkspaceRepository
import com.example.pdf.ExportDpi
import com.example.pdf.ImageOutputFormat
import com.example.pdf.PageMarginPreset
import com.example.pdf.PageSizePreset
import com.example.pdf.PdfConverterEngine
import com.example.pdf.PdfPageThumbnail
import com.example.pdf.friendlyPdfError
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class PdfToImageUiState(
  val sourceFile: File? = null,
  val sourceName: String = "",
  val pageCount: Int = 0,
  val thumbnails: List<PdfPageThumbnail> = emptyList(),
  val selectedPages: Set<Int> = emptySet(),
  val dpi: ExportDpi = ExportDpi.HIGH_200,
  val format: ImageOutputFormat = ImageOutputFormat.PNG,
  val isLoadingSource: Boolean = false,
  val isConverting: Boolean = false,
  val progressText: String = "",
  val generatedImages: List<File> = emptyList(),
  val errorMessage: String? = null,
)

data class ImageToPdfUiState(
  val imageUris: List<Uri> = emptyList(),
  val outputName: String = "Scanned_Document",
  val pageSize: PageSizePreset = PageSizePreset.A4_PORTRAIT,
  val margin: PageMarginPreset = PageMarginPreset.COMPACT,
  val useLossless: Boolean = true,
  val isConverting: Boolean = false,
  val progressText: String = "",
  val outputPdf: File? = null,
  val errorMessage: String? = null,
)

class ConverterViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = WorkspaceRepository(application)
  private val engine = PdfConverterEngine(application, repository)

  private val _pdfToImage = MutableStateFlow(PdfToImageUiState())
  val pdfToImage: StateFlow<PdfToImageUiState> = _pdfToImage.asStateFlow()

  private val _imageToPdf = MutableStateFlow(ImageToPdfUiState())
  val imageToPdf: StateFlow<ImageToPdfUiState> = _imageToPdf.asStateFlow()

  private var loadPdfJob: Job? = null

  fun loadPdfForImages(uri: Uri) {
    loadPdfJob?.cancel()
    loadPdfJob = viewModelScope.launch {
      _pdfToImage.update { it.copy(isLoadingSource = true, errorMessage = null, generatedImages = emptyList()) }
      runCatching {
        val file = repository.copyUriToTempFile(uri, "pdf2img")
        val name = repository.resolveDisplayName(uri) ?: file.name
        val thumbs = engine.renderPdfThumbnails(file, maxWidthPx = 240)
        Triple(file, name, thumbs)
      }.onSuccess { (file, name, thumbs) ->
        _pdfToImage.update {
          it.copy(
            sourceFile = file,
            sourceName = name,
            pageCount = thumbs.size,
            thumbnails = thumbs,
            selectedPages = thumbs.indices.toSet(),
            isLoadingSource = false,
          )
        }
      }.onFailure { err ->
        _pdfToImage.update {
          it.copy(isLoadingSource = false, errorMessage = friendlyPdfError(err, "Failed to read PDF."))
        }
      }
    }
  }

  fun loadWorkspacePdfForImages(file: File) {
    loadPdfJob?.cancel()
    loadPdfJob = viewModelScope.launch {
      _pdfToImage.update { it.copy(isLoadingSource = true, errorMessage = null, generatedImages = emptyList()) }
      runCatching {
        engine.renderPdfThumbnails(file, maxWidthPx = 240)
      }.onSuccess { thumbs ->
        _pdfToImage.update {
          it.copy(
            sourceFile = file,
            sourceName = file.name,
            pageCount = thumbs.size,
            thumbnails = thumbs,
            selectedPages = thumbs.indices.toSet(),
            isLoadingSource = false,
          )
        }
      }.onFailure { err ->
        _pdfToImage.update {
          it.copy(isLoadingSource = false, errorMessage = friendlyPdfError(err, "Failed to read PDF."))
        }
      }
    }
  }

  fun togglePageSelection(index: Int) {
    _pdfToImage.update { state ->
      val next = state.selectedPages.toMutableSet()
      if (!next.add(index)) next.remove(index)
      state.copy(selectedPages = next)
    }
  }

  fun selectAllPages(selectAll: Boolean) {
    _pdfToImage.update { state ->
      state.copy(selectedPages = if (selectAll) state.thumbnails.indices.toSet() else emptySet())
    }
  }

  fun setDpi(dpi: ExportDpi) {
    _pdfToImage.update { it.copy(dpi = dpi) }
  }

  fun setImageFormat(format: ImageOutputFormat) {
    _pdfToImage.update { it.copy(format = format) }
  }

  fun convertPdfToImages() {
    val state = _pdfToImage.value
    val src = state.sourceFile ?: return
    if (state.selectedPages.isEmpty()) {
      _pdfToImage.update { it.copy(errorMessage = "Select at least one page to convert.") }
      return
    }
    viewModelScope.launch {
      _pdfToImage.update { it.copy(isConverting = true, errorMessage = null, progressText = "Preparing renderer...") }
      runCatching {
        engine.pdfToImages(
          pdfFile = src,
          selectedPageIndices = state.selectedPages.sorted(),
          dpi = state.dpi,
          format = state.format,
          baseOutputName = state.sourceName,
          onProgress = { cur, total ->
            _pdfToImage.update { it.copy(progressText = "Rendering page $cur of $total...") }
          },
        )
      }.onSuccess { files ->
        _pdfToImage.update {
          it.copy(isConverting = false, progressText = "", generatedImages = files)
        }
      }.onFailure { err ->
        _pdfToImage.update {
          it.copy(isConverting = false, progressText = "", errorMessage = friendlyPdfError(err, "Conversion failed."))
        }
      }
    }
  }

  // Image to PDF actions
  fun addImages(uris: List<Uri>) {
    if (uris.isEmpty()) return
    _imageToPdf.update { state ->
      state.copy(imageUris = state.imageUris + uris, outputPdf = null, errorMessage = null)
    }
  }

  fun removeImageAt(index: Int) {
    _imageToPdf.update { state ->
      val list = state.imageUris.toMutableList()
      if (index in list.indices) list.removeAt(index)
      state.copy(imageUris = list)
    }
  }

  fun moveImage(fromIndex: Int, toIndex: Int) {
    _imageToPdf.update { state ->
      val list = state.imageUris.toMutableList()
      if (fromIndex in list.indices && toIndex in list.indices) {
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
      }
      state.copy(imageUris = list)
    }
  }

  fun updateOutputName(name: String) {
    _imageToPdf.update { it.copy(outputName = name) }
  }

  fun setPageSize(preset: PageSizePreset) {
    _imageToPdf.update { it.copy(pageSize = preset) }
  }

  fun setMargin(margin: PageMarginPreset) {
    _imageToPdf.update { it.copy(margin = margin) }
  }

  fun setUseLossless(lossless: Boolean) {
    _imageToPdf.update { it.copy(useLossless = lossless) }
  }

  fun convertImagesToPdf() {
    val state = _imageToPdf.value
    if (state.imageUris.isEmpty()) {
      _imageToPdf.update { it.copy(errorMessage = "Pick at least one image first.") }
      return
    }
    viewModelScope.launch {
      _imageToPdf.update { it.copy(isConverting = true, errorMessage = null, progressText = "Packing images...") }
      runCatching {
        engine.imagesToPdf(
          imageUris = state.imageUris,
          outputName = state.outputName.ifBlank { "Images_Document" },
          pageSize = state.pageSize,
          margin = state.margin,
          useLossless = state.useLossless,
          onProgress = { cur, total ->
            _imageToPdf.update { it.copy(progressText = "Embedding image $cur of $total...") }
          },
        )
      }.onSuccess { pdfFile ->
        _imageToPdf.update { it.copy(isConverting = false, progressText = "", outputPdf = pdfFile) }
      }.onFailure { err ->
        _imageToPdf.update {
          it.copy(isConverting = false, progressText = "", errorMessage = friendlyPdfError(err, "PDF creation failed."))
        }
      }
    }
  }

  fun clearError() {
    _pdfToImage.update { it.copy(errorMessage = null) }
    _imageToPdf.update { it.copy(errorMessage = null) }
  }
}
