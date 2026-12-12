package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size as CoilSize
import com.example.pdf.safeBitmapTargetLongSide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pinch-to-zoom, two-finger/zoomed-in pan, and double-tap zoom container.
 * When [singleFingerDrawActive] is true (e.g. Ink drawing mode), single-finger events
 * pass straight through to the drawing canvas while 2-finger pinch/pan still works.
 */
@Composable
fun ZoomableViewport(
  scale: Float,
  onScaleChange: (Float) -> Unit,
  offset: Offset,
  onOffsetChange: (Offset) -> Unit,
  modifier: Modifier = Modifier,
  minScale: Float = 1f,
  maxScale: Float = 5f,
  singleFingerDrawActive: Boolean = false,
  enableDoubleTap: Boolean = true,
  content: @Composable BoxScope.() -> Unit,
) {
  BoxWithConstraints(
    modifier = modifier.clipToBounds(),
    contentAlignment = Alignment.Center,
  ) {
    val density = LocalDensity.current
    val viewportW = with(density) { maxWidth.toPx() }
    val viewportH = with(density) { maxHeight.toPx() }

    fun clampOffset(raw: Offset, targetScale: Float): Offset {
      if (targetScale <= 1.01f) return Offset.Zero
      val maxX = (viewportW * (targetScale - 1f)) / 2f + viewportW * 0.25f
      val maxY = (viewportH * (targetScale - 1f)) / 2f + viewportH * 0.25f
      return Offset(
        x = raw.x.coerceIn(-maxX, maxX),
        y = raw.y.coerceIn(-maxY, maxY),
      )
    }

    val latestScale by rememberUpdatedState(scale)
    val latestOffset by rememberUpdatedState(offset)
    val latestOnScale by rememberUpdatedState(onScaleChange)
    val latestOnOffset by rememberUpdatedState(onOffsetChange)

    Box(
      modifier = Modifier
        .fillMaxSize()
        .then(
          if (enableDoubleTap && !singleFingerDrawActive) {
            Modifier.pointerInput(minScale, maxScale, viewportW, viewportH) {
              detectTapGestures(
                onDoubleTap = { tap ->
                  if (latestScale > 1.25f) {
                    latestOnScale(minScale)
                    latestOnOffset(Offset.Zero)
                  } else {
                    val target = 2.5f.coerceIn(minScale, maxScale)
                    val centerX = viewportW / 2f
                    val centerY = viewportH / 2f
                    val newOffset = Offset(
                      x = (centerX - tap.x) * (target - 1f),
                      y = (centerY - tap.y) * (target - 1f),
                    )
                    latestOnScale(target)
                    latestOnOffset(clampOffset(newOffset, target))
                  }
                }
              )
            }
          } else Modifier
        )
        .pointerInput(singleFingerDrawActive, minScale, maxScale, viewportW, viewportH) {
          awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var pastTouchSlop = false
            val touchSlop = viewConfiguration.touchSlop
            var accumulatedPan = Offset.Zero
            var accumulatedZoom = 1f

            var curScale = latestScale
            var curOffset = latestOffset

            do {
              val event = awaitPointerEvent()
              val canceled = event.changes.any { it.isConsumed }
              val pointerCount = event.changes.count { it.pressed }

              if (!canceled && (pointerCount >= 2 || (!singleFingerDrawActive && curScale > 1.02f))) {
                val zoomChange = event.calculateZoom()
                val panChange = event.calculatePan()

                if (!pastTouchSlop) {
                  accumulatedZoom *= zoomChange
                  accumulatedPan += panChange
                  val centroid = event.calculateCentroid(useCurrent = false)
                  val zoomMotion = abs(1f - accumulatedZoom) * (if (centroid != Offset.Unspecified) 80f else 1f)
                  val panMotion = accumulatedPan.getDistance()
                  if (pointerCount >= 2 || zoomMotion > touchSlop || panMotion > touchSlop) {
                    pastTouchSlop = true
                  }
                }

                if (pastTouchSlop) {
                  val nextScale = (curScale * zoomChange).coerceIn(minScale, maxScale)
                  val nextOffset = clampOffset(curOffset + panChange, nextScale)
                  curScale = nextScale
                  curOffset = nextOffset
                  latestOnScale(nextScale)
                  latestOnOffset(nextOffset)

                  if (pointerCount >= 2 || curScale > 1.02f) {
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                  }
                }
              }
            } while (event.changes.any { it.pressed })
          }
        }
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
          translationX = offset.x
          translationY = offset.y
        },
      contentAlignment = Alignment.Center,
      content = content,
    )
  }
}

