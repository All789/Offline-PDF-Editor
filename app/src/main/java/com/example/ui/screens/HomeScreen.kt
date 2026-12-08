package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesomeMotion
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.WorkspaceDocumentEntity
import com.example.ui.components.FluentRecentDocumentRow
import com.example.ui.components.OfflineStudioBadge
import com.example.ui.components.StudioToolCard
import java.io.File

@Composable
fun HomeScreen(
  recentDocs: List<WorkspaceDocumentEntity>,
  onOpenDirectEditor: () -> Unit,
  onOpenPdfToImage: () -> Unit,
  onOpenImageToPdf: () -> Unit,
  onOpenMerge: () -> Unit,
  onOpenSplit: () -> Unit,
  onOpenRotate: () -> Unit,
  onOpenWorkspace: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenFileInEditor: (File) -> Unit,
  onCreateSamplePdf: () -> Unit,
  onExportDoc: (File, String) -> Unit,
  onShareDoc: (File, String) -> Unit,
  onTogglePin: (WorkspaceDocumentEntity) -> Unit,
  onDeleteDoc: (WorkspaceDocumentEntity) -> Unit,
  onPreviewDoc: (File, String) -> Unit,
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
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Clean Microsoft 365 style top bar
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              shape = MaterialTheme.shapes.small,
              color = Color.White,
              border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
            ) {
              Image(
                painter = painterResource(id = R.drawable.img_user_app_logo),
                contentDescription = "Offline PDF Editor Logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                  .size(44.dp)
                  .padding(2.dp),
              )
            }
            Text(
              text = "Offline PDF Editor",
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            OfflineStudioBadge()
            IconButton(
              onClick = onOpenSettings,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("home_settings_button"),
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

      // Calm Fluent Featured Card (Direct Format-Preserving PDF Editor)
      item {
        Card(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("featured_direct_editor_card")
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onOpenDirectEditor),
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
          elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
          Column {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                .padding(horizontal = 16.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Surface(
                shape = MaterialTheme.shapes.medium,
                color = Color.White,
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
              ) {
                Image(
                  painter = painterResource(id = R.drawable.img_user_app_logo),
                  contentDescription = "Offline PDF Editor Emblem",
                  contentScale = ContentScale.Fit,
                  modifier = Modifier
                    .size(64.dp)
                    .padding(3.dp),
                )
              }
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = "Direct PDF Editor",
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "Edit text directly in-place while preserving original fonts & layout.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                )
              }
            }

            HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.outline)

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = onOpenDirectEditor,
                modifier = Modifier
                  .weight(1f)
                  .minimumInteractiveComponentSize()
                  .testTag("hero_launch_editor_button"),
              ) {
                Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Editor")
              }
              OutlinedButton(
                onClick = onCreateSamplePdf,
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .testTag("create_sample_pdf_button"),
              ) {
                Icon(Icons.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sample PDF")
              }
            }
          }
        }
      }

      // Structured Microsoft-style Actions Grid
      item {
        Text(
          text = "Quick Tools",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            StudioToolCard(
              title = "PDF to Image",
              subtitle = "PNG / JPEG up to 300 DPI",
              icon = Icons.Filled.Image,
              accentColor = MaterialTheme.colorScheme.primary,
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              testTag = "home_pdf_to_image_card",
              onClick = onOpenPdfToImage,
              modifier = Modifier.weight(1f),
            )
            StudioToolCard(
              title = "Image to PDF",
              subtitle = "Pack photos into A4 / Letter",
              icon = Icons.Filled.AddPhotoAlternate,
              accentColor = MaterialTheme.colorScheme.secondary,
              containerColor = MaterialTheme.colorScheme.secondaryContainer,
              testTag = "home_image_to_pdf_card",
              onClick = onOpenImageToPdf,
              modifier = Modifier.weight(1f),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            StudioToolCard(
              title = "Merge PDFs",
              subtitle = "Combine multiple files",
              icon = Icons.Filled.MergeType,
              accentColor = MaterialTheme.colorScheme.tertiary,
              containerColor = MaterialTheme.colorScheme.tertiaryContainer,
              testTag = "home_merge_pdf_card",
              onClick = onOpenMerge,
              modifier = Modifier.weight(1f),
            )
            StudioToolCard(
              title = "Split PDF",
              subtitle = "Extract pages or ranges",
              icon = Icons.AutoMirrored.Filled.CallSplit,
              accentColor = MaterialTheme.colorScheme.primary,
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              testTag = "home_split_pdf_card",
              onClick = onOpenSplit,
              modifier = Modifier.weight(1f),
            )
          }

          StudioToolCard(
            title = "Rotate & Organize Pages",
            subtitle = "Rotate 90°/180°, reorder, or delete pages",
            icon = Icons.Filled.RotateRight,
            accentColor = MaterialTheme.colorScheme.secondary,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            testTag = "home_rotate_pdf_card",
            onClick = onOpenRotate,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }

      // Clean OneDrive / Office style Recent Files Section
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Recent",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          if (recentDocs.isNotEmpty()) {
            TextButton(onClick = onOpenWorkspace) {
              Text("See all (${recentDocs.size})")
            }
          }
        }
      }

      if (recentDocs.isEmpty()) {
        item {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
          ) {
            Row(
              modifier = Modifier.padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(40.dp)
                  .clip(MaterialTheme.shapes.small)
                  .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Filled.AutoAwesomeMotion,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(20.dp),
                )
              }
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "No recent files yet",
                  style = MaterialTheme.typography.titleSmall,
                )
                Text(
                  text = "Edited PDFs and converted images appear here and save to Phone Memory.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      } else {
        item {
          val shownDocs = recentDocs.take(5)
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          ) {
            Column {
              shownDocs.forEachIndexed { idx, doc ->
                FluentRecentDocumentRow(
                  doc = doc,
                  onOpenInEditor = onOpenFileInEditor,
                  onShare = onShareDoc,
                  onPreview = onPreviewDoc,
                )
                if (idx < shownDocs.lastIndex) {
                  HorizontalDivider(
                    thickness = 0.7.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                    modifier = Modifier.padding(start = 66.dp),
                  )
                }
              }
            }
          }
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}
