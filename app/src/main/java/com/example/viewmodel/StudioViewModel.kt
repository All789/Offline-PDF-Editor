package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppPreferences
import com.example.data.local.WorkspaceDocumentEntity
import com.example.data.local.WorkspaceRepository
import com.example.pdf.DirectPdfEditorEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class StudioViewModel(application: Application) : AndroidViewModel(application) {
  val repository = WorkspaceRepository(application)
  private val preferences = AppPreferences(application)
  private val editorEngine = DirectPdfEditorEngine(application, repository)

  val privacyAccepted: StateFlow<Boolean?> =
    preferences.privacyAccepted
      .map<Boolean, Boolean?> { it }
      .stateIn(viewModelScope, SharingStarted.Eagerly, null)

  val allDocuments: StateFlow<List<WorkspaceDocumentEntity>> =
    repository.allDocuments.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val pdfDocuments: StateFlow<List<WorkspaceDocumentEntity>> =
    repository.pdfDocuments.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _messages = MutableSharedFlow<String>()
  val messages = _messages.asSharedFlow()

  fun acceptPrivacyPolicy() {
    viewModelScope.launch { preferences.setPrivacyAccepted(true) }
  }

  fun togglePin(doc: WorkspaceDocumentEntity) {
    viewModelScope.launch { repository.togglePin(doc) }
  }

  fun deleteDocument(doc: WorkspaceDocumentEntity) {
    viewModelScope.launch {
      repository.deleteDocument(doc)
      _messages.emit("Removed ${doc.fileName}")
    }
  }

  fun exportDocument(sourceFile: File, targetUri: Uri) {
    viewModelScope.launch {
      runCatching {
        repository.exportFileToUri(sourceFile, targetUri)
      }.onSuccess {
        _messages.emit("Saved ${sourceFile.name} to device storage")
      }.onFailure { err ->
        _messages.emit(err.message ?: "Export failed")
      }
    }
  }

  fun createSamplePdf(onCreated: (File) -> Unit = {}) {
    viewModelScope.launch {
      runCatching {
        editorEngine.createSampleEditablePdf()
      }.onSuccess { file ->
        _messages.emit("Created offline sample PDF: ${file.name}")
        onCreated(file)
      }.onFailure { err ->
        _messages.emit(err.message ?: "Could not create sample PDF")
      }
    }
  }
}
