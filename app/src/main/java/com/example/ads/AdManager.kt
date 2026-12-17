package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

object AdManager {
  private const val TAG = "AdManager"

  const val APP_ID = "ca-app-pub-6058390172308737~2245038199"
  const val BANNER_AD_UNIT_ID = "ca-app-pub-6058390172308737/1788550651"
  const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-6058390172308737/6257957907"

  private const val MIN_INTERSTITIAL_INTERVAL_MS = 45_000L
  private const val MAX_INTERSTITIAL_RETRIES = 3

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val mainHandler = Handler(Looper.getMainLooper())
  private val isInitialized = AtomicBoolean(false)

  private val _isSdkReady = MutableStateFlow(false)
  val isSdkReady: StateFlow<Boolean> = _isSdkReady.asStateFlow()

  @Volatile
  private var isLoadingInterstitial = false

  @Volatile
  private var interstitialAd: InterstitialAd? = null

  @Volatile
  private var interstitialRetryCount = 0

  @Volatile
  private var lastShownElapsedMs = 0L

  fun initialize(context: Context) {
    if (!isInitialized.compareAndSet(false, true)) return
    val appContext = context.applicationContext
    scope.launch {
      runCatching {
        MobileAds.initialize(appContext) {
          Log.d(TAG, "Google Mobile Ads SDK initialized successfully.")
          _isSdkReady.value = true
          mainHandler.post { preloadInterstitial(appContext) }
        }
      }.onFailure { err ->
        Log.e(TAG, "Google Mobile Ads SDK initialization failed: ${err.message}", err)
        isInitialized.set(false)
      }
    }
  }

  fun preloadInterstitial(context: Context) {
    if (!_isSdkReady.value || isLoadingInterstitial || interstitialAd != null) return
    val appContext = context.applicationContext
    val loadAction = {
      if (!isLoadingInterstitial && interstitialAd == null) {
        isLoadingInterstitial = true
        runCatching {
          val request = AdRequest.Builder().build()
          InterstitialAd.load(
            appContext,
            INTERSTITIAL_AD_UNIT_ID,
            request,
            object : InterstitialAdLoadCallback() {
              override fun onAdLoaded(ad: InterstitialAd) {
                Log.d(TAG, "Interstitial ad loaded.")
                interstitialAd = ad
                isLoadingInterstitial = false
                interstitialRetryCount = 0
              }

              override fun onAdFailedToLoad(error: LoadAdError) {
                Log.w(TAG, "Interstitial failed to load (code=${error.code}): ${error.message}")
                interstitialAd = null
                isLoadingInterstitial = false
                if (interstitialRetryCount < MAX_INTERSTITIAL_RETRIES) {
                  interstitialRetryCount += 1
                  val delayMs = interstitialRetryCount * 10_000L
                  mainHandler.postDelayed({ preloadInterstitial(appContext) }, delayMs)
                }
              }
            },
          )
        }.onFailure { err ->
          Log.w(TAG, "Interstitial request error: ${err.message}")
          interstitialAd = null
          isLoadingInterstitial = false
        }
      }
    }
    if (Looper.myLooper() == Looper.getMainLooper()) {
      loadAction()
    } else {
      mainHandler.post(loadAction)
    }
  }

  fun showInterstitialIfReady(
    activity: Activity?,
    onCompleted: () -> Unit = {},
  ) {
    if (activity == null || activity.isFinishing || activity.isDestroyed) {
      onCompleted()
      return
    }
    val ad = interstitialAd
    val now = SystemClock.elapsedRealtime()
    val withinCooldown = lastShownElapsedMs > 0L && (now - lastShownElapsedMs) < MIN_INTERSTITIAL_INTERVAL_MS

    if (ad == null || withinCooldown) {
      if (ad == null && _isSdkReady.value) {
        interstitialRetryCount = 0
        preloadInterstitial(activity)
      }
      onCompleted()
      return
    }

    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
      override fun onAdShowedFullScreenContent() {
        lastShownElapsedMs = SystemClock.elapsedRealtime()
      }

      override fun onAdDismissedFullScreenContent() {
        interstitialAd = null
        lastShownElapsedMs = SystemClock.elapsedRealtime()
        interstitialRetryCount = 0
        preloadInterstitial(activity)
        onCompleted()
      }

      override fun onAdFailedToShowFullScreenContent(adError: AdError) {
        Log.w(TAG, "Interstitial failed to show (code=${adError.code}): ${adError.message}")
        interstitialAd = null
        interstitialRetryCount = 0
        preloadInterstitial(activity)
        onCompleted()
      }
    }

