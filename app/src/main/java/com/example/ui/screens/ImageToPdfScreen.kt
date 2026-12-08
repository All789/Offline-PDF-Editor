package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ads.AdManager
import com.example.ads.findActivity
import com.example.pdf.PageMarginPreset
import com.example.pdf.PageSizePreset
import com.example.ui.components.FullscreenZoomImageDialog
import com.example.ui.components.ResultSuccessBanner
import com.example.viewmodel.ConverterViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImageToPdfScreen(
  viewModel: ConverterViewModel,
  onExportFile: (File, String) -> Unit,
  onOpenInEditor: (File) -> Unit,
  onNavigateBack: () -> Unit,
) {
  val state by viewModel.imageToPdf.collectAsStateWithLifecycle()
  val context = LocalContext.current
  var previewPhoto by remember { mutableStateOf<Pair<Int, Uri>?>(null) }
  var lastAdOutputPath by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(state.isConverting, state.outputPdf) {
    val out = state.outputPdf
    if (!state.isConverting && out != null && out.absolutePath != lastAdOutputPath) {
      lastAdOutputPath = out.absolutePath
      AdManager.showInterstitialIfReady(context.findActivity())
    }
  }

  previewPhoto?.let { (idx, uri) ->
    FullscreenZoomImageDialog(
      title = "Photo Page ${idx + 1}",
      imageModel = uri,
      onDismiss = { previewPhoto = null },
    )
  }

  // Zero-permission Android Photo Picker (Google Play compliant)
  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50),
    onResult = { uris -> viewModel.addImages(uris) },
  )

  Scaffold(
    topBar = {
      Column {
        TopAppBar(
          title = { Text("Image to PDF", maxLines = 1, overflow = TextOverflow.Ellipsis) },
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
          ),
          navigationIcon = {
            IconButton(onClick = onNavigateBack, modifier = Modifier.minimumInteractiveComponentSize()) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
          },
        )
        HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.outline)
      }
    }
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier
          .widthIn(max = 780.dp)
          .fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        item {
          Button(
            onClick = {
              photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("img2pdf_pick_images_button"),
          ) {
            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
              text = if (state.imageUris.isEmpty()) "Select Photos"
              else "Add More Photos (${state.imageUris.size} selected)",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        state.errorMessage?.let { err ->
          item {
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.errorContainer,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = err,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }

        if (state.imageUris.isNotEmpty()) {
          itemsIndexed(state.imageUris, key = { idx, uri -> "${idx}_$uri" }) { index, uri ->
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
              Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { previewPhoto = index to uri }
                    .padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .size(64.dp)
                      .clip(MaterialTheme.shapes.small)
                      .background(MaterialTheme.colorScheme.surfaceVariant),
                  ) {
                    AsyncImage(
                      model = uri,
                      contentDescription = "Selected image ${index + 1}",
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize(),
                    )
                    Surface(
                      shape = MaterialTheme.shapes.extraSmall,
                      color = Color.Black.copy(alpha = 0.6f),
                      modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Filled.ZoomIn,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                          .padding(2.dp)
                          .size(13.dp),
                      )
                    }
                  }

                  Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                  ) {
                    Text(
                      text = "Page ${index + 1}",
                      style = MaterialTheme.typography.titleMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "Tap photo to zoom • ${uri.lastPathSegment ?: "Image"}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }

                  IconButton(
                    onClick = { viewModel.removeImageAt(index) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(
                      Icons.Filled.Close,
                      contentDescription = "Remove image",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }

                HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  TextButton(
                    onClick = { previewPhoto = index to uri },
                  ) {
                    Icon(Icons.Filled.ZoomIn, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Zoom")
                  }
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                      onClick = { viewModel.moveImage(index, index - 1) },
                      enabled = index > 0,
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up")
                    }
                    IconButton(
                      onClick = { viewModel.moveImage(index, index + 1) },
                      enabled = index < state.imageUris.lastIndex,
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down")
                    }
                  }
                }
              }
            }
          }

          item {
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                OutlinedTextField(
                  value = state.outputName,
                  onValueChange = viewModel::updateOutputName,
                  label = { Text("Output PDF File Name") },
                  singleLine = true,
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("img2pdf_filename_input"),
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text("Page Size", style = MaterialTheme.typography.titleSmall)
                  FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    PageSizePreset.entries.forEach { preset ->
                      FilterChip(
                        selected = state.pageSize == preset,
                        onClick = { viewModel.setPageSize(preset) },
                        label = { Text(preset.label, maxLines = 1, softWrap = false) },
                      )
                    }
                  }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text("Margins", style = MaterialTheme.typography.titleSmall)
                  FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    PageMarginPreset.entries.forEach { m ->
                      FilterChip(
                        selected = state.margin == m,
                        onClick = { viewModel.setMargin(m) },
                        label = { Text(m.label, maxLines = 1, softWrap = false) },
                      )
                    }
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(
                    modifier = Modifier
                      .weight(1f)
                      .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                  ) {
                    Text("Ultra-Sharp Text Quality", style = MaterialTheme.typography.titleSmall)
                    Text(
                      "Lossless PNG embedding so zoomed text stays crystal clear",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Switch(
                    checked = state.useLossless,
                    onCheckedChange = viewModel::setUseLossless,
                  )
                }

                if (state.isConverting) {
                  LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                  Text(state.progressText, style = MaterialTheme.typography.labelMedium)
                }

                Button(
                  onClick = { viewModel.convertImagesToPdf() },
                  enabled = !state.isConverting,
                  modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("create_pdf_from_images_button"),
                ) {
                  Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("Create PDF (${state.imageUris.size} Page${if (state.imageUris.size == 1) "" else "s"})")
                }
              }
            }
          }
        }

        state.outputPdf?.let { outPdf ->
          item {
            ResultSuccessBanner(
              title = "PDF Created & Saved to Phone",
              file = outPdf,
              mimeType = "application/pdf",
              onExportToDevice = onExportFile,
              onOpenInEditor = onOpenInEditor,
            )
          }
        }
      }
    }
  }
}
