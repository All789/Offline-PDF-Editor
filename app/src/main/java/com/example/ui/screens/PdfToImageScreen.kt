package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ads.AdManager
import com.example.ads.findActivity
import com.example.data.local.WorkspaceDocumentEntity
import com.example.data.local.WorkspaceRepository
import com.example.pdf.ExportDpi
import com.example.pdf.ImageOutputFormat
import com.example.ui.components.FullscreenZoomImageDialog
import com.example.ui.components.FullscreenZoomPdfDialog
import com.example.ui.components.WorkspacePdfPickerDialog
import com.example.ui.components.formatFileSize
import com.example.viewmodel.ConverterViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PdfToImageScreen(
  viewModel: ConverterViewModel,
  workspacePdfs: List<WorkspaceDocumentEntity>,
  onExportFile: (File, String) -> Unit,
  onNavigateBack: () -> Unit,
) {
  val state by viewModel.pdfToImage.collectAsStateWithLifecycle()
  val context = LocalContext.current
  var showWorkspacePicker by remember { mutableStateOf(false) }
  var previewPdfPageIdx by remember { mutableStateOf<Int?>(null) }
  var previewImageFile by remember { mutableStateOf<File?>(null) }
  var lastAdBatchKey by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(state.isConverting, state.generatedImages) {
    if (!state.isConverting && state.generatedImages.isNotEmpty()) {
      val batchKey = "${state.generatedImages.first().absolutePath}:${state.generatedImages.size}"
      if (batchKey != lastAdBatchKey) {
        lastAdBatchKey = batchKey
        AdManager.showInterstitialIfReady(context.findActivity())
      }
    }
  }

  val openPdfLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri -> uri?.let { viewModel.loadPdfForImages(it) } },
  )

  if (showWorkspacePicker) {
    WorkspacePdfPickerDialog(
      pdfDocuments = workspacePdfs,
      onPickFile = { viewModel.loadWorkspacePdfForImages(it) },
      onDismiss = { showWorkspacePicker = false },
    )
  }

  val activePdf = state.sourceFile
  val pageIdx = previewPdfPageIdx
  if (pageIdx != null && activePdf != null) {
    FullscreenZoomPdfDialog(
      pdfFile = activePdf,
      initialPageIndex = pageIdx,
      onDismiss = { previewPdfPageIdx = null },
    )
  }

  previewImageFile?.let { imgFile ->
    FullscreenZoomImageDialog(
      title = imgFile.name,
      imageModel = imgFile,
      onDismiss = { previewImageFile = null },
    )
  }

  Scaffold(
    topBar = {
      Column {
        TopAppBar(
          title = { Text("PDF to Image", maxLines = 1, overflow = TextOverflow.Ellipsis) },
          colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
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
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        item {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("pdf2img_pick_device_button"),
            ) {
              Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Pick Device PDF")
            }
            OutlinedButton(
              onClick = { showWorkspacePicker = true },
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("pdf2img_pick_workspace_button"),
            ) {
              Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Workspace")
            }
          }
        }

        if (state.isLoadingSource) {
          item {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }

        if (state.sourceFile != null) {
          item {
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = state.sourceName,
                      style = MaterialTheme.typography.titleMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${state.pageCount} pages • ${state.selectedPages.size} selected",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                  Row {
                    TextButton(onClick = { viewModel.selectAllPages(true) }) { Text("All") }
                    TextButton(onClick = { viewModel.selectAllPages(false) }) { Text("None") }
                  }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  items(state.thumbnails, key = { it.originalPageIndex }) { thumb ->
                    val selected = thumb.originalPageIndex in state.selectedPages
                    Column(
                      horizontalAlignment = Alignment.CenterHorizontally,
                      modifier = Modifier
                        .width(92.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable { viewModel.togglePageSelection(thumb.originalPageIndex) }
                        .border(
                          width = if (selected) 2.dp else 1.dp,
                          color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                          shape = MaterialTheme.shapes.small,
                        )
                        .padding(6.dp),
                    ) {
                      Box(
                        modifier = Modifier
                          .fillMaxWidth()
                          .aspectRatio(0.72f)
                          .background(Color.White),
                      ) {
                        thumb.bitmap?.let { bmp ->
                          Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Page ${thumb.originalPageIndex + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                          )
                        }
                        if (selected) {
                          Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                              .align(Alignment.TopEnd)
                              .padding(2.dp)
                              .size(18.dp),
                          )
                        }
                        Surface(
                          shape = MaterialTheme.shapes.extraSmall,
                          color = Color.Black.copy(alpha = 0.6f),
                          modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp)
                            .clickable { previewPdfPageIdx = thumb.originalPageIndex },
                        ) {
                          Icon(
                            imageVector = Icons.Filled.ZoomIn,
                            contentDescription = "Zoom page ${thumb.originalPageIndex + 1}",
                            tint = Color.White,
                            modifier = Modifier
                              .padding(3.dp)
                              .size(14.dp),
                          )
                        }
                      }
                      Spacer(Modifier.height(4.dp))
                      Text(
                        text = "Page ${thumb.originalPageIndex + 1}",
                        style = MaterialTheme.typography.labelSmall,
                      )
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
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Text("Image Format", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  ImageOutputFormat.entries.forEach { fmt ->
                    FilterChip(
                      selected = state.format == fmt,
                      onClick = { viewModel.setImageFormat(fmt) },
                      label = { Text(fmt.label, maxLines = 1, softWrap = false) },
                    )
                  }
                }

                Text("Render Resolution", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  ExportDpi.entries.forEach { dpi ->
                    FilterChip(
                      selected = state.dpi == dpi,
                      onClick = { viewModel.setDpi(dpi) },
                      label = { Text("${dpi.dpi} DPI", maxLines = 1, softWrap = false) },
                    )
                  }
                }

                if (state.isConverting) {
                  LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                  Text(state.progressText, style = MaterialTheme.typography.labelMedium)
                }

                Button(
                  onClick = { viewModel.convertPdfToImages() },
                  enabled = !state.isConverting && state.selectedPages.isNotEmpty(),
                  modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("convert_pdf_to_images_button"),
                ) {
                  Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("Convert ${state.selectedPages.size} Page(s) to ${state.format.extension.uppercase()}")
                }
              }
            }
          }
        }

        if (state.generatedImages.isNotEmpty()) {
          item {
            val canPublicSave = remember(context) {
              WorkspaceRepository(context).canAutoSaveToPublicPhoneMemory()
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = if (canPublicSave) {
                  "Saved to Phone (${state.generatedImages.size} image(s))"
                } else {
                  "Saved in Offline Workspace (${state.generatedImages.size} image(s))"
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.tertiary,
              )
              Text(
                text = if (canPublicSave) {
                  "Folder: Pictures/OfflinePDFEditor/"
                } else {
                  "Tap Export on any image to save a copy to device storage"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          items(state.generatedImages, key = { it.absolutePath }) { imgFile ->
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                AsyncImage(
                  model = imgFile,
                  contentDescription = imgFile.name,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier
                    .size(64.dp)
                    .clip(MaterialTheme.shapes.small)
                    .clickable { previewImageFile = imgFile },
                )
                Column(
                  modifier = Modifier
                    .weight(1f)
                    .clickable { previewImageFile = imgFile },
                ) {
                  Text(
                    text = imgFile.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${formatFileSize(imgFile.length())} • Tap to zoom",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(
                  onClick = { previewImageFile = imgFile },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom image")
                }
                IconButton(
                  onClick = { onExportFile(imgFile, state.format.mimeType) },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(Icons.Filled.Download, contentDescription = "Export image")
                }
                IconButton(
                  onClick = {
                    if (imgFile.exists()) {
                      runCatching {
                        val repo = WorkspaceRepository(context)
                        val intent = repo.createShareIntent(imgFile, state.format.mimeType)
                        context.startActivity(Intent.createChooser(intent, "Share ${imgFile.name}"))
                      }.onFailure {
                        Toast.makeText(context, "No app found to share image.", Toast.LENGTH_SHORT).show()
                      }
                    } else {
                      Toast.makeText(context, "Image file no longer available.", Toast.LENGTH_SHORT).show()
                    }
                  },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(Icons.Filled.Share, contentDescription = "Share image")
                }
              }
            }
          }
        }
      }
    }
  }
}