@Composable
fun ZoomControlPill(
  scale: Float,
  onZoomOut: () -> Unit,
  onReset: () -> Unit,
  onZoomIn: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
    tonalElevation = 4.dp,
    shadowElevation = 4.dp,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 4.dp),
    ) {
      IconButton(
        onClick = onZoomOut,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("zoom_out_button"),
      ) {
        Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom out")
      }
      TextButton(
        onClick = onReset,
        modifier = Modifier.testTag("zoom_reset_button"),
      ) {
        Text(
          text = "${(scale * 100).roundToInt()}%",
          style = MaterialTheme.typography.labelMedium,
        )
      }
      IconButton(
        onClick = onZoomIn,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("zoom_in_button"),
      ) {
        Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom in")
      }
    }
  }
}

@Composable
fun FullscreenZoomImageDialog(
  title: String,
  imageModel: Any,
  rotationDegrees: Float = 0f,
  onDismiss: () -> Unit,
) {
  var scale by remember { mutableFloatStateOf(1f) }
  var offset by remember { mutableStateOf(Offset.Zero) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color(0xFF0E1014))
        .systemBarsPadding(),
    ) {
      val context = LocalContext.current
      ZoomableViewport(
        scale = scale,
        onScaleChange = { scale = it },
        offset = offset,
        onOffsetChange = { offset = it },
        modifier = Modifier.fillMaxSize(),
      ) {
        when (imageModel) {
          is Bitmap -> {
            Image(
              bitmap = imageModel.asImageBitmap(),
              contentDescription = title,
              contentScale = ContentScale.Fit,
              filterQuality = FilterQuality.High,
              modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .graphicsLayer { rotationZ = rotationDegrees },
            )
          }
          is File, is Uri -> {
            val highResReq = remember(imageModel) {
              ImageRequest.Builder(context)
                .data(imageModel)
                .size(CoilSize.ORIGINAL)
                .build()
            }
            AsyncImage(
              model = highResReq,
              contentDescription = title,
              contentScale = ContentScale.Fit,
              filterQuality = FilterQuality.High,
              modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .graphicsLayer { rotationZ = rotationDegrees },
            )
          }
        }
      }

      // Top Bar
      Surface(
        color = Color.Black.copy(alpha = 0.65f),
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.TopCenter),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleSmall,
              color = Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "Pinch or double-tap to zoom up to 500%",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.72f),
            )
          }
          IconButton(
            onClick = {
              scale = 1f
              offset = Offset.Zero
            },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Filled.RestartAlt, contentDescription = "Reset zoom", tint = Color.White)
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Filled.Close, contentDescription = "Close preview", tint = Color.White)
          }
        }
      }

      // Bottom Zoom Pill
      ZoomControlPill(
        scale = scale,
        onZoomOut = {
          val next = (scale - 0.5f).coerceAtLeast(1f)
          scale = next
          if (next <= 1.01f) offset = Offset.Zero
        },
        onReset = {
          scale = 1f
          offset = Offset.Zero
        },
        onZoomIn = {
          scale = (scale + 0.5f).coerceAtMost(5f)
        },
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(bottom = 20.dp),
      )
    }
  }
}

