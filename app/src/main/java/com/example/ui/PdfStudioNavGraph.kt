package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ads.AdManager
import com.example.ads.AdMobBannerBar
import com.example.ads.findActivity
import com.example.ads.rememberPreloadedExitBanner
import com.example.data.local.WorkspaceRepository
import com.example.ui.components.ExitAppConfirmDialog
import com.example.ui.components.FullscreenZoomImageDialog
import com.example.ui.components.FullscreenZoomPdfDialog
import com.example.ui.screens.DirectEditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageToPdfScreen
import com.example.ui.screens.IntroGateScreen
import com.example.ui.screens.MergePdfScreen
import com.example.ui.screens.PdfToImageScreen
import com.example.ui.screens.RotatePdfScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplitPdfScreen
import com.example.ui.screens.ToolsHubScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.viewmodel.ConverterViewModel
import com.example.viewmodel.DirectEditorViewModel
import com.example.viewmodel.PdfToolsViewModel
import com.example.viewmodel.StudioViewModel
import java.io.File

object StudioRoutes {
  const val HOME = "home"
  const val TOOLS = "tools"
  const val EDITOR = "direct_editor"
  const val WORKSPACE = "workspace"
  const val SETTINGS = "settings"

  const val PDF_TO_IMAGE = "pdf_to_image"
  const val IMAGE_TO_PDF = "image_to_pdf"
  const val MERGE_PDF = "merge_pdf"
  const val SPLIT_PDF = "split_pdf"
  const val ROTATE_PDF = "rotate_pdf"
}

