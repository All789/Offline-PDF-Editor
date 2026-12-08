package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MergeType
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.AdManager
import com.example.ads.findActivity
import com.example.data.local.WorkspaceDocumentEntity
import com.example.ui.components.ResultSuccessBanner
import com.example.ui.components.WorkspacePdfPickerDialog
import com.example.viewmodel.PdfToolsViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MergePdfScreen(
  viewModel: PdfToolsViewModel,
  workspacePdfs: List<WorkspaceDocumentEntity>,
  onExportFile: (File, String) -> Unit,
  onOpenInEditor: (File) -> Unit,
  onNavigateBack: () -> Unit,
) {
  val state by viewModel.mergeState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  var showWorkspacePicker by remember { mutableStateOf(false) }
  var lastAdOutputPath by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(state.isProcessing, state.outputFile) {
    val out = state.outputFile
    if (!state.isProcessing && out != null && out.absolutePath != lastAdOutputPath) {
      lastAdOutputPath = out.absolutePath
      AdManager.showInterstitialIfReady(context.findActivity())
    }
  }

  val openMultipleLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenMultipleDocuments(),
    onResult = { uris -> viewModel.addMergeUris(uris) },
  )

  if (showWorkspacePicker) {
    WorkspacePdfPickerDialog(
      pdfDocuments = workspacePdfs,
      onPickFile = { viewModel.addMergeWorkspaceFile(it) },
      onDismiss = { showWorkspacePicker = false },
    )
  }

  Scaffold(
    topBar = {
      Column {
        TopAppBar(
          title = { Text("Merge PDFs") },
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
              onClick = { openMultipleLauncher.launch(arrayOf("application/pdf")) },
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("merge_pick_pdfs_button"),
            ) {
              Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Add Device PDFs")
            }
            OutlinedButton(
              onClick = { showWorkspacePicker = true },
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("merge_pick_workspace_button"),
            ) {
              Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Workspace")
            }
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

        if (state.items.isNotEmpty()) {
          item {
            Text(
              text = "Merge Queue (${state.items.size} files • ${state.items.sumOf { it.pageCount }} pages total)",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          itemsIndexed(state.items, key = { idx, item -> "${idx}_${item.file.absolutePath}" }) { index, item ->
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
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
                    text = item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "#${index + 1} • ${item.pageCount} page(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                  )
                }
                IconButton(
                  onClick = { viewModel.moveMergeItem(index, index - 1) },
                  enabled = index > 0,
                  modifier = Modifier.size(38.dp),
                ) {
                  Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                }
                IconButton(
                  onClick = { viewModel.moveMergeItem(index, index + 1) },
                  enabled = index < state.items.lastIndex,
                  modifier = Modifier.size(38.dp),
                ) {
                  Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                }
                IconButton(
                  onClick = { viewModel.removeMergeItem(index) },
                  modifier = Modifier.size(38.dp),
                ) {
                  Icon(Icons.Filled.Close, contentDescription = "Remove", modifier = Modifier.size(18.dp))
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
                  onValueChange = viewModel::setMergeOutputName,
                  label = { Text("Merged Output Name") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
                if (state.isProcessing) {
                  LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                  Text(state.statusText, style = MaterialTheme.typography.labelMedium)
                }
                Button(
                  onClick = { viewModel.executeMerge() },
                  enabled = !state.isProcessing && state.items.size >= 2,
                  modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("execute_merge_button"),
                ) {
                  Icon(Icons.Filled.MergeType, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("Merge ${state.items.size} PDFs Offline")
                }
              }
            }
          }
        }

        state.outputFile?.let { out ->
          item {
            ResultSuccessBanner(
              title = "PDFs Merged (Fonts Preserved)",
              file = out,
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
