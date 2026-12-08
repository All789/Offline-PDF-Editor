package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.WorkspaceDocumentEntity
import com.example.ui.components.DocumentListItem
import com.example.ui.components.OfflineStudioBadge
import java.io.File

private enum class WorkspaceFilter(val label: String) {
  ALL("All"),
  PDFS("PDFs"),
  IMAGES("Images"),
}

@Composable
fun WorkspaceScreen(
  documents: List<WorkspaceDocumentEntity>,
  onOpenInEditor: (File) -> Unit,
  onExport: (File, String) -> Unit,
  onShare: (File, String) -> Unit,
  onTogglePin: (WorkspaceDocumentEntity) -> Unit,
  onDelete: (WorkspaceDocumentEntity) -> Unit,
  onCreateSamplePdf: () -> Unit,
  onPreview: (File, String) -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var filter by remember { mutableStateOf(WorkspaceFilter.ALL) }

  val filtered = remember(documents, filter) {
    when (filter) {
      WorkspaceFilter.ALL -> documents
      WorkspaceFilter.PDFS -> documents.filter { it.mimeType == "application/pdf" }
      WorkspaceFilter.IMAGES -> documents.filter { it.mimeType.startsWith("image/") }
    }
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .widthIn(max = 780.dp)
        .fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Offline Workspace", style = MaterialTheme.typography.headlineMedium)
            Text(
              text = "${documents.size} local file(s) stored privately on device",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            OfflineStudioBadge()
            IconButton(
              onClick = onOpenSettings,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("workspace_settings_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = "Settings",
                tint = MaterialTheme.colorScheme.onBackground,
              )
            }
          }
        }
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          WorkspaceFilter.entries.forEach { f ->
            FilterChip(
              selected = filter == f,
              onClick = { filter = f },
              label = { Text(f.label) },
              modifier = Modifier.testTag("workspace_filter_${f.name.lowercase()}"),
            )
          }
        }
      }

      if (filtered.isEmpty()) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          ) {
            Column(
              modifier = Modifier.padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                Icons.Filled.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp),
              )
              Text("No files in this view yet", style = MaterialTheme.typography.titleSmall)
              Text(
                text = "Converted images, merged PDFs, and edited documents appear here automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              OutlinedButton(
                onClick = onCreateSamplePdf,
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("  Create Sample PDF")
              }
            }
          }
        }
      } else {
        items(filtered, key = { it.id }) { doc ->
          DocumentListItem(
            doc = doc,
            onOpenInEditor = onOpenInEditor,
            onExport = onExport,
            onShare = onShare,
            onTogglePin = onTogglePin,
            onDelete = onDelete,
            onPreview = onPreview,
          )
        }
      }
    }
  }
}
