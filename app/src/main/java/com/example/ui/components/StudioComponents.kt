package com.example.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ads.AdMobBannerBar
import com.example.ads.PreloadedBannerState
import com.example.ads.PreloadedExitBannerSlot
import com.example.data.local.WorkspaceDocumentEntity
import com.example.data.local.WorkspaceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatFileSize(bytes: Long): String {
  if (bytes < 1024) return "$bytes B"
  val kb = bytes / 1024.0
  if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
  val mb = kb / 1024.0
  return String.format(Locale.US, "%.2f MB", mb)
}

fun formatTimestamp(ms: Long): String {
  val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
  return fmt.format(Date(ms))
}

@Composable
fun OfflineStudioBadge(modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier,
    shape = CircleShape,
    color = MaterialTheme.colorScheme.tertiaryContainer,
    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.CloudOff,
        contentDescription = "Offline Mode Active",
        tint = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier.size(13.dp),
      )
      Text(
        text = "Offline",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onTertiaryContainer,
      )
    }
  }
}

@Composable
fun StudioToolCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  accentColor: Color,
  containerColor: Color,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier
      .testTag(testTag)
      .clip(MaterialTheme.shapes.medium)
      .clickable(onClick = onClick),
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(MaterialTheme.shapes.small)
            .background(containerColor),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = title,
            tint = accentColor,
            modifier = Modifier.size(22.dp),
          )
        }
        Icon(
          imageVector = Icons.AutoMirrored.Filled.ArrowForward,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
          modifier = Modifier.size(16.dp),
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun ResultSuccessBanner(
  title: String,
  file: File,
  mimeType: String,
  onExportToDevice: (File, String) -> Unit,
  onOpenInEditor: ((File) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val repo = remember(context) { WorkspaceRepository(context) }
  val canPublicSave = remember(context) { repo.canAutoSaveToPublicPhoneMemory() }
  val phoneFolder = if (mimeType.startsWith("image/")) "Pictures/OfflinePDFEditor" else "Downloads/OfflinePDFEditor"
  val locationSummary = if (canPublicSave) {
    "Saved to Phone: $phoneFolder/${file.name} (${formatFileSize(file.length())})"
  } else {
    "Saved in Offline Workspace: ${file.name} (${formatFileSize(file.length())})"
  }
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.tertiaryContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.CheckCircle,
          contentDescription = "Success",
          tint = MaterialTheme.colorScheme.tertiary,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
          )
          Text(
            text = locationSummary,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (onOpenInEditor != null && mimeType == "application/pdf") {
          Button(
            onClick = { onOpenInEditor(file) },
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("open_result_in_editor_button"),
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
            ),
          ) {
            Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Edit PDF")
          }
        }
        OutlinedButton(
          onClick = { onExportToDevice(file, mimeType) },
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("export_result_button"),
        ) {
          Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Export")
        }
        Button(
          onClick = {
            if (file.exists()) {
              runCatching {
                val shareIntent = repo.createShareIntent(file, mimeType)
                context.startActivity(Intent.createChooser(shareIntent, "Share ${file.name}"))
              }.onFailure {
                Toast.makeText(context, "No app found to share this file.", Toast.LENGTH_SHORT).show()
              }
            } else {
              Toast.makeText(context, "Output file is no longer available.", Toast.LENGTH_SHORT).show()
            }
          },
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("share_result_button"),
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
        ) {
          Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Share")
        }
      }
    }
  }
}