private data class TopLevelDestination(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val topDestinations = listOf(
  TopLevelDestination(StudioRoutes.HOME, "Studio", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
  TopLevelDestination(StudioRoutes.TOOLS, "Tools", Icons.Filled.Build, Icons.Outlined.Build, "nav_tools"),
  TopLevelDestination(StudioRoutes.EDITOR, "Editor", Icons.Filled.EditNote, Icons.Outlined.EditNote, "nav_editor"),
  TopLevelDestination(StudioRoutes.WORKSPACE, "Files", Icons.Filled.Folder, Icons.Outlined.Folder, "nav_files"),
)

@Composable
fun OfflinePdfStudioApp(
  studioViewModel: StudioViewModel = viewModel(),
  converterViewModel: ConverterViewModel = viewModel(),
  toolsViewModel: PdfToolsViewModel = viewModel(),
  editorViewModel: DirectEditorViewModel = viewModel(),
) {
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  val allDocuments by studioViewModel.allDocuments.collectAsStateWithLifecycle()
  val pdfDocuments by studioViewModel.pdfDocuments.collectAsStateWithLifecycle()
  val privacyAccepted by studioViewModel.privacyAccepted.collectAsStateWithLifecycle()
  var hasPassedIntro by remember { mutableStateOf(false) }

  // Only initialize AdMob after the user has explicitly accepted the Privacy Policy.
  // For returning users, this runs during the opening intro so ads are ready immediately on Home.
  LaunchedEffect(privacyAccepted) {
    if (privacyAccepted == true) {
      AdManager.initialize(context)
    }
  }

  if (!hasPassedIntro || privacyAccepted != true) {
    IntroGateScreen(
      privacyAccepted = privacyAccepted,
      onAcceptPrivacy = studioViewModel::acceptPrivacyPolicy,
      onEnterApp = { hasPassedIntro = true },
    )
    return
  }

  LaunchedEffect(Unit) {
    studioViewModel.messages.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  // Generic SAF CreateDocument exporter for any generated PDF or Image
  var pendingExportFile by remember { mutableStateOf<File?>(null) }
  val createDocLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("*/*"),
    onResult = { targetUri ->
      val src = pendingExportFile
      if (targetUri != null && src != null && src.exists()) {
        studioViewModel.exportDocument(src, targetUri)
      }
      pendingExportFile = null
    },
  )

  val requestExport: (File, String) -> Unit = { file, _ ->
    pendingExportFile = file
    createDocLauncher.launch(file.name)
  }

  val shareFile: (File, String) -> Unit = { file, mime ->
    if (file.exists()) {
      runCatching {
        val repo = WorkspaceRepository(context)
        val intent = repo.createShareIntent(file, mime)
        context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
      }.onFailure {
        scope.launch { snackbarHostState.showSnackbar("No app found to share ${file.name}.") }
      }
    } else {
      scope.launch { snackbarHostState.showSnackbar("File is no longer available on disk.") }
    }
  }

  val navigateTopLevel: (String) -> Unit = { route ->
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  val openFileInDirectEditor: (File) -> Unit = { file ->
    editorViewModel.openLocalPdfFile(file)
    navigateTopLevel(StudioRoutes.EDITOR)
  }

  var previewTarget by remember { mutableStateOf<Pair<File, String>?>(null) }
  var showExitConfirmDialog by remember { mutableStateOf(false) }
  val preloadedExitBanner = rememberPreloadedExitBanner()

  previewTarget?.let { (file, mime) ->
    if (mime == "application/pdf") {
      FullscreenZoomPdfDialog(
        pdfFile = file,
        onDismiss = { previewTarget = null },
      )
    } else {
      FullscreenZoomImageDialog(
        title = file.name,
        imageModel = file,
        onDismiss = { previewTarget = null },
      )
    }
  }

  BackHandler(
    enabled = currentDestination?.route == StudioRoutes.HOME &&
      previewTarget == null &&
      !showExitConfirmDialog,
  ) {
    showExitConfirmDialog = true
  }

  if (showExitConfirmDialog) {
    ExitAppConfirmDialog(
      onConfirmExit = {
        showExitConfirmDialog = false
        editorViewModel.closeDocument()
        context.findActivity()?.finishAffinity()
      },
      onDismiss = { showExitConfirmDialog = false },
      showAdBanner = true,
      preloadedBanner = preloadedExitBanner,
    )
  }

  val editorState by editorViewModel.uiState.collectAsStateWithLifecycle()
  val showPrimaryNav = currentDestination?.route in topDestinations.map { it.route }
  val showBannerAd = !(currentDestination?.route == StudioRoutes.EDITOR && editorState.sourceFile != null)

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavRail = maxWidth >= 600.dp

    Scaffold(
      snackbarHost = { SnackbarHost(snackbarHostState) },
      contentWindowInsets = WindowInsets.safeDrawing,
      bottomBar = {
        val hasBottomNav = showPrimaryNav && !useNavRail
        if (hasBottomNav || showBannerAd) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .then(if (!hasBottomNav) Modifier.navigationBarsPadding() else Modifier),
          ) {
            if (showBannerAd) {
              Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
              ) {
                AdMobBannerBar()
              }
            }
            if (hasBottomNav) {
              HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.outline)
              NavigationBar(
                windowInsets = WindowInsets.navigationBars,
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
              ) {
                topDestinations.forEach { dest ->
                  val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                  NavigationBarItem(
                    selected = selected,
                    onClick = { navigateTopLevel(dest.route) },
                    icon = {
                      Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = dest.label,
                      )
                    },
                    label = { Text(dest.label) },
                    modifier = Modifier.testTag(dest.testTag),
                  )
                }
              }
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (showPrimaryNav && useNavRail) {
          NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
            topDestinations.forEach { dest ->
              val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTopLevel(dest.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = dest.label,
                  )
                },
                label = { Text(dest.label) },
                modifier = Modifier.testTag(dest.testTag),
              )
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = StudioRoutes.HOME,
          modifier = Modifier.weight(1f),
        ) {
          composable(StudioRoutes.HOME) {
            HomeScreen(
              recentDocs = allDocuments,
              onOpenDirectEditor = { navigateTopLevel(StudioRoutes.EDITOR) },
              onOpenPdfToImage = { navController.navigate(StudioRoutes.PDF_TO_IMAGE) },
              onOpenImageToPdf = { navController.navigate(StudioRoutes.IMAGE_TO_PDF) },
              onOpenMerge = { navController.navigate(StudioRoutes.MERGE_PDF) },
              onOpenSplit = { navController.navigate(StudioRoutes.SPLIT_PDF) },
              onOpenRotate = { navController.navigate(StudioRoutes.ROTATE_PDF) },
              onOpenWorkspace = { navigateTopLevel(StudioRoutes.WORKSPACE) },
              onOpenSettings = { navController.navigate(StudioRoutes.SETTINGS) },
              onOpenFileInEditor = openFileInDirectEditor,
              onCreateSamplePdf = {
                studioViewModel.createSamplePdf { file ->
                  editorViewModel.openLocalPdfFile(file)
                  navigateTopLevel(StudioRoutes.EDITOR)
                }
              },
              onExportDoc = requestExport,
              onShareDoc = shareFile,
              onTogglePin = studioViewModel::togglePin,
              onDeleteDoc = studioViewModel::deleteDocument,
              onPreviewDoc = { file, mime -> previewTarget = file to mime },
            )
          }

          composable(StudioRoutes.TOOLS) {
            ToolsHubScreen(
              onOpenPdfToImage = { navController.navigate(StudioRoutes.PDF_TO_IMAGE) },
              onOpenImageToPdf = { navController.navigate(StudioRoutes.IMAGE_TO_PDF) },
              onOpenMerge = { navController.navigate(StudioRoutes.MERGE_PDF) },
              onOpenSplit = { navController.navigate(StudioRoutes.SPLIT_PDF) },
              onOpenRotate = { navController.navigate(StudioRoutes.ROTATE_PDF) },
              onOpenDirectEditor = { navigateTopLevel(StudioRoutes.EDITOR) },
              onOpenSettings = { navController.navigate(StudioRoutes.SETTINGS) },
            )
          }

          composable(StudioRoutes.EDITOR) {
            DirectEditorScreen(
              viewModel = editorViewModel,
              workspacePdfs = pdfDocuments,
              onExportFile = requestExport,
            )
          }

          composable(StudioRoutes.WORKSPACE) {
            WorkspaceScreen(
              documents = allDocuments,
              onOpenInEditor = openFileInDirectEditor,
              onExport = requestExport,
              onShare = shareFile,
              onTogglePin = studioViewModel::togglePin,
              onDelete = studioViewModel::deleteDocument,
              onCreateSamplePdf = {
                studioViewModel.createSamplePdf { file ->
                  editorViewModel.openLocalPdfFile(file)
                  navigateTopLevel(StudioRoutes.EDITOR)
                }
              },
              onPreview = { file, mime -> previewTarget = file to mime },
              onOpenSettings = { navController.navigate(StudioRoutes.SETTINGS) },
            )
          }

          composable(StudioRoutes.SETTINGS) {
            SettingsScreen(
              onNavigateBack = { navController.popBackStack() },
            )
          }

          composable(StudioRoutes.PDF_TO_IMAGE) {
            PdfToImageScreen(
              viewModel = converterViewModel,
              workspacePdfs = pdfDocuments,
              onExportFile = requestExport,
              onNavigateBack = { navController.popBackStack() },
            )
          }

          composable(StudioRoutes.IMAGE_TO_PDF) {
            ImageToPdfScreen(
              viewModel = converterViewModel,
              onExportFile = requestExport,
              onOpenInEditor = openFileInDirectEditor,
              onNavigateBack = { navController.popBackStack() },
            )
          }

          composable(StudioRoutes.MERGE_PDF) {
            MergePdfScreen(
              viewModel = toolsViewModel,
              workspacePdfs = pdfDocuments,
              onExportFile = requestExport,
              onOpenInEditor = openFileInDirectEditor,
              onNavigateBack = { navController.popBackStack() },
            )
          }

          composable(StudioRoutes.SPLIT_PDF) {
            SplitPdfScreen(
              viewModel = toolsViewModel,
              workspacePdfs = pdfDocuments,
              onExportFile = requestExport,
              onOpenInEditor = openFileInDirectEditor,
              onNavigateBack = { navController.popBackStack() },
            )
          }

          composable(StudioRoutes.ROTATE_PDF) {
            RotatePdfScreen(
              viewModel = toolsViewModel,
              workspacePdfs = pdfDocuments,
              onExportFile = requestExport,
              onOpenInEditor = openFileInDirectEditor,
              onNavigateBack = { navController.popBackStack() },
            )
          }
        }
      }
    }
  }
}
