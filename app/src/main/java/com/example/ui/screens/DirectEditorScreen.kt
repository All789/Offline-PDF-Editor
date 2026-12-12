package com.example.ui.screens

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.Typeface as AndroidTypeface
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Typeface as ComposeTypeface
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ads.AdManager
import com.example.ads.findActivity
import com.example.data.local.WorkspaceDocumentEntity
import com.example.data.local.WorkspaceRepository
import com.example.pdf.EditorFontChoice
import com.example.pdf.EditorToolMode
import com.example.ui.components.OfflineStudioBadge
import com.example.ui.components.WorkspacePdfPickerDialog
import com.example.ui.components.ZoomableViewport
import com.example.viewmodel.DirectEditorViewModel
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private val PdfSansFontFamily = FontFamily(Font(R.font.arimo, FontWeight.Normal))
private val PdfSerifFontFamily = FontFamily(Font(R.font.tinos, FontWeight.Normal))
private val PdfMonoFontFamily = FontFamily(Font(R.font.cousine, FontWeight.Normal))

@Composable
fun DirectEditorScreen(
  viewModel: DirectEditorViewModel,
  workspacePdfs: List<WorkspaceDocumentEntity>,
  onExportFile: (File, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val focusManager = LocalFocusManager.current
  var showWorkspacePicker by remember { mutableStateOf(false) }
  var showDiscardConfirmDialog by remember { mutableStateOf(false) }
  var zoomScale by remember { mutableFloatStateOf(1.0f) }
  var panOffset by remember { mutableStateOf(Offset.Zero) }

  // Live draft text for the currently focused inline box inside the PDF
  var activeDraftText by remember(state.activeInlineBlockId) {
    val block = state.editedBlocksByPage[state.currentPageIndex]
      ?.find { it.id == state.activeInlineBlockId }
    mutableStateOf(block?.editedText.orEmpty())
  }

  LaunchedEffect(state.currentPageIndex, state.sourceFile) {
    zoomScale = 1.0f
    panOffset = Offset.Zero
  }

  LaunchedEffect(state.sourceFile) {
    if (state.sourceFile == null) {
      showDiscardConfirmDialog = false
    }
  }

  var lastAdOutputPath by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(state.savedOutputFile) {
    val saved = state.savedOutputFile
    if (saved != null && saved.absolutePath != lastAdOutputPath) {
      lastAdOutputPath = saved.absolutePath
      AdManager.showInterstitialIfReady(context.findActivity())
    }
  }

  val openPdfLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri -> uri?.let { viewModel.openPdfUri(it) } },
  )

  if (showWorkspacePicker) {
    WorkspacePdfPickerDialog(
      pdfDocuments = workspacePdfs,
      onPickFile = { viewModel.openLocalPdfFile(it) },
      onDismiss = { showWorkspacePicker = false },
    )
  }

  if (state.pendingAddCoords != null) {
    AddTextAnnotationDialog(
      onDismiss = { viewModel.dismissPendingAdd() },
      onConfirm = { text, fontSize, colorInt, fontChoice, isBold ->
        viewModel.addNewText(text, fontSize, colorInt, fontChoice, isBold)
      },
    )
  }

  fun commitActiveInlineIfAny() {
    val id = state.activeInlineBlockId ?: return
    viewModel.commitInlineEdit(id, activeDraftText)
    focusManager.clearFocus()
  }

  fun requestCloseDocument() {
    if (state.isSaving) return
    commitActiveInlineIfAny()
    if (state.hasUnsavedChanges) {
      showDiscardConfirmDialog = true
    } else {
      viewModel.closeDocument()
    }
  }

  if (showDiscardConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showDiscardConfirmDialog = false },
      title = { Text("Close PDF?") },
      text = {
        Text("You have unsaved edits. Discard your changes and return to the blank editor screen?")
      },
      confirmButton = {
        Button(
          onClick = {
            showDiscardConfirmDialog = false
            viewModel.closeDocument()
          },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("editor_discard_yes_button"),
        ) {
          Text("Yes")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showDiscardConfirmDialog = false },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("editor_discard_no_button"),
        ) {
          Text("No")
        }
      },
    )
  }

  BackHandler(
    enabled = showDiscardConfirmDialog ||
      state.activeInlineBlockId != null ||
      state.pendingAddCoords != null ||
      state.sourceFile != null ||
      state.isLoadingPage,
  ) {
    when {
      showDiscardConfirmDialog -> showDiscardConfirmDialog = false
      state.pendingAddCoords != null -> viewModel.dismissPendingAdd()
      state.activeInlineBlockId != null -> commitActiveInlineIfAny()
      else -> requestCloseDocument()
    }
  }

  Column(modifier = modifier.fillMaxSize()) {
    // Empty state launcher when no PDF is open
    if (state.sourceFile == null && !state.isLoadingPage) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(16.dp),
        contentAlignment = Alignment.Center,
      ) {
        Card(
          modifier = Modifier.widthIn(max = 560.dp),
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Filled.EditNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
              )
              OfflineStudioBadge()
            }
            Text(
              text = "Direct Format-Preserving PDF Editor",
              style = MaterialTheme.typography.headlineSmall,
            )
            Text(
              text = "Tap any line on the PDF to edit directly inside the original text box without popups or font changes. Save writes directly to phone memory.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            state.errorMessage?.let { err ->
              Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = err,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                  )
                  IconButton(
                    onClick = { viewModel.dismissStatus() },
                    modifier = Modifier.size(28.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Filled.Close,
                      contentDescription = "Dismiss error",
                      tint = MaterialTheme.colorScheme.onErrorContainer,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }
            }

            Button(
              onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
              modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("editor_open_device_pdf"),
            ) {
              Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text("Open PDF from Device")
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = { showWorkspacePicker = true },
                modifier = Modifier
                  .weight(1f)
                  .minimumInteractiveComponentSize()
                  .testTag("editor_open_workspace_pdf"),
              ) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Workspace")
              }
              OutlinedButton(
                onClick = { viewModel.createAndOpenSamplePdf() },
                modifier = Modifier
                  .weight(1f)
                  .minimumInteractiveComponentSize()
                  .testTag("editor_open_sample_pdf"),
              ) {
                Icon(Icons.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sample PDF")
              }
            }
          }
        }
      }
      return
    }

    // Active Editor Header Bar (Clean 2-row layout — no squished vertical wrapping)
    Surface(
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
      Column {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          IconButton(
            onClick = { requestCloseDocument() },
            enabled = !state.isSaving,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("editor_close_document_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Close PDF and return to editor home",
            )
          }
          Text(
            text = state.sourceDisplayName.ifBlank { "Opening PDF..." },
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          // 1-Tap Direct Save straight to Phone Memory
          Button(
            onClick = {
              commitActiveInlineIfAny()
              viewModel.saveDirectEdits()
            },
            enabled = !state.isSaving && !state.isLoadingPage,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("editor_save_button"),
          ) {
            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Save")
          }
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          val blockCount = state.editedBlocksByPage[state.currentPageIndex]?.size ?: 0
          Text(
            text = "Tap text to edit ($blockCount lines)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp),
          )

          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = {
                commitActiveInlineIfAny()
                viewModel.undo()
              },
              enabled = state.undoStack.isNotEmpty(),
              modifier = Modifier.size(40.dp),
            ) {
              Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", modifier = Modifier.size(20.dp))
            }
            IconButton(
              onClick = {
                commitActiveInlineIfAny()
                viewModel.redo()
              },
              enabled = state.redoStack.isNotEmpty(),
              modifier = Modifier.size(40.dp),
            ) {
              Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", modifier = Modifier.size(20.dp))
            }
            IconButton(
              onClick = { viewModel.toggleShowTextBounds() },
              modifier = Modifier.size(40.dp),
            ) {
              Icon(
                imageVector = if (state.showTextBounds) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                contentDescription = "Toggle text box guides",
                modifier = Modifier.size(20.dp),
              )
            }
            IconButton(
              onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
              modifier = Modifier.size(40.dp),
            ) {
              Icon(Icons.Filled.FileOpen, contentDescription = "Open another PDF", modifier = Modifier.size(20.dp))
            }
          }
        }

        // Crisp Compact Docked Live Inline Editor Strip (synced 2-way with the in-place PDF box)
        val activeBlockId = state.activeInlineBlockId
        if (activeBlockId != null) {
          val activeBlock = state.editedBlocksByPage[state.currentPageIndex]
            ?.find { it.id == activeBlockId }
          val currentFontSizePt = activeBlock?.customFontSizePt ?: activeBlock?.fontSizePt ?: 12f
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                OutlinedTextField(
                  value = activeDraftText,
                  onValueChange = { activeDraftText = it },
                  singleLine = false,
                  maxLines = 3,
                  textStyle = TextStyle(fontSize = 14.sp),
                  placeholder = { Text("Type text...") },
                  keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                  keyboardActions = KeyboardActions(onDone = { commitActiveInlineIfAny() }),
                  modifier = Modifier
                    .weight(1f)
                    .testTag("docked_inline_textfield"),
                )
                Button(
                  onClick = { commitActiveInlineIfAny() },
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("inline_edit_done_button"),
                ) {
                  Icon(Icons.Filled.Check, contentDescription = "Apply edit", modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(3.dp))
                  Text("Done")
                }
              }
              if (activeBlock != null) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  EditorFontChoice.entries.forEach { choice ->
                    val shortLabel = when (choice) {
                      EditorFontChoice.PRESERVE_ORIGINAL -> "Auto"
                      EditorFontChoice.SANS -> "Sans"
                      EditorFontChoice.SERIF -> "Serif"
                      EditorFontChoice.MONO -> "Mono"
                    }
                    FilterChip(
                      selected = activeBlock.fontOverride == choice,
                      onClick = {
                        viewModel.updateInlineStyle(
                          blockId = activeBlockId,
                          fontOverride = choice,
                          customFontSizePt = activeBlock.customFontSizePt,
                        )
                      },
                      label = { Text(shortLabel, style = MaterialTheme.typography.labelSmall) },
                    )
                  }
                  IconButton(
                    onClick = {
                      val next = (currentFontSizePt - 0.5f).coerceAtLeast(5.5f)
                      viewModel.updateInlineStyle(
                        blockId = activeBlockId,
                        fontOverride = activeBlock.fontOverride,
                        customFontSizePt = next,
                      )
                    },
                    modifier = Modifier.size(32.dp),
                  ) {
                    Icon(Icons.Filled.Remove, contentDescription = "Decrease font size", modifier = Modifier.size(16.dp))
                  }
                  Text(
                    text = "${String.format(Locale.US, "%.1f", currentFontSizePt)}pt",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                  )
                  IconButton(
                    onClick = {
                      val next = (currentFontSizePt + 0.5f).coerceAtMost(48f)
                      viewModel.updateInlineStyle(
                        blockId = activeBlockId,
                        fontOverride = activeBlock.fontOverride,
                        customFontSizePt = next,
                      )
                    },
                    modifier = Modifier.size(32.dp),
                  ) {
                    Icon(Icons.Filled.Add, contentDescription = "Increase font size", modifier = Modifier.size(16.dp))
                  }
                  IconButton(
                    onClick = {
                      viewModel.deleteInlineBlock(activeBlockId)
                      focusManager.clearFocus()
                    },
                    modifier = Modifier.size(32.dp),
                  ) {
                    Icon(
                      Icons.Filled.DeleteOutline,
                      contentDescription = "Delete text",
                      tint = MaterialTheme.colorScheme.error,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  IconButton(
                    onClick = {
                      viewModel.startInlineEdit(null)
                      focusManager.clearFocus()
                    },
                    modifier = Modifier.size(32.dp),
                  ) {
                    Icon(
                      Icons.Filled.Close,
                      contentDescription = "Cancel edit",
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }
        }

        if (state.isSaving || state.isLoadingPage) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        state.statusBanner?.let { msg ->
          val saved = state.savedOutputFile
          Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = msg,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              if (saved != null && saved.exists()) {
                TextButton(
                  onClick = { onExportFile(saved, "application/pdf") }
                ) {
                  Text("Export")
                }
                TextButton(
                  onClick = {
                    runCatching {
                      val repo = WorkspaceRepository(context)
                      val intent = repo.createShareIntent(saved, "application/pdf")
                      context.startActivity(Intent.createChooser(intent, "Share ${saved.name}"))
                    }.onFailure {
                      Toast.makeText(context, "No app found to share PDF.", Toast.LENGTH_SHORT).show()
                    }
                  }
                ) {
                  Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                  Spacer(Modifier.width(3.dp))
                  Text("Share")
                }
              }
              IconButton(onClick = { viewModel.dismissStatus() }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Dismiss", modifier = Modifier.size(14.dp))
              }
            }
          }
        }

        state.errorMessage?.let { err ->
          Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
            Text(
              text = err,
              color = MaterialTheme.colorScheme.onErrorContainer,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.padding(10.dp),
            )
          }
        }
      }
    }

    // Center Interactive PDF Canvas Area
    val pageData = state.pageData
    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceVariant),
      contentAlignment = Alignment.Center,
    ) {
      if (pageData == null) {
        CircularProgressIndicator()
      } else {
        val currentBlocks = state.editedBlocksByPage[pageData.pageIndex].orEmpty()
        val currentAdded = state.addedTextsByPage[pageData.pageIndex].orEmpty()
        val currentHighlights = state.highlightsByPage[pageData.pageIndex].orEmpty()
        val currentInk = state.inkStrokesByPage[pageData.pageIndex].orEmpty()
        val activeDragPoints = remember { mutableStateListOf<Pair<Float, Float>>() }

        ZoomableViewport(
          scale = zoomScale,
          onScaleChange = { zoomScale = it },
          offset = panOffset,
          onOffsetChange = { panOffset = it },
          minScale = 1f,
          maxScale = 5f,
          singleFingerDrawActive = (state.toolMode == EditorToolMode.INK),
          enableDoubleTap = (state.activeInlineBlockId == null),
          modifier = Modifier.fillMaxSize(),
        ) {
          BoxWithConstraints(
            modifier = Modifier
              .fillMaxSize()
              .padding(12.dp),
            contentAlignment = Alignment.Center,
          ) {
            val aspect = pageData.pageWidthPt / pageData.pageHeightPt.coerceAtLeast(1f)
            val availW = (maxWidth - 24.dp).coerceAtLeast(180.dp)
            val availH = (maxHeight - 24.dp).coerceAtLeast(180.dp)
            val fitByWidthH = availW / aspect
            val (canvasWidthDp, canvasHeightDp) = if (fitByWidthH <= availH) {
              availW to fitByWidthH
            } else {
              (availH * aspect) to availH
            }
            val density = LocalDensity.current
            val canvasWidthPx = with(density) { canvasWidthDp.toPx() }
            val canvasHeightPx = with(density) { canvasHeightDp.toPx() }
            val scaleX = canvasWidthPx / pageData.pageWidthPt.coerceAtLeast(1f)
            val scaleY = canvasHeightPx / pageData.pageHeightPt.coerceAtLeast(1f)

            Box(
              modifier = Modifier
                .size(width = canvasWidthDp, height = canvasHeightDp)
                .clipToBounds()
                .background(Color.White)
                .border(1.dp, MaterialTheme.colorScheme.outline)
                .pointerInput(state.toolMode, state.activeInlineBlockId, pageData.pageIndex, scaleX, scaleY) {
                  detectTapGestures { offset ->
                    if (state.activeInlineBlockId != null) {
                      commitActiveInlineIfAny()
                    }
                    if (state.toolMode == EditorToolMode.ADD_TEXT) {
                      val pdfX = (offset.x / scaleX).coerceIn(8f, pageData.pageWidthPt - 24f)
                      val pdfY = (pageData.pageHeightPt - offset.y / scaleY).coerceIn(12f, pageData.pageHeightPt - 12f)
                      viewModel.setPendingAddCoords(pdfX, pdfY)
                    }
                  }
                }
                .pointerInput(state.toolMode, pageData.pageIndex, scaleX, scaleY) {
                  if (state.toolMode == EditorToolMode.INK) {
                    detectDragGestures(
                      onDragStart = { startOffset ->
                        activeDragPoints.clear()
                        val pdfX = startOffset.x / scaleX
                        val pdfY = pageData.pageHeightPt - startOffset.y / scaleY
                        activeDragPoints.add(pdfX to pdfY)
                      },
                      onDrag = { change, _ ->
                        change.consume()
                        val pdfX = (change.position.x / scaleX).coerceIn(0f, pageData.pageWidthPt)
                        val pdfY = (pageData.pageHeightPt - change.position.y / scaleY).coerceIn(0f, pageData.pageHeightPt)
                        activeDragPoints.add(pdfX to pdfY)
                      },
                      onDragEnd = {
                        if (activeDragPoints.size >= 2) {
                          viewModel.addInkStroke(activeDragPoints.toList())
                        }
                        activeDragPoints.clear()
                      },
                      onDragCancel = { activeDragPoints.clear() },
                    )
                  }
                },
            ) {
              // 1. Rendered crisp PDF page background
              Image(
                bitmap = pageData.renderedBitmap.asImageBitmap(),
                contentDescription = "PDF Page ${pageData.pageIndex + 1}",
                contentScale = ContentScale.FillBounds,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
              )

              // 2. Vector Highlights & Ink Strokes Preview Layer
              Canvas(modifier = Modifier.fillMaxSize()) {
                for (hl in currentHighlights) {
                  val left = hl.pdfX * scaleX
                  val top = (pageData.pageHeightPt - (hl.pdfY + hl.pdfHeight)) * scaleY
                  drawRect(
                    color = Color(hl.colorInt).copy(alpha = 0.35f),
                    topLeft = Offset(left, top),
                    size = Size(hl.pdfWidth * scaleX, hl.pdfHeight * scaleY),
                  )
                }

                for (stroke in currentInk) {
                  if (stroke.points.size < 2) continue
                  val path = Path().apply {
                    val first = stroke.points.first()
                    moveTo(first.first * scaleX, (pageData.pageHeightPt - first.second) * scaleY)
                    stroke.points.drop(1).forEach { pt ->
                      lineTo(pt.first * scaleX, (pageData.pageHeightPt - pt.second) * scaleY)
                    }
                  }
                  drawPath(
                    path = path,
                    color = Color(stroke.colorInt),
                    style = Stroke(
                      width = stroke.strokeWidthPt * scaleX,
                      cap = StrokeCap.Round,
                      join = StrokeJoin.Round,
                    ),
                  )
                }

                if (activeDragPoints.size >= 2) {
                  val path = Path().apply {
                    val first = activeDragPoints.first()
                    moveTo(first.first * scaleX, (pageData.pageHeightPt - first.second) * scaleY)
                    activeDragPoints.drop(1).forEach { pt ->
                      lineTo(pt.first * scaleX, (pageData.pageHeightPt - pt.second) * scaleY)
                    }
                  }
                  drawPath(
                    path = path,
                    color = Color(state.activeInkColor),
                    style = Stroke(
                      width = 2.5f * scaleX,
                      cap = StrokeCap.Round,
                      join = StrokeJoin.Round,
                    ),
                  )
                }
              }

              // 3. Direct In-Place Inline Editable Text Boxes (Crisp opaque mask, zero ghosting, auto-zoom)
              val cleanSelectionColors = remember {
                val accent = Color(0xFF1565C0)
                TextSelectionColors(
                  handleColor = accent,
                  backgroundColor = accent.copy(alpha = 0.22f),
                )
              }
              val rightMarginPt = minOf(14f, pageData.pageWidthPt * 0.03f)
              val invZoom = 1f / zoomScale.coerceAtLeast(1f)
              val focusBorderDp = (1.1f * invZoom).dp
              val focusPadHDp = (2.2f * invZoom).dp
              val focusPadVDp = (1.6f * invZoom).dp
              val focusPadHPx = with(density) { focusPadHDp.roundToPx() }
              val focusPadVPx = with(density) { focusPadVDp.roundToPx() }
              val textMeasurer = rememberTextMeasurer()

              currentBlocks.forEach { block ->
                val leftPx = (block.pdfX * scaleX).roundToInt().coerceAtLeast(0)
                val topPx = ((pageData.pageHeightPt - (block.pdfY + block.pdfHeight)) * scaleY).roundToInt().coerceAtLeast(0)
                val baselineFromTopPx = (pageData.pageHeightPt - block.baselineY) * scaleY
                val maxRemainingWidthPt = (pageData.pageWidthPt - block.pdfX - rightMarginPt).coerceAtLeast(24f)
                val maxRemainingWidthPx = (maxRemainingWidthPt * scaleX).roundToInt().coerceAtLeast(24)
                val maxRemainingWidthDp = with(density) { (maxRemainingWidthPt * scaleX).toDp() }
                val rawWidthDp = with(density) { (block.pdfWidth * scaleX).coerceAtLeast(20f).toDp() }
                val clampedWidthDp = rawWidthDp.coerceAtMost(maxRemainingWidthDp)
                val heightDp = with(density) { (block.pdfHeight * scaleY).coerceAtLeast(10f).toDp() }

                val isFocusedInline = state.activeInlineBlockId == block.id
                val isInteractive = state.toolMode == EditorToolMode.EDIT_TEXT ||
                  state.toolMode == EditorToolMode.HIGHLIGHT

                val embeddedFontFamily = remember(block.embeddedFontPath) {
                  block.embeddedFontPath?.let { path ->
                    runCatching {
                      FontFamily(ComposeTypeface(AndroidTypeface.createFromFile(path)))
                    }.getOrNull()
                  }
                }
                val useEmbedded = block.fontOverride == EditorFontChoice.PRESERVE_ORIGINAL &&
                  embeddedFontFamily != null
                val displayFont = when {
                  useEmbedded -> embeddedFontFamily
                  block.fontOverride == EditorFontChoice.SERIF -> PdfSerifFontFamily
                  block.fontOverride == EditorFontChoice.MONO -> PdfMonoFontFamily
                  block.fontOverride == EditorFontChoice.SANS -> PdfSansFontFamily
                  block.isMonospace -> PdfMonoFontFamily
                  block.isSerif -> PdfSerifFontFamily
                  else -> PdfSansFontFamily
                }
                val effectiveWeight = if (useEmbedded) {
                  FontWeight.Normal
                } else {
                  FontWeight(block.fontWeight.coerceIn(100, 900))
                }
                val effectiveStyle = if (useEmbedded) {
                  FontStyle.Normal
                } else if (block.isItalic) {
                  FontStyle.Italic
                } else {
                  FontStyle.Normal
                }
                val effectiveSynthesis = when {
                  useEmbedded -> FontSynthesis.None
                  effectiveWeight >= FontWeight.SemiBold && effectiveStyle == FontStyle.Italic -> FontSynthesis.All
                  effectiveWeight >= FontWeight.SemiBold -> FontSynthesis.Weight
                  effectiveStyle == FontStyle.Italic -> FontSynthesis.Style
                  else -> FontSynthesis.None
                }
                val targetFontPt = block.customFontSizePt ?: block.fontSizePt
                val fontSp = with(density) { (targetFontPt * scaleY).toSp() }
                val textColor = Color(block.customColorInt ?: block.textColorInt)

                val resolvedStyle = TextStyle(
                  color = textColor,
                  fontFamily = displayFont,
                  fontWeight = effectiveWeight,
                  fontStyle = effectiveStyle,
                  fontSynthesis = effectiveSynthesis,
                  fontSize = fontSp,
                  lineHeight = fontSp * 1.18f,
                  platformStyle = PlatformTextStyle(includeFontPadding = false),
                )

                val showMask = isFocusedInline || block.isModified

                val handleBlockClick = {
                  when (state.toolMode) {
                    EditorToolMode.EDIT_TEXT -> {
                      commitActiveInlineIfAny()
                      activeDraftText = block.editedText
                      viewModel.startInlineEdit(block.id)
                      if (zoomScale < 1.8f) {
                        val target = 2.0f
                        val centerXPt = block.pdfX + block.pdfWidth / 2f
                        val centerYPt = block.pdfY + block.pdfHeight / 2f
                        val dxPx = (centerXPt - pageData.pageWidthPt / 2f) * scaleX
                        val dyPx = ((pageData.pageHeightPt - centerYPt) - pageData.pageHeightPt / 2f) * scaleY
                        zoomScale = target
                        panOffset = Offset(-dxPx * target, -dyPx * target)
                      }
                    }
                    EditorToolMode.HIGHLIGHT -> viewModel.highlightTextBlock(block)
                    else -> Unit
                  }
                }

                if (!showMask) {
                  Box(
                    modifier = Modifier
                      .offset { IntOffset(leftPx, topPx) }
                      .size(width = clampedWidthDp, height = heightDp)
                      .then(
                        if (state.showTextBounds && state.toolMode == EditorToolMode.EDIT_TEXT) {
                          Modifier.border(
                            width = (0.8f * invZoom).dp,
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                          )
                        } else Modifier
                      )
                      .then(
                        if (isInteractive) {
                          Modifier.clickable { handleBlockClick() }
                        } else Modifier
                      ),
                  )
                } else {
                  val previewText = if (isFocusedInline) activeDraftText else block.editedText
                  val measuredLayout = remember(
                    block.id,
                    previewText,
                    displayFont,
                    effectiveWeight,
                    effectiveStyle,
                    fontSp,
                    maxRemainingWidthPx,
                  ) {
                    runCatching {
                      textMeasurer.measure(
                        text = previewText.ifBlank { "H0" },
                        style = resolvedStyle,
                        constraints = Constraints(maxWidth = maxRemainingWidthPx),
                      )
                    }.getOrNull()
                  }
                  val measuredBaselinePx = measuredLayout?.firstBaseline ?: (targetFontPt * scaleY * 0.85f)
                  val exactTextTopPx = (baselineFromTopPx - measuredBaselinePx).roundToInt().coerceAtLeast(0)
                  val lineCount = measuredLayout?.lineCount ?: 1
                  val measuredTextWidthDp = with(density) {
                    ((measuredLayout?.size?.width ?: 0).toFloat()).toDp()
                  }
                  val maskWidthDp = maxOf(clampedWidthDp, measuredTextWidthDp + 2.dp).coerceAtMost(maxRemainingWidthDp)
                  val maskTopPx = minOf(topPx, exactTextTopPx)
                  val maskBottomPx = maxOf(
                    topPx + with(density) { heightDp.roundToPx() },
                    exactTextTopPx + (measuredLayout?.size?.height ?: 0),
                  )
                  val maskHeightDp = with(density) {
                    (maskBottomPx - maskTopPx).coerceAtLeast(10).toDp()
                  }

                  // 3a. Tight background erase mask locked over original glyph bounds + edited box
                  Box(
                    modifier = Modifier
                      .offset { IntOffset((leftPx - 1).coerceAtLeast(0), maskTopPx) }
                      .size(width = maskWidthDp, height = maskHeightDp)
                      .background(Color(block.backgroundColorInt))
                      .then(
                        if (isInteractive && !isFocusedInline) {
                          Modifier.clickable { handleBlockClick() }
                        } else Modifier
                      ),
                  )

                  // 3b. Baseline-aligned live Text / BasicTextField placed at exact PDF baseline
                  if (isFocusedInline) {
                    val requester = remember(block.id) { FocusRequester() }
                    LaunchedEffect(block.id) {
                      requester.requestFocus()
                    }
                    Box(
                      modifier = Modifier
                        .offset {
                          IntOffset(
                            (leftPx - focusPadHPx).coerceAtLeast(0),
                            (exactTextTopPx - focusPadVPx).coerceAtLeast(0),
                          )
                        }
                        .widthIn(min = clampedWidthDp, max = maxRemainingWidthDp)
                        .border(width = focusBorderDp, color = Color(0xFF1565C0))
                        .padding(horizontal = focusPadHDp, vertical = focusPadVDp),
                    ) {
                      CompositionLocalProvider(LocalTextSelectionColors provides cleanSelectionColors) {
                        BasicTextField(
                          value = activeDraftText,
                          onValueChange = { activeDraftText = it },
                          textStyle = resolvedStyle,
                          cursorBrush = SolidColor(Color(0xFF1565C0)),
                          singleLine = false,
                          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                          keyboardActions = KeyboardActions(onDone = { commitActiveInlineIfAny() }),
                          modifier = Modifier
                            .widthIn(min = clampedWidthDp, max = maxRemainingWidthDp)
                            .focusRequester(requester)
                            .testTag("inline_pdf_textfield"),
                        )
                      }
                    }
                  } else if (!block.isDeleted) {
                    Text(
                      text = block.editedText,
                      style = resolvedStyle,
                      modifier = Modifier
                        .offset { IntOffset(leftPx, exactTextTopPx) }
                        .widthIn(min = clampedWidthDp, max = maxRemainingWidthDp),
                    )
                  }
                }
              }

              // 4. Newly Added Text Preview Overlay (wrapped strictly inside page canvas)
              currentAdded.forEach { added ->
                val leftPx = (added.pdfX * scaleX).roundToInt().coerceAtLeast(0)
                val topPx = ((pageData.pageHeightPt - added.pdfY - added.fontSizePt) * scaleY).roundToInt().coerceAtLeast(0)
                val maxAddedWidthDp = with(density) {
                  ((pageData.pageWidthPt - added.pdfX - rightMarginPt).coerceAtLeast(24f) * scaleX).toDp()
                }
                val fontFamily = when (added.fontChoice) {
                  EditorFontChoice.SERIF -> PdfSerifFontFamily
                  EditorFontChoice.MONO -> PdfMonoFontFamily
                  else -> PdfSansFontFamily
                }
                val fontSp = with(density) { (added.fontSizePt * scaleY).toSp() }
                Text(
                  text = added.text,
                  style = TextStyle(
                    color = Color(added.colorInt),
                    fontFamily = fontFamily,
                    fontWeight = if (added.isBold) FontWeight.Bold else FontWeight.Normal,
                    fontSynthesis = if (added.isBold) FontSynthesis.Weight else FontSynthesis.None,
                    fontSize = fontSp,
                    lineHeight = fontSp * 1.25f,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                  ),
                  modifier = Modifier
                    .offset { IntOffset(leftPx, topPx) }
                    .widthIn(max = maxAddedWidthDp),
                )
              }
            }
          }
        }
      }
    }

    // Bottom Editor Controls: Tool Mode + Ink Colors + Page Switcher & Zoom
    Surface(
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          EditorToolMode.entries.forEach { mode ->
            val icon = when (mode) {
              EditorToolMode.EDIT_TEXT -> Icons.Filled.Edit
              EditorToolMode.ADD_TEXT -> Icons.Filled.TextFields
              EditorToolMode.HIGHLIGHT -> Icons.Filled.BorderColor
              EditorToolMode.INK -> Icons.Filled.Draw
            }
            FilterChip(
              selected = state.toolMode == mode,
              onClick = {
                commitActiveInlineIfAny()
                viewModel.setToolMode(mode)
              },
              leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
              label = { Text(mode.label) },
              modifier = Modifier.testTag("editor_mode_${mode.name.lowercase()}"),
            )
          }
        }

        if (state.toolMode == EditorToolMode.INK) {
          val inkSwatches = listOf(
            AndroidColor.rgb(200, 62, 43),
            AndroidColor.rgb(24, 26, 31),
            AndroidColor.rgb(36, 82, 122),
            AndroidColor.rgb(42, 123, 86),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text("Ink Color:", style = MaterialTheme.typography.labelSmall)
            inkSwatches.forEach { c ->
              Box(
                modifier = Modifier
                  .size(28.dp)
                  .clip(CircleShape)
                  .background(Color(c))
                  .border(
                    width = if (state.activeInkColor == c) 2.5.dp else 1.dp,
                    color = if (state.activeInkColor == c) MaterialTheme.colorScheme.onSurface else Color.Gray,
                    shape = CircleShape,
                  )
                  .clickable { viewModel.setInkColor(c) },
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val totalPages = pageData?.totalPages ?: 1
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = {
                commitActiveInlineIfAny()
                viewModel.goToPage(state.currentPageIndex - 1)
              },
              enabled = state.currentPageIndex > 0,
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous Page")
            }
            Text(
              text = "Page ${state.currentPageIndex + 1} / $totalPages",
              style = MaterialTheme.typography.labelMedium,
            )
            IconButton(
              onClick = {
                commitActiveInlineIfAny()
                viewModel.goToPage(state.currentPageIndex + 1)
              },
              enabled = state.currentPageIndex < totalPages - 1,
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Page")
            }
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = {
                val next = (zoomScale - 0.5f).coerceAtLeast(1f)
                zoomScale = next
                if (next <= 1.01f) panOffset = Offset.Zero
              },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom out")
            }
            TextButton(
              onClick = {
                zoomScale = 1f
                panOffset = Offset.Zero
              },
              modifier = Modifier.testTag("editor_zoom_reset"),
            ) {
              Text(
                text = "${(zoomScale * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
              )
            }
            IconButton(
              onClick = { zoomScale = (zoomScale + 0.5f).coerceAtMost(5f) },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom in")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AddTextAnnotationDialog(
  onDismiss: () -> Unit,
  onConfirm: (String, Float, Int, EditorFontChoice, Boolean) -> Unit,
) {
  var text by remember { mutableStateOf("") }
  var fontSize by remember { mutableFloatStateOf(12f) }
  var fontChoice by remember { mutableStateOf(EditorFontChoice.SANS) }
  var isBold by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Insert Text on Page") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = text,
          onValueChange = { text = it },
          label = { Text("Text to insert") },
          modifier = Modifier.fillMaxWidth(),
          maxLines = 4,
        )
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(EditorFontChoice.SANS, EditorFontChoice.SERIF, EditorFontChoice.MONO).forEach { c ->
            FilterChip(
              selected = fontChoice == c,
              onClick = { fontChoice = c },
              label = { Text(c.label) },
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Bold", style = MaterialTheme.typography.bodySmall)
          Switch(checked = isBold, onCheckedChange = { isBold = it })
        }
        Text("Font Size: ${fontSize.roundToInt()} pt", style = MaterialTheme.typography.labelSmall)
        Slider(
          value = fontSize,
          onValueChange = { fontSize = it },
          valueRange = 8f..32f,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(text, fontSize, AndroidColor.rgb(24, 26, 31), fontChoice, isBold) },
        enabled = text.isNotBlank(),
      ) {
        Text("Insert")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
