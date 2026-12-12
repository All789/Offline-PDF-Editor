package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.AdManager
import com.example.ads.findActivity
import com.example.data.local.WorkspaceDocumentEntity
import com.example.ui.components.FullscreenZoomPdfDialog
import com.example.ui.components.ResultSuccessBanner
import com.example.ui.components.WorkspacePdfPickerDialog
import com.example.viewmodel.PdfToolsViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RotatePdfScreen(
  viewModel: PdfToolsViewModel,
  workspacePdfs: List<WorkspaceDocumentEntity>,
  onExportFile: (File, String) -> Unit,
  onOpenInEditor: (File) -> Unit,
  onNavigateBack: () -> Unit,
) {
  val state by viewModel.rotateState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  var showWorkspacePicker by remember { mutableStateOf(false) }
  var previewPagePair by remember { mutableStateOf<Pair<Int, Float>?>(null) }
  var lastAdOutputPath by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(state.isProcessing, state.outputFile) {
    val out = state.outputFile
    if (!state.isProcessing && out != null && out.absolutePath != lastAdOutputPath) {
      lastAdOutputPath = out.absolutePath
      AdManager.showInterstitialIfReady(context.findActivity())
    }
  }

  val openPdfLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri -> uri?.let { viewModel.loadRotateUri(it) } },
  )

  if (showWorkspacePicker) {
    WorkspacePdfPickerDialog(
      pdfDocuments = workspacePdfs,
      onPickFile = { viewModel.loadRotateWorkspaceFile(it) },
      onDismiss = { showWorkspacePicker = false },
    )
  }

  val activePdf = state.sourceFile
  val pagePair = previewPagePair
  if (pagePair != null && activePdf != null) {
    val (origIdx, rotDeg) = pagePair
    FullscreenZoomPdfDialog(
      pdfFile = activePdf,
      initialPageIndex = origIdx,
      rotationOverrideForPage = { pageIdx -> if (pageIdx == origIdx) rotDeg else 0f },
      onDismiss = { previewPagePair = null },
    )
  }

  Scaffold(
    topBar = {
      Column {
        TopAppBar(
          title = { Text("Rotate & Organize Pages") },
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                .testTag("rotate_pick_pdf_button"),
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
                .testTag("rotate_pick_workspace_button"),
            ) {
              Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Workspace")
            }
          }
        }

        if (state.isLoading) {
          item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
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

        if (state.pages.isNotEmpty()) {
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = { viewModel.rotateAllPages(-90) },
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("All -90°")
              }
              OutlinedButton(
                onClick = { viewModel.rotateAllPages(90) },
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("All +90°")
              }
            }
          }

          itemsIndexed(state.pages, key = { idx, item -> "${idx}_${item.originalPageIndex}" }) { index, item ->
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
                    .padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .size(width = 56.dp, height = 74.dp)
                      .clip(MaterialTheme.shapes.small)
                      .background(Color.White)
                      .clickable {
                        previewPagePair = item.originalPageIndex to item.currentRotationDelta.toFloat()
                      },
                    contentAlignment = Alignment.Center,
                  ) {
                    item.bitmap?.let { bmp ->
                      Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Page ${item.originalPageIndex + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                          .fillMaxSize()
                          .graphicsLayer { rotationZ = item.currentRotationDelta.toFloat() },
                      )
                    }
                    Surface(
                      shape = MaterialTheme.shapes.extraSmall,
                      color = Color.Black.copy(alpha = 0.58f),
                      modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Filled.ZoomIn,
                        contentDescription = "Zoom page",
                        tint = Color.White,
                        modifier = Modifier
                          .padding(2.dp)
                          .size(12.dp),
                      )
                    }
                  }

                  Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                  ) {
                    Text(
                      text = "Page ${item.originalPageIndex + 1}",
                      style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                      text = "Added rotation: ${item.currentRotationDelta}° • Tap thumbnail to zoom",
                      style = MaterialTheme.typography.bodySmall,
                      color = if (item.currentRotationDelta != 0) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }

                HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                  horizontalArrangement = Arrangement.SpaceEvenly,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  IconButton(
                    onClick = { viewModel.rotatePageAt(index, -90) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = "Rotate left")
                  }
                  IconButton(
                    onClick = { viewModel.rotatePageAt(index, 90) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate right")
                  }
                  IconButton(
                    onClick = { viewModel.moveRotatePage(index, index - 1) },
                    enabled = index > 0,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Move page up")
                  }
                  IconButton(
                    onClick = { viewModel.moveRotatePage(index, index + 1) },
                    enabled = index < state.pages.lastIndex,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = "Move page down")
                  }
                  IconButton(
                    onClick = { viewModel.removeRotatePageAt(index) },
                    enabled = state.pages.size > 1,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(
                      Icons.Filled.DeleteOutline,
                      contentDescription = "Remove page",
                      tint = if (state.pages.size > 1) MaterialTheme.colorScheme.error
                      else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    )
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
                OutlinedTextField(
                  value = state.outputName,
                  onValueChange = viewModel::setRotateOutputName,
                  label = { Text("Saved PDF Name") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
                if (state.isProcessing) {
                  LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Button(
                  onClick = { viewModel.saveRotatedPdf() },
                  enabled = !state.isProcessing,
                  modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("save_rotated_pdf_button"),
                ) {
                  Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("Save Organized PDF Offline")
                }
              }
            }
          }
        }

        state.outputFile?.let { out ->
          item {
            ResultSuccessBanner(
              title = "Pages Updated (Original Fonts Intact)",
              file = out,
              mimeType = "application/pdf",
              onExportToDevice = onExportFile,
              onOpenInEditor = onOpenInEditor,
            )
          }
        }

        item { Spacer(Modifier.height(16.dp)) }
      }
    }
  }
}