@Composable
fun FullscreenZoomPdfDialog(
  pdfFile: File,
  initialPageIndex: Int = 0,
  rotationOverrideForPage: ((Int) -> Float)? = null,
  onDismiss: () -> Unit,
) {
  var currentPage by remember(pdfFile, initialPageIndex) { mutableIntStateOf(initialPageIndex) }
  var totalPages by remember(pdfFile) { mutableIntStateOf(1) }
  var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
  var renderedWidthPx by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(true) }
  var scale by remember { mutableFloatStateOf(1f) }
  var offset by remember { mutableStateOf(Offset.Zero) }

  var previewError by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(pdfFile, currentPage) {
    isLoading = true
    previewError = null
    scale = 1f
    offset = Offset.Zero
    renderedWidthPx = 0
    val result = withContext(Dispatchers.IO) {
      renderPdfPageAtResolution(pdfFile, currentPage, desiredLongSidePx = safeBitmapTargetLongSide(2200))
    }
    if (result != null) {
      totalPages = result.first
      renderedBitmap = result.second
      renderedWidthPx = max(result.second.width, result.second.height)
    } else {
      previewError = "Unable to render this PDF page. The file may be encrypted or corrupted."
    }
    isLoading = false
  }

  // Auto-upgrade to ultra-HD render when zooming in, bounded by device memory cap
  LaunchedEffect(pdfFile, currentPage, scale > 1.35f) {
    val hdTarget = safeBitmapTargetLongSide(3600)
    if (scale > 1.35f && renderedWidthPx in 1 until (hdTarget - 200)) {
      val hd = withContext(Dispatchers.IO) {
        renderPdfPageAtResolution(pdfFile, currentPage, desiredLongSidePx = hdTarget)
      }
      if (hd != null) {
        renderedBitmap = hd.second
        renderedWidthPx = max(hd.second.width, hd.second.height)
      }
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color(0xFF0E1014))
        .systemBarsPadding(),
    ) {
      if (isLoading && renderedBitmap == null) {
        CircularProgressIndicator(
          modifier = Modifier.align(Alignment.Center),
          color = Color.White,
        )
      } else if (previewError != null && renderedBitmap == null) {
        Text(
          text = previewError.orEmpty(),
          color = Color.White,
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier
            .align(Alignment.Center)
            .padding(24.dp),
        )
      } else {
        renderedBitmap?.let { bmp ->
          val rot = rotationOverrideForPage?.invoke(currentPage) ?: 0f
          ZoomableViewport(
            scale = scale,
            onScaleChange = { scale = it },
            offset = offset,
            onOffsetChange = { offset = it },
            modifier = Modifier.fillMaxSize(),
          ) {
            Image(
              bitmap = bmp.asImageBitmap(),
              contentDescription = "${pdfFile.name} Page ${currentPage + 1}",
              contentScale = ContentScale.Fit,
              filterQuality = FilterQuality.High,
              modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .graphicsLayer { rotationZ = rot },
            )
          }
        }
      }

      // Top Bar
      Surface(
        color = Color.Black.copy(alpha = 0.68f),
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.TopCenter),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = pdfFile.name,
              style = MaterialTheme.typography.titleSmall,
              color = Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "Page ${currentPage + 1} of $totalPages • Pinch or double-tap to zoom",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.72f),
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
          }
        }
      }

      // Bottom Page + Zoom Controls
      Row(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (totalPages > 1) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            tonalElevation = 4.dp,
            shadowElevation = 4.dp,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = { if (currentPage > 0) currentPage-- },
                enabled = currentPage > 0,
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous page")
              }
              Text(
                text = "${currentPage + 1}/$totalPages",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 4.dp),
              )
              IconButton(
                onClick = { if (currentPage < totalPages - 1) currentPage++ },
                enabled = currentPage < totalPages - 1,
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next page")
              }
            }
          }
        }

        ZoomControlPill(
          scale = scale,
          onZoomOut = {
            val next = (scale - 0.5f).coerceAtLeast(1f)
            scale = next
            if (next <= 1.01f) offset = Offset.Zero
          },
          onReset = {
            scale = 1f
            offset = Offset.Zero
          },
          onZoomIn = {
            scale = (scale + 0.5f).coerceAtMost(5f)
          },
        )
      }
    }
  }
}

private fun renderPdfPageAtResolution(
  pdfFile: File,
  pageIndex: Int,
  desiredLongSidePx: Int,
): Pair<Int, Bitmap>? {
  return runCatching {
    ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
      PdfRenderer(pfd).use { renderer ->
        val count = renderer.pageCount
        if (count <= 0) return null
        val safeIdx = pageIndex.coerceIn(0, count - 1)
        val cappedTarget = safeBitmapTargetLongSide(desiredLongSidePx)
        val bmp = renderer.openPage(safeIdx).use { page ->
          val pw = page.width.coerceAtLeast(1)
          val ph = page.height.coerceAtLeast(1)
          val longSide = max(pw, ph)
          val factor = cappedTarget.toFloat() / longSide.toFloat()
          val w = (pw * factor).toInt().coerceIn(200, cappedTarget)
          val h = (ph * factor).toInt().coerceIn(200, cappedTarget)
          val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
          AndroidCanvas(bitmap).drawColor(AndroidColor.WHITE)
          page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          bitmap
        }
        count to bmp
      }
    }
  }.getOrNull()
}
