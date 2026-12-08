package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "workspace_documents")
data class WorkspaceDocumentEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val fileName: String,
  val filePath: String,
  val mimeType: String,
  val toolTag: String,
  val pageCount: Int,
  val fileSizeBytes: Long,
  val createdAt: Long = System.currentTimeMillis(),
  val isPinned: Boolean = false,
)