    runCatching {
      ad.show(activity)
    }.onFailure { err ->
      Log.w(TAG, "Interstitial show threw: ${err.message}")
      interstitialAd = null
      preloadInterstitial(activity)
      onCompleted()
    }
  }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

private enum class BannerLoadState {
  LOADING,
  LOADED,
  FAILED,
}

/**
 * Holds a preloaded AdView for the Exit confirmation dialog so the banner appears
 * immediately when the user opens the Exit (Yes / No) dialog instead of waiting on network.
 */
class PreloadedBannerState(
  val adView: AdView?,
  val bannerHeightDp: Int,
  private val isLoadedProvider: () -> Boolean,
  private val reloadAction: () -> Unit,
) {
  val isLoaded: Boolean get() = isLoadedProvider()
  fun ensureLoaded() = reloadAction()
}

@Composable
fun rememberPreloadedExitBanner(): PreloadedBannerState {
  val context = LocalContext.current
  val hostContext = remember(context) { context.findActivity() ?: context }
  val sdkReady by AdManager.isSdkReady.collectAsStateWithLifecycle()
  var loadState by remember { mutableStateOf(BannerLoadState.LOADING) }
  var retryAttempt by remember { mutableIntStateOf(0) }

  LaunchedEffect(Unit) {
    AdManager.initialize(hostContext)
  }

  val adView = remember(hostContext) {
    runCatching {
      AdView(hostContext).apply {
        adUnitId = AdManager.BANNER_AD_UNIT_ID
        setAdSize(AdSize.BANNER)
        layoutParams = FrameLayout.LayoutParams(
          ViewGroup.LayoutParams.WRAP_CONTENT,
          ViewGroup.LayoutParams.WRAP_CONTENT,
          Gravity.CENTER,
        )
        adListener = object : AdListener() {
          override fun onAdLoaded() {
            Log.d("AdManager", "Exit dialog banner ad loaded.")
            loadState = BannerLoadState.LOADED
          }

          override fun onAdFailedToLoad(error: LoadAdError) {
            Log.w("AdManager", "Exit dialog banner failed (code=${error.code}): ${error.message}")
            loadState = BannerLoadState.FAILED
          }
        }
      }
    }.getOrNull()
  }

  LaunchedEffect(adView, sdkReady, retryAttempt) {
    val view = adView ?: return@LaunchedEffect
    if (!sdkReady) return@LaunchedEffect
    if (loadState == BannerLoadState.LOADED) return@LaunchedEffect
    if (retryAttempt > 0) {
      delay(retryAttempt * 6_000L)
    }
    loadState = BannerLoadState.LOADING
    runCatching {
      view.loadAd(AdRequest.Builder().build())
    }.onFailure {
      loadState = BannerLoadState.FAILED
    }
  }

  LaunchedEffect(loadState) {
    if (loadState == BannerLoadState.FAILED && retryAttempt < 3) {
      retryAttempt += 1
    }
  }

  DisposableEffect(adView) {
    onDispose {
      runCatching {
        (adView?.parent as? ViewGroup)?.removeView(adView)
        adView?.destroy()
      }
    }
  }

  return remember(adView) {
    PreloadedBannerState(
      adView = adView,
      bannerHeightDp = AdSize.BANNER.height.coerceAtLeast(50),
      isLoadedProvider = { loadState == BannerLoadState.LOADED },
      reloadAction = {
        val view = adView ?: return@PreloadedBannerState
        if (AdManager.isSdkReady.value && loadState != BannerLoadState.LOADED) {
          loadState = BannerLoadState.LOADING
          runCatching { view.loadAd(AdRequest.Builder().build()) }
        }
      },
    )
  }
}

@Composable
fun PreloadedExitBannerSlot(
  bannerState: PreloadedBannerState,
  modifier: Modifier = Modifier,
) {
  val view = bannerState.adView ?: return

  LaunchedEffect(view) {
    bannerState.ensureLoaded()
  }

  Box(
    modifier = modifier
      .fillMaxWidth()
      .height((bannerState.bannerHeightDp + 4).dp)
      .testTag("exit_dialog_admob_banner"),
    contentAlignment = Alignment.Center,
  ) {
    AndroidView(
      factory = { ctx ->
        (view.parent as? ViewGroup)?.removeView(view)
        FrameLayout(ctx).apply {
          layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
          )
          addView(
            view,
            FrameLayout.LayoutParams(
              ViewGroup.LayoutParams.WRAP_CONTENT,
              ViewGroup.LayoutParams.WRAP_CONTENT,
              Gravity.CENTER,
            ),
          )
          runCatching { view.resume() }
        }
      },
      onRelease = { container ->
        runCatching {
          view.pause()
          container.removeAllViews()
          (view.parent as? ViewGroup)?.removeView(view)
        }
      },
      modifier = Modifier
        .fillMaxWidth()
        .wrapContentHeight(),
    )
  }
}

