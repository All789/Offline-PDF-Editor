package com.example.viewmodel

import android.app.Application
import android.graphics.Color
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.WorkspaceRepository
import com.example.pdf.DirectPdfEditorEngine
import com.example.pdf.EditorFontChoice
import com.example.pdf.EditorPageData
import com.example.pdf.EditorToolMode
import com.example.pdf.PdfAddedText
import com.example.pdf.PdfHighlightItem
import com.example.pdf.PdfInkStroke
import com.example.pdf.PdfTextBlock
import com.example.pdf.friendlyPdfError
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class EditorSnapshot(
  val editedBlocksByPage: Map<Int, List<PdfTextBlock>>,
  val addedTextsByPage: Map<Int, List<PdfAddedText>>,
  val highlightsByPage: Map<Int, List<PdfHighlightItem>>,
  val inkStrokesByPage: Map<Int, List<PdfInkStroke>>,
)

data class DirectEditorUiState(
  val sourceFile: File? = null,
  val sourceDisplayName: String = "",
  val currentPageIndex: Int = 0,
  val pageData: EditorPageData? = null,
  val toolMode: EditorToolMode = EditorToolMode.EDIT_TEXT,
  val showTextBounds: Boolean = false,
  val selectedBlock: PdfTextBlock? = null,
  val activeInlineBlockId: String? = null,
  val pendingAddCoords: Pair<Float, Float>? = null,
  val editedBlocksByPage: Map<Int, List<PdfTextBlock>> = emptyMap(),
  val addedTextsByPage: Map<Int, List<PdfAddedText>> = emptyMap(),
  val highlightsByPage: Map<Int, List<PdfHighlightItem>> = emptyMap(),
  val inkStrokesByPage: Map<Int, List<PdfInkStroke>> = emptyMap(),
  val undoStack: List<EditorSnapshot> = emptyList(),
  val redoStack: List<EditorSnapshot> = emptyList(),
  val activeInkColor: Int = Color.rgb(200, 62, 43),
  val activeHighlightColor: Int = Color.rgb(255, 213, 79),
  val isLoadingPage: Boolean = false,
  val isSaving: Boolean = false,
  val savedOutputFile: File? = null,
  val statusBanner: String? = null,
  val errorMessage: String? = null,
) {
  val hasUnsavedChanges: Boolean
    get() = editedBlocksByPage.values.flatten().any { it.isModified } ||
      addedTextsByPage.values.any { it.isNotEmpty() } ||
      highlightsByPage.values.any { it.isNotEmpty() } ||
      inkStrokesByPage.values.any { it.isNotEmpty() }
}

class DirectEditorViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = WorkspaceRepository(application)
  private val editorEngine = DirectPdfEditorEngine(application, repository)

  private val _uiState = MutableStateFlow(DirectEditorUiState())
  val uiState: StateFlow<DirectEditorUiState> = _uiState.asStateFlow()

  private var openDocJob: Job? = null
  private var pageLoadJob: Job? = null

  fun openPdfUri(uri: Uri) {
    openDocJob?.cancel()
    pageLoadJob?.cancel()
    openDocJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoadingPage = true, errorMessage = null, savedOutputFile = null) }
      runCatching {
        val file = repository.copyUriToTempFile(uri, "editor")
        val name = repository.resolveDisplayName(uri) ?: file.name
        file to name
      }.onSuccess { (file, name) ->
        loadNewDocument(file, name)
      }.onFailure { err ->
        _uiState.update {
          it.copy(isLoadingPage = false, errorMessage = friendlyPdfError(err, "Unable to open PDF."))
        }
      }
    }
  }

  fun openLocalPdfFile(file: File) {
    openDocJob?.cancel()
    loadNewDocument(file, file.name)
  }

  fun createAndOpenSamplePdf() {
    openDocJob?.cancel()
    pageLoadJob?.cancel()
    openDocJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoadingPage = true, errorMessage = null) }
      runCatching {
        editorEngine.createSampleEditablePdf()
      }.onSuccess { file ->
        loadNewDocument(file, file.name)
      }.onFailure { err ->
        _uiState.update {
          it.copy(isLoadingPage = false, errorMessage = friendlyPdfError(err, "Failed to create sample."))
        }
      }
    }
  }

  private fun loadNewDocument(file: File, displayName: String) {
    _uiState.value = DirectEditorUiState(
      sourceFile = file,
      sourceDisplayName = displayName,
      currentPageIndex = 0,
      isLoadingPage = true,
    )
    loadPage(0)
  }

  fun closeDocument() {
    openDocJob?.cancel()
    pageLoadJob?.cancel()
    _uiState.value = DirectEditorUiState()
  }

  fun goToPage(pageIndex: Int) {
    val total = _uiState.value.pageData?.totalPages ?: 1
    val target = pageIndex.coerceIn(0, (total - 1).coerceAtLeast(0))
    if (target == _uiState.value.currentPageIndex && _uiState.value.pageData != null) return
    loadPage(target)
  }

  private fun loadPage(pageIndex: Int) {
    val file = _uiState.value.sourceFile ?: return
    pageLoadJob?.cancel()
    pageLoadJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoadingPage = true,
          selectedBlock = null,
          activeInlineBlockId = null,
          pendingAddCoords = null,
          errorMessage = null,
        )
      }
      runCatching {
        editorEngine.loadEditorPage(file, pageIndex, renderWidthPx = 2400)
      }.onSuccess { data ->
        _uiState.update { state ->
          val existingBlocks = state.editedBlocksByPage[data.pageIndex]
          val updatedMap = if (existingBlocks == null) {
            state.editedBlocksByPage + (data.pageIndex to data.textBlocks)
          } else {
            state.editedBlocksByPage
          }
          state.copy(
            currentPageIndex = data.pageIndex,
            pageData = data,
            editedBlocksByPage = updatedMap,
            isLoadingPage = false,
          )
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(isLoadingPage = false, errorMessage = friendlyPdfError(err, "Failed to render page."))
        }
      }
    }
  }

  fun setToolMode(mode: EditorToolMode) {
    _uiState.update {
      it.copy(
        toolMode = mode,
        selectedBlock = null,
        activeInlineBlockId = null,
        pendingAddCoords = null,
      )
    }
  }

  fun toggleShowTextBounds() {
    _uiState.update { it.copy(showTextBounds = !it.showTextBounds) }
  }

  fun selectTextBlock(block: PdfTextBlock?) {
    _uiState.update { it.copy(selectedBlock = block, activeInlineBlockId = block?.id) }
  }

  fun startInlineEdit(blockId: String?) {
    _uiState.update { it.copy(activeInlineBlockId = blockId, selectedBlock = null) }
  }

  fun commitInlineEdit(blockId: String, newText: String) {
    val pageIdx = _uiState.value.currentPageIndex
    val existing = _uiState.value.editedBlocksByPage[pageIdx].orEmpty().find { it.id == blockId }
    if (existing != null && existing.editedText != newText) {
      updateTextBlock(
        blockId = blockId,
        newText = newText,
        isDeleted = false,
        fontOverride = existing.fontOverride,
        customColorInt = existing.customColorInt,
        customFontSizePt = existing.customFontSizePt,
      )
    }
    _uiState.update { it.copy(activeInlineBlockId = null, selectedBlock = null) }
  }

  fun updateInlineStyle(
    blockId: String,
    fontOverride: EditorFontChoice,
    customFontSizePt: Float?,
  ) {
    val pageIdx = _uiState.value.currentPageIndex
    val existing = _uiState.value.editedBlocksByPage[pageIdx].orEmpty().find { it.id == blockId } ?: return
    updateTextBlock(
      blockId = blockId,
      newText = existing.editedText,
      isDeleted = existing.isDeleted,
      fontOverride = fontOverride,
      customColorInt = existing.customColorInt,
      customFontSizePt = customFontSizePt,
    )
    _uiState.update { it.copy(activeInlineBlockId = blockId) }
  }

  fun deleteInlineBlock(blockId: String) {
    val pageIdx = _uiState.value.currentPageIndex
    val existing = _uiState.value.editedBlocksByPage[pageIdx].orEmpty().find { it.id == blockId } ?: return
    updateTextBlock(
      blockId = blockId,
      newText = "",
      isDeleted = true,
      fontOverride = existing.fontOverride,
      customColorInt = null,
      customFontSizePt = null,
    )
    _uiState.update { it.copy(activeInlineBlockId = null, selectedBlock = null) }
  }

  fun setPendingAddCoords(pdfX: Float, pdfY: Float) {
    _uiState.update { it.copy(pendingAddCoords = pdfX to pdfY) }
  }

  fun dismissPendingAdd() {
    _uiState.update { it.copy(pendingAddCoords = null) }
  }

  private fun captureSnapshot(state: DirectEditorUiState) = EditorSnapshot(
    editedBlocksByPage = state.editedBlocksByPage,
    addedTextsByPage = state.addedTextsByPage,
    highlightsByPage = state.highlightsByPage,
    inkStrokesByPage = state.inkStrokesByPage,
  )

  fun updateTextBlock(
    blockId: String,
    newText: String,
    isDeleted: Boolean,
    fontOverride: EditorFontChoice,
    customColorInt: Int?,
    customFontSizePt: Float?,
  ) {
    _uiState.update { state ->
      val pageIdx = state.currentPageIndex
      val currentList = state.editedBlocksByPage[pageIdx].orEmpty()
      val updatedList = currentList.map { b ->
        if (b.id == blockId) {
          b.copy(
            editedText = newText,
            isDeleted = isDeleted,
            fontOverride = fontOverride,
            customColorInt = customColorInt,
            customFontSizePt = customFontSizePt,
          )
        } else b
      }
      state.copy(
        undoStack = (state.undoStack + captureSnapshot(state)).takeLast(30),
        redoStack = emptyList(),
        editedBlocksByPage = state.editedBlocksByPage + (pageIdx to updatedList),
        selectedBlock = null,
        savedOutputFile = null,
      )
    }
  }

  fun addNewText(
    text: String,
    fontSizePt: Float,
    colorInt: Int,
    fontChoice: EditorFontChoice,
    isBold: Boolean,
  ) {
    val coords = _uiState.value.pendingAddCoords ?: return
    if (text.isBlank()) {
      dismissPendingAdd()
      return
    }
    _uiState.update { state ->
      val pageIdx = state.currentPageIndex
      val newItem = PdfAddedText(
        id = UUID.randomUUID().toString(),
        pageIndex = pageIdx,
        text = text,
        pdfX = coords.first,
        pdfY = coords.second,
        fontSizePt = fontSizePt,
        colorInt = colorInt,
        fontChoice = fontChoice,
        isBold = isBold,
      )
      val existing = state.addedTextsByPage[pageIdx].orEmpty()
      state.copy(
        undoStack = (state.undoStack + captureSnapshot(state)).takeLast(30),
        redoStack = emptyList(),
        addedTextsByPage = state.addedTextsByPage + (pageIdx to (existing + newItem)),
        pendingAddCoords = null,
        savedOutputFile = null,
      )
    }
  }

  fun highlightTextBlock(block: PdfTextBlock) {
    _uiState.update { state ->
      val pageIdx = state.currentPageIndex
      val hl = PdfHighlightItem(
        id = UUID.randomUUID().toString(),
        pageIndex = pageIdx,
        pdfX = block.pdfX,
        pdfY = block.pdfY,
        pdfWidth = block.pdfWidth,
        pdfHeight = block.pdfHeight,
        colorInt = state.activeHighlightColor,
      )
      val existing = state.highlightsByPage[pageIdx].orEmpty()
      state.copy(
        undoStack = (state.undoStack + captureSnapshot(state)).takeLast(30),
        redoStack = emptyList(),
        highlightsByPage = state.highlightsByPage + (pageIdx to (existing + hl)),
        savedOutputFile = null,
      )
    }
  }

  fun addHighlightRect(pdfX: Float, pdfY: Float, widthPt: Float, heightPt: Float) {
    _uiState.update { state ->
      val pageIdx = state.currentPageIndex
      val hl = PdfHighlightItem(
        id = UUID.randomUUID().toString(),
        pageIndex = pageIdx,
        pdfX = pdfX,
        pdfY = pdfY,
        pdfWidth = widthPt,
        pdfHeight = heightPt,
        colorInt = state.activeHighlightColor,
      )
      val existing = state.highlightsByPage[pageIdx].orEmpty()
      state.copy(
        undoStack = (state.undoStack + captureSnapshot(state)).takeLast(30),
        redoStack = emptyList(),
        highlightsByPage = state.highlightsByPage + (pageIdx to (existing + hl)),
        savedOutputFile = null,
      )
    }
  }

  fun addInkStroke(points: List<Pair<Float, Float>>, strokeWidthPt: Float = 2.5f) {
    if (points.size < 2) return
    _uiState.update { state ->
      val pageIdx = state.currentPageIndex
      val stroke = PdfInkStroke(
        id = UUID.randomUUID().toString(),
        pageIndex = pageIdx,
        points = points,
        strokeWidthPt = strokeWidthPt,
        colorInt = state.activeInkColor,
      )
      val existing = state.inkStrokesByPage[pageIdx].orEmpty()
      state.copy(
        undoStack = (state.undoStack + captureSnapshot(state)).takeLast(30),
        redoStack = emptyList(),
        inkStrokesByPage = state.inkStrokesByPage + (pageIdx to (existing + stroke)),
        savedOutputFile = null,
      )
    }
  }

  fun setInkColor(colorInt: Int) {
    _uiState.update { it.copy(activeInkColor = colorInt) }
  }

  fun undo() {
    _uiState.update { state ->
      if (state.undoStack.isEmpty()) return@update state
      val prev = state.undoStack.last()
      state.copy(
        undoStack = state.undoStack.dropLast(1),
        redoStack = (state.redoStack + captureSnapshot(state)).takeLast(30),
        editedBlocksByPage = prev.editedBlocksByPage,
        addedTextsByPage = prev.addedTextsByPage,
        highlightsByPage = prev.highlightsByPage,
        inkStrokesByPage = prev.inkStrokesByPage,
        selectedBlock = null,
      )
    }
  }

  fun redo() {
    _uiState.update { state ->
      if (state.redoStack.isEmpty()) return@update state
      val next = state.redoStack.last()
      state.copy(
        undoStack = (state.undoStack + captureSnapshot(state)).takeLast(30),
        redoStack = state.redoStack.dropLast(1),
        editedBlocksByPage = next.editedBlocksByPage,
        addedTextsByPage = next.addedTextsByPage,
        highlightsByPage = next.highlightsByPage,
        inkStrokesByPage = next.inkStrokesByPage,
        selectedBlock = null,
      )
    }
  }

  fun saveDirectEdits(outputBaseName: String = "") {
    val state = _uiState.value
    val src = state.sourceFile ?: return
    val defaultBase = "${state.sourceDisplayName.removeSuffix(".pdf")}_edited"
    val targetName = outputBaseName.ifBlank { defaultBase }
    viewModelScope.launch {
      _uiState.update { it.copy(isSaving = true, activeInlineBlockId = null, errorMessage = null, statusBanner = null) }
      runCatching {
        editorEngine.saveEditedPdf(
          sourcePdf = src,
          outputName = targetName,
          editedBlocksByPage = state.editedBlocksByPage,
          addedTextsByPage = state.addedTextsByPage,
          highlightsByPage = state.highlightsByPage,
          inkStrokesByPage = state.inkStrokesByPage,
        )
      }.onSuccess { outFile ->
        // Reload freshly saved PDF to show exact baked output while preserving edit capability
        loadNewDocument(outFile, outFile.name)
        val bannerText = if (repository.canAutoSaveToPublicPhoneMemory()) {
          "Saved to Phone: Downloads/OfflinePDFEditor/${outFile.name}"
        } else {
          "Saved in Workspace: ${outFile.name} (tap Export to save a copy to Downloads)"
        }
        _uiState.update {
          it.copy(
            isSaving = false,
            savedOutputFile = outFile,
            statusBanner = bannerText,
          )
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(isSaving = false, errorMessage = friendlyPdfError(err, "Failed to save edited PDF."))
        }
      }
    }
  }

  fun dismissStatus() {
    _uiState.update { it.copy(statusBanner = null, errorMessage = null) }
  }
}
