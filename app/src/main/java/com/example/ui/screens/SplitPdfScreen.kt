package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Remove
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
import com.example.viewmodel.SplitMode
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SplitPdfScreen(
  viewModel: PdfToolsViewModel,
  workspacePdfs: List<WorkspaceDocumentEntity>,
  onExportFile: (File, String) -> Unit,
  onOpenInEditor: (File) -> Unit,
  onNavigateBack: () -> Unit,
) {
  val state by viewModel.splitState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  var showWorkspacePicker by remember { mutableStateOf(false) }
  var previewPageIndex by remember { mutableStateOf<Int?>(null) }
  var lastAdBatchKey by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(state.isProcessing, state.outputFiles) {
    if (!state.isProcessing && state.outputFiles.isNotEmpty()) {
      val batchKey = "${state.outputFiles.first().absolutePath}:${state.outputFiles.size}"
      if (batchKey != lastAdBatchKey) {
        lastAdBatchKey = batchKey
        AdManager.showInterstitialIfReady(context.findActivity())
      }
    }
  }

  val openPdfLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri -> uri?.let { viewModel.loadSplitUri(it) } },
  )

  if (showWorkspacePicker) {
    WorkspacePdfPickerDialog(
      pdfDocuments = workspacePdfs,
      onPickFile = { viewModel.loadSplitWorkspaceFile(it) },
      onDismiss = { showWorkspacePicker = false },
    )
  }

  val activePdf = state.sourceFile
  val pageIdx = previewPageIndex
  if (pageIdx != null && activePdf != null) {
    FullscreenZoomPdfDialog(
      pdfFile = activePdf,
      initialPageIndex = pageIdx,
      onDismiss = { previewPageIndex = null },
    )
  }

  Scaffold(
    topBar = {
      Column {
        TopAppBar(
          title = { Text("Split & Extract PDF") },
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
        verticalArrangement = Arrangement.spacedBy(14.dp),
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
                .testTag("split_pick_pdf_button"),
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
                .testTag("split_pick_workspace_button"),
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
                Text(
                  text = "${state.sourceName} (${state.thumbnails.size} pages)",
                  style = MaterialTheme.typography.titleMedium,
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  items(state.thumbnails, key = { it.originalPageIndex }) { thumb ->
                    val selected = thumb.originalPageIndex in state.selectedPages
                    Column(
                      horizontalAlignment = Alignment.CenterHorizontally,
                      modifier = Modifier
                        .width(86.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable { viewModel.toggleSplitPage(thumb.originalPageIndex) }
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
                            Icons.Filled.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                              .align(Alignment.TopEnd)
                              .padding(2.dp)
                              .size(16.dp),
                          )
                        }
                        Surface(
                          shape = MaterialTheme.shapes.extraSmall,
                          color = Color.Black.copy(alpha = 0.6f),
                          modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp)
                            .clickable { previewPageIndex = thumb.originalPageIndex },
                        ) {
                          Icon(
                            imageVector = Icons.Filled.ZoomIn,
                            contentDescription = "Zoom page ${thumb.originalPageIndex + 1}",
                            tint = Color.White,
                            modifier = Modifier
                              .padding(3.dp)
                              .size(13.dp),
                          )
                        }
                      }
                      Spacer(Modifier.height(4.dp))
                      Text("P.${thumb.originalPageIndex + 1}", style = MaterialTheme.typography.labelSmall)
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
                Text("Split Mode", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  SplitMode.entries.forEach { m ->
                    FilterChip(
                      selected = state.mode == m,
                      onClick = { viewModel.setSplitMode(m) },
                      label = { Text(m.label, maxLines = 1, softWrap = false) },
                    )
                  }
                }

                when (state.mode) {
                  SplitMode.EXTRACT_PAGES -> {
                    OutlinedTextField(
                      value = state.rangeText,
                      onValueChange = viewModel::updateRangeText,
                      label = { Text("Pages or Ranges (e.g. 1-3, 5)") },
                      singleLine = true,
                      modifier = Modifier.fillMaxWidth(),
                    )
                  }
                  SplitMode.SPLIT_EVERY_N -> {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text("Pages per output PDF", style = MaterialTheme.typography.titleSmall)
                      Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                          onClick = { viewModel.setChunkSize(state.chunkSize - 1) },
                          modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                          Icon(Icons.Filled.Remove, contentDescription = "Decrease")
                        }
                        Text(
                          text = state.chunkSize.toString(),
                          style = MaterialTheme.typography.titleMedium,
                          modifier = Modifier.padding(horizontal = 8.dp),
                        )
                        IconButton(
                          onClick = { viewModel.setChunkSize(state.chunkSize + 1) },
                          modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                          Icon(Icons.Filled.Add, contentDescription = "Increase")
                        }
                      }
                    }
                  }
                }

                OutlinedTextField(
                  value = state.outputName,
                  onValueChange = viewModel::setSplitOutputName,
                  label = { Text("Output Name Prefix") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )

                if (state.isProcessing) {
                  LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Button(
                  onClick = { viewModel.executeSplit() },
                  enabled = !state.isProcessing,
                  modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("execute_split_button"),
                ) {
                  Icon(Icons.AutoMirrored.Filled.CallSplit, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text(
                    if (state.mode == SplitMode.EXTRACT_PAGES) "Extract Selected Pages"
                    else "Split Into Separate PDFs"
                  )
                }
              }
            }
          }
        }

        if (state.outputFiles.isNotEmpty()) {
          items(state.outputFiles, key = { it.absolutePath }) { outFile ->
            ResultSuccessBanner(
              title = "Split Output Ready",
              file = outFile,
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