@Composable
fun AdMobBannerBar(
  modifier: Modifier = Modifier,
  showTopDivider: Boolean = true,
  collapseOnFailure: Boolean = true,
) {
  val context = LocalContext.current
  val hostContext = remember(context) { context.findActivity() ?: context }
  val lifecycleOwner = LocalLifecycleOwner.current
  val sdkReady by AdManager.isSdkReady.collectAsStateWithLifecycle()

  LaunchedEffect(Unit) {
    AdManager.initialize(hostContext)
  }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxWidth()
      .wrapContentHeight()
      .testTag("admob_banner_container"),
    contentAlignment = Alignment.Center,
  ) {
    val adWidthDp = maxWidth.value.toInt().coerceIn(280, 728)
    var loadState by remember(adWidthDp) { mutableStateOf(BannerLoadState.LOADING) }
    var retryAttempt by remember(adWidthDp) { mutableIntStateOf(0) }

    val adSize = remember(hostContext, adWidthDp) {
      runCatching {
        AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(hostContext, adWidthDp)
      }.getOrDefault(AdSize.BANNER)
    }
    val bannerHeightDp = remember(adSize) { adSize.height.coerceAtLeast(50).dp }

    val adView = remember(hostContext, adWidthDp) {
      runCatching {
        AdView(hostContext).apply {
          adUnitId = AdManager.BANNER_AD_UNIT_ID
          setAdSize(adSize)
          layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
          )
          adListener = object : AdListener() {
            override fun onAdLoaded() {
              Log.d("AdManager", "Banner ad loaded (width=${adWidthDp}dp).")
              loadState = BannerLoadState.LOADED
            }

            override fun onAdFailedToLoad(error: LoadAdError) {
              Log.w("AdManager", "Banner ad failed to load (code=${error.code}): ${error.message}")
              loadState = BannerLoadState.FAILED
            }
          }
        }
      }.getOrNull()
    }

    LaunchedEffect(adView, sdkReady, retryAttempt) {
      val view = adView ?: return@LaunchedEffect
      if (!sdkReady) return@LaunchedEffect
      if (loadState == BannerLoadState.LOADED) return@LaunchedEffect
      if (retryAttempt > 0) {
        delay(retryAttempt * 6_000L)
      }
      loadState = BannerLoadState.LOADING
      runCatching {
        view.loadAd(AdRequest.Builder().build())
      }.onFailure { err ->
        Log.w("AdManager", "Banner loadAd exception: ${err.message}")
        loadState = BannerLoadState.FAILED
      }
    }

    LaunchedEffect(loadState) {
      if (loadState == BannerLoadState.FAILED && retryAttempt < 3) {
        retryAttempt += 1
      }
    }

    if (adView != null) {
      DisposableEffect(lifecycleOwner, adView) {
        val observer = LifecycleEventObserver { _, event ->
          when (event) {
            Lifecycle.Event.ON_RESUME -> runCatching { adView.resume() }
            Lifecycle.Event.ON_PAUSE -> runCatching { adView.pause() }
            else -> Unit
          }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
          lifecycleOwner.lifecycle.removeObserver(observer)
          runCatching {
            (adView.parent as? ViewGroup)?.removeView(adView)
            adView.destroy()
          }
        }
      }

      // Always keep AndroidView mounted in the hierarchy so AdMob's WebView can measure & render.
      val containerHeight = if (collapseOnFailure && loadState == BannerLoadState.FAILED && retryAttempt >= 3) {
        0.dp
      } else {
        bannerHeightDp
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.surface),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        if (showTopDivider && loadState == BannerLoadState.LOADED) {
          HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outline)
        }
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(containerHeight),
          contentAlignment = Alignment.Center,
        ) {
          AndroidView(
            factory = { ctx ->
              (adView.parent as? ViewGroup)?.removeView(adView)
              FrameLayout(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                  ViewGroup.LayoutParams.MATCH_PARENT,
                  ViewGroup.LayoutParams.WRAP_CONTENT,
                )
                addView(
                  adView,
                  FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER,
                  ),
                )
              }
            },
            onRelease = { container ->
              runCatching {
                container.removeAllViews()
                (adView.parent as? ViewGroup)?.removeView(adView)
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .wrapContentHeight(),
          )
        }
      }
    }
  }
}
