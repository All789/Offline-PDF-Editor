package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.OfflineStudioBadge
import com.example.ui.components.StudioToolCard

@Composable
fun ToolsHubScreen(
  onOpenPdfToImage: () -> Unit,
  onOpenImageToPdf: () -> Unit,
  onOpenMerge: () -> Unit,
  onOpenSplit: () -> Unit,
  onOpenRotate: () -> Unit,
  onOpenDirectEditor: () -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .widthIn(max = 780.dp)
        .fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "PDF & Image Tools",
              style = MaterialTheme.typography.headlineMedium,
            )
            Text(
              text = "All processing happens locally on your device",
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
                .testTag("tools_settings_button"),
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
        Text(
          text = "Format Conversion",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          StudioToolCard(
            title = "PDF to Image (PNG / JPEG)",
            subtitle = "Render selected or all pages up to 300 DPI",
            icon = Icons.Filled.Image,
            accentColor = MaterialTheme.colorScheme.primary,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            testTag = "tools_pdf_to_image",
            onClick = onOpenPdfToImage,
          )
          StudioToolCard(
            title = "Image to PDF",
            subtitle = "Combine photos into A4, Letter, or Fit-to-Image PDFs",
            icon = Icons.Filled.AddPhotoAlternate,
            accentColor = MaterialTheme.colorScheme.secondary,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            testTag = "tools_image_to_pdf",
            onClick = onOpenImageToPdf,
          )
        }
      }

      item {
        Text(
          text = "Document & Page Tools",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
          modifier = Modifier.padding(top = 4.dp),
        )
      }

      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          StudioToolCard(
            title = "Direct Format-Preserving Editor",
            subtitle = "Edit existing text in-place without breaking fonts, plus ink & highlights",
            icon = Icons.Filled.EditNote,
            accentColor = MaterialTheme.colorScheme.primary,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            testTag = "tools_direct_editor",
            onClick = onOpenDirectEditor,
          )
          StudioToolCard(
            title = "Merge Multiple PDFs",
            subtitle = "Combine and reorder multiple PDFs cleanly",
            icon = Icons.Filled.MergeType,
            accentColor = MaterialTheme.colorScheme.tertiary,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            testTag = "tools_merge_pdf",
            onClick = onOpenMerge,
          )
          StudioToolCard(
            title = "Split & Extract Pages",
            subtitle = "Extract custom page ranges or split every N pages",
            icon = Icons.AutoMirrored.Filled.CallSplit,
            accentColor = MaterialTheme.colorScheme.primary,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            testTag = "tools_split_pdf",
            onClick = onOpenSplit,
          )
          StudioToolCard(
            title = "Rotate, Reorder & Delete",
            subtitle = "Rotate 90°/180°, rearrange page order, and remove pages",
            icon = Icons.Filled.RotateRight,
            accentColor = MaterialTheme.colorScheme.secondary,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            testTag = "tools_rotate_pdf",
            onClick = onOpenRotate,
          )
        }
      }
    }
  }
}