@Composable
fun DocumentListItem(
  doc: WorkspaceDocumentEntity,
  onOpenInEditor: ((File) -> Unit)?,
  onExport: (File, String) -> Unit,
  onShare: (File, String) -> Unit,
  onTogglePin: (WorkspaceDocumentEntity) -> Unit,
  onDelete: (WorkspaceDocumentEntity) -> Unit,
  onPreview: ((File, String) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val isPdf = doc.mimeType == "application/pdf"
  val file = remember(doc.filePath) { File(doc.filePath) }
  val exists by produceState(initialValue = true, key1 = doc.filePath) {
    value = withContext(Dispatchers.IO) { file.exists() }
  }

  Card(
    modifier = modifier
      .fillMaxWidth()
      .testTag("workspace_doc_card_${doc.id}"),
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(MaterialTheme.shapes.small)
            .background(
              if (isPdf) MaterialTheme.colorScheme.primaryContainer
              else MaterialTheme.colorScheme.secondaryContainer
            ),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = if (isPdf) Icons.Filled.Description else Icons.Filled.Image,
            contentDescription = if (isPdf) "PDF file" else "Image file",
            tint = if (isPdf) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
          )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Text(
            text = doc.fileName,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val pageLabel = if (isPdf) "${doc.pageCount}p • " else ""
          Text(
            text = "$pageLabel${formatFileSize(doc.fileSizeBytes)} • ${doc.toolTag} • ${formatTimestamp(doc.createdAt)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        IconButton(
          onClick = { onTogglePin(doc) },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            imageVector = if (doc.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
            contentDescription = if (doc.isPinned) "Unpin" else "Pin",
            tint = if (doc.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (exists) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (isPdf && onOpenInEditor != null) {
            OutlinedButton(
              onClick = { onOpenInEditor(file) },
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("doc_edit_${doc.id}"),
            ) {
              Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(5.dp))
              Text("Edit")
            }
          } else if (onPreview != null) {
            OutlinedButton(
              onClick = { onPreview(file, doc.mimeType) },
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("doc_preview_${doc.id}"),
            ) {
              Icon(Icons.Filled.ZoomIn, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(5.dp))
              Text("Zoom")
            }
          }
          if (isPdf && onPreview != null) {
            IconButton(
              onClick = { onPreview(file, doc.mimeType) },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("doc_preview_${doc.id}"),
            ) {
              Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom preview")
            }
          }
          IconButton(
            onClick = { onShare(file, doc.mimeType) },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("doc_share_${doc.id}"),
          ) {
            Icon(Icons.Filled.Share, contentDescription = "Share file")
          }
          IconButton(
            onClick = { onDelete(doc) },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("doc_delete_${doc.id}"),
          ) {
            Icon(
              Icons.Filled.DeleteOutline,
              contentDescription = "Delete file",
              tint = MaterialTheme.colorScheme.error,
            )
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "File no longer on disk",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
          TextButton(onClick = { onDelete(doc) }) { Text("Remove") }
        }
      }
    }
  }
}

@Composable
fun FluentRecentDocumentRow(
  doc: WorkspaceDocumentEntity,
  onOpenInEditor: ((File) -> Unit)?,
  onShare: (File, String) -> Unit,
  onPreview: ((File, String) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val isPdf = doc.mimeType == "application/pdf"
  val file = remember(doc.filePath) { File(doc.filePath) }
  val exists by produceState(initialValue = true, key1 = doc.filePath) {
    value = withContext(Dispatchers.IO) { file.exists() }
  }

  Row(
    modifier = modifier
      .fillMaxWidth()
      .clickable(enabled = exists) {
        if (isPdf && onOpenInEditor != null) onOpenInEditor(file)
        else onPreview?.invoke(file, doc.mimeType)
      }
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier = Modifier
        .size(40.dp)
        .clip(MaterialTheme.shapes.small)
        .background(
          if (isPdf) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.secondaryContainer
        ),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = if (isPdf) Icons.Filled.Description else Icons.Filled.Image,
        contentDescription = if (isPdf) "PDF" else "Image",
        tint = if (isPdf) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
        modifier = Modifier.size(20.dp),
      )
    }

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = doc.fileName,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      val pageLabel = if (isPdf) "${doc.pageCount}p • " else ""
      Text(
        text = "$pageLabel${formatFileSize(doc.fileSizeBytes)} • ${formatTimestamp(doc.createdAt)}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (exists) {
      if (isPdf && onOpenInEditor != null) {
        IconButton(
          onClick = { onOpenInEditor(file) },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            Icons.Filled.EditNote,
            contentDescription = "Edit PDF",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      } else if (onPreview != null) {
        IconButton(
          onClick = { onPreview(file, doc.mimeType) },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            Icons.Filled.ZoomIn,
            contentDescription = "Zoom preview",
            tint = MaterialTheme.colorScheme.secondary,
          )
        }
      }
      IconButton(
        onClick = { onShare(file, doc.mimeType) },
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          Icons.Filled.Share,
          contentDescription = "Share file",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
fun WorkspacePdfPickerDialog(
  pdfDocuments: List<WorkspaceDocumentEntity>,
  onPickFile: (File) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Pick from Offline Workspace") },
    text = {
      if (pdfDocuments.isEmpty()) {
        Text(
          text = "No saved workspace PDFs yet. Import a PDF from your device or create a sample PDF.",
          style = MaterialTheme.typography.bodyMedium,
        )
      } else {
        LazyColumn(
          modifier = Modifier.height(280.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(pdfDocuments, key = { it.id }) { doc ->
            val file = remember(doc.filePath) { File(doc.filePath) }
            val exists by produceState(initialValue = true, key1 = doc.filePath) {
              value = withContext(Dispatchers.IO) { file.exists() }
            }
            if (exists) {
              Surface(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(MaterialTheme.shapes.small)
                  .clickable {
                    onPickFile(file)
                    onDismiss()
                  },
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant,
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    Icons.Filled.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      doc.fileName,
                      style = MaterialTheme.typography.titleSmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      "${doc.pageCount} pages • ${formatFileSize(doc.fileSizeBytes)}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    },
  )
}

@Composable
fun ExitAppConfirmDialog(
  onConfirmExit: () -> Unit,
  onDismiss: () -> Unit,
  showAdBanner: Boolean = false,
  preloadedBanner: PreloadedBannerState? = null,
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = MaterialTheme.shapes.extraLarge,
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp,
      border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier
        .padding(horizontal = 12.dp)
        .widthIn(max = 420.dp)
        .fillMaxWidth()
        .testTag("exit_confirm_dialog"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 18.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(28.dp),
          )
          Text(
            text = "Exit App",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
          )
          Text(
            text = "Are you sure you want to exit Offline PDF Editor?",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }

        if (showAdBanner) {
          HorizontalDivider(
            thickness = 0.7.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
          )
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
              .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "Advertisement",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
            if (preloadedBanner != null) {
              PreloadedExitBannerSlot(
                bannerState = preloadedBanner,
                modifier = Modifier.fillMaxWidth(),
              )
            } else {
              AdMobBannerBar(
                modifier = Modifier.fillMaxWidth(),
                showTopDivider = false,
                collapseOnFailure = false,
              )
            }
          }
          HorizontalDivider(
            thickness = 0.7.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
          )
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("exit_confirm_no_button"),
          ) {
            Text("No")
          }
          Button(
            onClick = onConfirmExit,
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .testTag("exit_confirm_yes_button"),
          ) {
            Text("Yes")
          }
        }
      }
    }
  }
}
