package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkspaceDao {
  @Query("SELECT * FROM workspace_documents ORDER BY isPinned DESC, createdAt DESC")
  fun observeAll(): Flow<List<WorkspaceDocumentEntity>>

  @Query("SELECT * FROM workspace_documents WHERE mimeType = 'application/pdf' ORDER BY isPinned DESC, createdAt DESC")
  fun observePdfs(): Flow<List<WorkspaceDocumentEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(doc: WorkspaceDocumentEntity): Long

  @Query("UPDATE workspace_documents SET isPinned = :pinned WHERE id = :id")
  suspend fun setPinned(id: Long, pinned: Boolean)

  @Query("DELETE FROM workspace_documents WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("SELECT * FROM workspace_documents WHERE filePath = :path LIMIT 1")
  suspend fun findByPath(path: String): WorkspaceDocumentEntity?
}
