package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.WorkspaceRepository
import com.example.pdf.PdfConverterEngine
import com.example.pdf.PdfPageThumbnail
import com.example.pdf.PdfToolsEngine
import com.example.pdf.friendlyPdfError
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class MergeInputItem(
  val file: File,
  val displayName: String,
  val pageCount: Int,
)

data class MergeUiState(
  val items: List<MergeInputItem> = emptyList(),
  val outputName: String = "Merged_Document",
  val isProcessing: Boolean = false,
  val statusText: String = "",
  val outputFile: File? = null,
  val errorMessage: String? = null,
)

enum class SplitMode(val label: String) {
  EXTRACT_PAGES("Extract Selected / Range"),
  SPLIT_EVERY_N("Split Every N Pages"),
}

data class SplitUiState(
  val sourceFile: File? = null,
  val sourceName: String = "",
  val thumbnails: List<PdfPageThumbnail> = emptyList(),
  val selectedPages: Set<Int> = emptySet(),
  val mode: SplitMode = SplitMode.EXTRACT_PAGES,
  val rangeText: String = "1",
  val chunkSize: Int = 1,
  val outputName: String = "Split_Document",
  val isLoading: Boolean = false,
  val isProcessing: Boolean = false,
  val outputFiles: List<File> = emptyList(),
  val errorMessage: String? = null,
)

data class RotateUiState(
  val sourceFile: File? = null,
  val sourceName: String = "",
  val pages: List<PdfPageThumbnail> = emptyList(),
  val outputName: String = "Organized_Document",
  val isLoading: Boolean = false,
  val isProcessing: Boolean = false,
  val outputFile: File? = null,
  val errorMessage: String? = null,
)

class PdfToolsViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = WorkspaceRepository(application)
  private val toolsEngine = PdfToolsEngine(repository)
  private val converterEngine = PdfConverterEngine(application, repository)

  private val _mergeState = MutableStateFlow(MergeUiState())
  val mergeState: StateFlow<MergeUiState> = _mergeState.asStateFlow()

  private val _splitState = MutableStateFlow(SplitUiState())
  val splitState: StateFlow<SplitUiState> = _splitState.asStateFlow()

  private val _rotateState = MutableStateFlow(RotateUiState())
  val rotateState: StateFlow<RotateUiState> = _rotateState.asStateFlow()

  private var splitLoadJob: Job? = null
  private var rotateLoadJob: Job? = null

  // --- MERGE ---
  fun addMergeUris(uris: List<Uri>) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      _mergeState.update { it.copy(isProcessing = true, errorMessage = null, outputFile = null) }
      runCatching {
        uris.map { uri ->
          val file = repository.copyUriToTempFile(uri, "merge")
          val name = repository.resolveDisplayName(uri) ?: file.name
          val pages = converterEngine.getPdfPageCount(file)
          MergeInputItem(file, name, pages)
        }
      }.onSuccess { added ->
        _mergeState.update { it.copy(items = it.items + added, isProcessing = false) }
      }.onFailure { err ->
        _mergeState.update {
          it.copy(isProcessing = false, errorMessage = friendlyPdfError(err, "Failed to load PDF."))
        }
      }
    }
  }

  fun addMergeWorkspaceFile(file: File) {
    viewModelScope.launch {
      runCatching {
        val pages = converterEngine.getPdfPageCount(file)
        MergeInputItem(file, file.name, pages)
      }.onSuccess { item ->
        _mergeState.update { it.copy(items = it.items + item, outputFile = null, errorMessage = null) }
      }.onFailure { err ->
        _mergeState.update { it.copy(errorMessage = friendlyPdfError(err, "Failed to read PDF.")) }
      }
    }
  }

  fun moveMergeItem(from: Int, to: Int) {
    _mergeState.update { state ->
      val list = state.items.toMutableList()
      if (from in list.indices && to in list.indices) {
        val moved = list.removeAt(from)
        list.add(to, moved)
      }
      state.copy(items = list)
    }
  }

  fun removeMergeItem(index: Int) {
    _mergeState.update { state ->
      val list = state.items.toMutableList()
      if (index in list.indices) list.removeAt(index)
      state.copy(items = list)
    }
  }

  fun setMergeOutputName(name: String) {
    _mergeState.update { it.copy(outputName = name) }
  }

  fun executeMerge() {
    val state = _mergeState.value
    if (state.items.size < 2) {
      _mergeState.update { it.copy(errorMessage = "Add at least 2 PDF files to merge.") }
      return
    }
    viewModelScope.launch {
      _mergeState.update { it.copy(isProcessing = true, errorMessage = null, statusText = "Merging...") }
      runCatching {
        toolsEngine.mergePdfs(
          inputFiles = state.items.map { it.file },
          outputName = state.outputName.ifBlank { "Merged_Document" },
          onProgress = { msg -> _mergeState.update { it.copy(statusText = msg) } },
        )
      }.onSuccess { out ->
        _mergeState.update { it.copy(isProcessing = false, statusText = "", outputFile = out) }
      }.onFailure { err ->
        _mergeState.update {
          it.copy(isProcessing = false, statusText = "", errorMessage = friendlyPdfError(err, "Merge failed."))
        }
      }
    }
  }

  // --- SPLIT ---
  fun loadSplitUri(uri: Uri) {
    splitLoadJob?.cancel()
    splitLoadJob = viewModelScope.launch {
      _splitState.update { it.copy(isLoading = true, errorMessage = null, outputFiles = emptyList()) }
      runCatching {
        val file = repository.copyUriToTempFile(uri, "split")
        val name = repository.resolveDisplayName(uri) ?: file.name
        val thumbs = converterEngine.renderPdfThumbnails(file, maxWidthPx = 220)
        Triple(file, name, thumbs)
      }.onSuccess { (file, name, thumbs) ->
        _splitState.update {
          it.copy(
            sourceFile = file,
            sourceName = name,
            thumbnails = thumbs,
            selectedPages = setOf(0),
            rangeText = if (thumbs.size > 1) "1-${thumbs.size}" else "1",
            outputName = "${name.removeSuffix(".pdf")}_split",
            isLoading = false,
          )
        }
      }.onFailure { err ->
        _splitState.update {
          it.copy(isLoading = false, errorMessage = friendlyPdfError(err, "Failed to load PDF."))
        }
      }
    }
  }

  fun loadSplitWorkspaceFile(file: File) {
    splitLoadJob?.cancel()
    splitLoadJob = viewModelScope.launch {
      _splitState.update { it.copy(isLoading = true, errorMessage = null, outputFiles = emptyList()) }
      runCatching {
        converterEngine.renderPdfThumbnails(file, maxWidthPx = 220)
      }.onSuccess { thumbs ->
        _splitState.update {
          it.copy(
            sourceFile = file,
            sourceName = file.name,
            thumbnails = thumbs,
            selectedPages = setOf(0),
            rangeText = if (thumbs.size > 1) "1-${thumbs.size}" else "1",
            outputName = "${file.nameWithoutExtension}_split",
            isLoading = false,
          )
        }
      }.onFailure { err ->
        _splitState.update {
          it.copy(isLoading = false, errorMessage = friendlyPdfError(err, "Failed to load PDF."))
        }
      }
    }
  }

  fun setSplitMode(mode: SplitMode) {
    _splitState.update { it.copy(mode = mode) }
  }

  fun toggleSplitPage(index: Int) {
    _splitState.update { state ->
      val next = state.selectedPages.toMutableSet()
      if (!next.add(index)) next.remove(index)
      val formattedRange = next.sorted().joinToString(", ") { (it + 1).toString() }
      state.copy(selectedPages = next, rangeText = formattedRange)
    }
  }

  fun updateRangeText(text: String) {
    val total = _splitState.value.thumbnails.size
    val parsed = if (total > 0) toolsEngine.parsePageRanges(text, total).toSet() else emptySet()
    _splitState.update { it.copy(rangeText = text, selectedPages = parsed) }
  }

  fun setChunkSize(size: Int) {
    _splitState.update { it.copy(chunkSize = size.coerceAtLeast(1)) }
  }

  fun setSplitOutputName(name: String) {
    _splitState.update { it.copy(outputName = name) }
  }

  fun executeSplit() {
    val state = _splitState.value
    val src = state.sourceFile ?: return
    viewModelScope.launch {
      _splitState.update { it.copy(isProcessing = true, errorMessage = null, outputFiles = emptyList()) }
      runCatching {
        when (state.mode) {
          SplitMode.EXTRACT_PAGES -> {
            val indices = toolsEngine.parsePageRanges(state.rangeText, state.thumbnails.size)
              .ifEmpty { state.selectedPages.sorted() }
            val out = toolsEngine.extractPagesAsPdf(
              inputFile = src,
              selectedPageIndicesZeroBased = indices,
              outputName = state.outputName.ifBlank { "Extracted_Pages" },
            )
            listOf(out)
          }
          SplitMode.SPLIT_EVERY_N -> {
            toolsEngine.splitEveryNPages(
              inputFile = src,
              chunkSize = state.chunkSize,
              baseName = state.outputName.ifBlank { "Split_Part" },
              onProgress = { _, _ -> },
            )
          }
        }
      }.onSuccess { files ->
        _splitState.update { it.copy(isProcessing = false, outputFiles = files) }
      }.onFailure { err ->
        _splitState.update {
          it.copy(isProcessing = false, errorMessage = friendlyPdfError(err, "Split failed."))
        }
      }
    }
  }

  // --- ROTATE & ORGANIZE ---
  fun loadRotateUri(uri: Uri) {
    rotateLoadJob?.cancel()
    rotateLoadJob = viewModelScope.launch {
      _rotateState.update { it.copy(isLoading = true, errorMessage = null, outputFile = null) }
      runCatching {
        val file = repository.copyUriToTempFile(uri, "rotate")
        val name = repository.resolveDisplayName(uri) ?: file.name
        val thumbs = converterEngine.renderPdfThumbnails(file, maxWidthPx = 240)
        Triple(file, name, thumbs)
      }.onSuccess { (file, name, thumbs) ->
        _rotateState.update {
          it.copy(
            sourceFile = file,
            sourceName = name,
            pages = thumbs,
            outputName = "${name.removeSuffix(".pdf")}_edited",
            isLoading = false,
          )
        }
      }.onFailure { err ->
        _rotateState.update {
          it.copy(isLoading = false, errorMessage = friendlyPdfError(err, "Failed to load PDF."))
        }
      }
    }
  }

  fun loadRotateWorkspaceFile(file: File) {
    rotateLoadJob?.cancel()
    rotateLoadJob = viewModelScope.launch {
      _rotateState.update { it.copy(isLoading = true, errorMessage = null, outputFile = null) }
      runCatching {
        converterEngine.renderPdfThumbnails(file, maxWidthPx = 240)
      }.onSuccess { thumbs ->
        _rotateState.update {
          it.copy(
            sourceFile = file,
            sourceName = file.name,
            pages = thumbs,
            outputName = "${file.nameWithoutExtension}_edited",
            isLoading = false,
          )
        }
      }.onFailure { err ->
        _rotateState.update {
          it.copy(isLoading = false, errorMessage = friendlyPdfError(err, "Failed to load PDF."))
        }
      }
    }
  }

  fun rotatePageAt(listIndex: Int, deltaDegrees: Int) {
    _rotateState.update { state ->
      val updated = state.pages.mapIndexed { idx, item ->
        if (idx == listIndex) {
          item.copy(currentRotationDelta = ((item.currentRotationDelta + deltaDegrees) % 360 + 360) % 360)
        } else item
      }
      state.copy(pages = updated, outputFile = null)
    }
  }

  fun rotateAllPages(deltaDegrees: Int) {
    _rotateState.update { state ->
      val updated = state.pages.map { item ->
        item.copy(currentRotationDelta = ((item.currentRotationDelta + deltaDegrees) % 360 + 360) % 360)
      }
      state.copy(pages = updated, outputFile = null)
    }
  }

  fun moveRotatePage(from: Int, to: Int) {
    _rotateState.update { state ->
      val list = state.pages.toMutableList()
      if (from in list.indices && to in list.indices) {
        val item = list.removeAt(from)
        list.add(to, item)
      }
      state.copy(pages = list, outputFile = null)
    }
  }

  fun removeRotatePageAt(index: Int) {
    _rotateState.update { state ->
      if (state.pages.size <= 1) return@update state
      val list = state.pages.toMutableList()
      if (index in list.indices) list.removeAt(index)
      state.copy(pages = list, outputFile = null)
    }
  }

  fun setRotateOutputName(name: String) {
    _rotateState.update { it.copy(outputName = name) }
  }

  fun saveRotatedPdf() {
    val state = _rotateState.value
    val src = state.sourceFile ?: return
    viewModelScope.launch {
      _rotateState.update { it.copy(isProcessing = true, errorMessage = null) }
      runCatching {
        toolsEngine.rotateAndOrganizePdf(
          inputFile = src,
          orderedPagesWithDeltaRotation = state.pages.map { it.originalPageIndex to it.currentRotationDelta },
          outputName = state.outputName.ifBlank { "Rotated_Document" },
        )
      }.onSuccess { out ->
        _rotateState.update { it.copy(isProcessing = false, outputFile = out) }
      }.onFailure { err ->
        _rotateState.update {
          it.copy(isProcessing = false, errorMessage = friendlyPdfError(err, "Save failed."))
        }
      }
    }
  }
}
