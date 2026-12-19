package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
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
  private val isNetworkCallbackRegistered = AtomicBoolean(false)

  private val _isSdkReady = MutableStateFlow(false)
  val isSdkReady: StateFlow<Boolean> = _isSdkReady.asStateFlow()

  private val _networkRetryTick = MutableStateFlow(0)
  val networkRetryTick: StateFlow<Int> = _networkRetryTick.asStateFlow()

  private val _lastBannerError = MutableStateFlow<String?>(null)
  val lastBannerError: StateFlow<String?> = _lastBannerError.asStateFlow()

  @Volatile
  private var isLoadingInterstitial = false

  @Volatile
  private var interstitialAd: InterstitialAd? = null

  @Volatile
  private var interstitialRetryCount = 0

  @Volatile
  private var lastShownElapsedMs = 0L

  fun initialize(context: Context) {
    val appContext = context.applicationContext
    registerNetworkListener(appContext)
    if (!isInitialized.compareAndSet(false, true)) {
      if (_isSdkReady.value && interstitialAd == null && !isLoadingInterstitial) {
        mainHandler.post { preloadInterstitial(appContext) }
      }
      return
    }
    scope.launch {
      runCatching {
        MobileAds.initialize(appContext) { status ->
          val adapterSummary = status.adapterStatusMap.entries.joinToString { (name, info) ->
            "$name=${info.initializationState}"
          }
          Log.d(TAG, "Google Mobile Ads SDK initialized. Adapters: $adapterSummary")
          mainHandler.post {
            _isSdkReady.value = true
            preloadInterstitial(appContext)
          }
        }
      }.onFailure { err ->
        Log.e(TAG, "Google Mobile Ads SDK initialization failed: ${err.message}", err)
        isInitialized.set(false)
      }
    }
  }

  private fun registerNetworkListener(appContext: Context) {
    if (!isNetworkCallbackRegistered.compareAndSet(false, true)) return
    runCatching {
      val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return
      cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          Log.d(TAG, "Network became available; triggering ad recovery.")
          _networkRetryTick.value = _networkRetryTick.value + 1
          mainHandler.post {
            if (!isInitialized.get()) {
              initialize(appContext)
            } else if (_isSdkReady.value && interstitialAd == null) {
              interstitialRetryCount = 0
              preloadInterstitial(appContext)
            }
          }
        }
      })
    }.onFailure { err ->
      Log.w(TAG, "Network listener registration skipped: ${err.message}")
      isNetworkCallbackRegistered.set(false)
    }
  }

  fun isOnline(context: Context): Boolean {
    return runCatching {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return@runCatching true
      val network = cm.activeNetwork ?: return@runCatching false
      val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(true)
  }

  fun formatAdError(error: LoadAdError): String {
    val label = when (error.code) {
      AdRequest.ERROR_CODE_INTERNAL_ERROR -> "INTERNAL_ERROR"
      AdRequest.ERROR_CODE_INVALID_REQUEST -> "INVALID_REQUEST"
      AdRequest.ERROR_CODE_NETWORK_ERROR -> "NETWORK_ERROR"
      AdRequest.ERROR_CODE_NO_FILL -> "NO_FILL"
      else -> "CODE_${error.code}"
    }
    return "$label (${error.code}): ${error.message}"
  }

  fun recordBannerError(message: String?) {
    _lastBannerError.value = message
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
                Log.w(TAG, "Interstitial failed to load: ${formatAdError(error)}")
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
  IDLE,
  LOADING,
  LOADED,
  FAILED,
}

private fun exactAdLayoutParams(
  context: Context,
  adSize: AdSize,
): FrameLayout.LayoutParams {
  val widthPx = runCatching { adSize.getWidthInPixels(context) }.getOrDefault(-1)
  val heightPx = runCatching { adSize.getHeightInPixels(context) }.getOrDefault(-1)
  val safeW = if (widthPx > 0) widthPx else ViewGroup.LayoutParams.MATCH_PARENT
  val safeH = if (heightPx > 0) heightPx else ViewGroup.LayoutParams.WRAP_CONTENT
  return FrameLayout.LayoutParams(safeW, safeH, Gravity.CENTER)
}

/**
 * Holds a preloaded AdView for the Exit confirmation dialog so the banner appears
 * immediately when the user opens the Exit (Yes / No) dialog instead of waiting on network.
 */
class PreloadedBannerState(
  val adView: AdView?,
  val adSize: AdSize,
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
  val networkRetryTick by AdManager.networkRetryTick.collectAsStateWithLifecycle()
  var loadState by remember { mutableStateOf(BannerLoadState.IDLE) }
  var retryAttempt by remember { mutableIntStateOf(0) }
  val isRequestInFlight = remember { AtomicBoolean(false) }

  LaunchedEffect(Unit) {
    AdManager.initialize(hostContext)
  }

  val adSize = remember { AdSize.BANNER }

  val adView = remember(hostContext) {
    runCatching {
      AdView(hostContext).apply {
        adUnitId = AdManager.BANNER_AD_UNIT_ID
        setAdSize(adSize)
        layoutParams = exactAdLayoutParams(hostContext, adSize)
        adListener = object : AdListener() {
          override fun onAdLoaded() {
            Log.d("AdManager", "Exit dialog banner ad loaded.")
            isRequestInFlight.set(false)
            AdManager.recordBannerError(null)
            loadState = BannerLoadState.LOADED
          }

          override fun onAdImpression() {
            Log.d("AdManager", "Exit dialog banner impression recorded.")
          }

          override fun onAdFailedToLoad(error: LoadAdError) {
            val formatted = AdManager.formatAdError(error)
            Log.w("AdManager", "Exit dialog banner failed: $formatted")
            isRequestInFlight.set(false)
            AdManager.recordBannerError(formatted)
            loadState = BannerLoadState.FAILED
          }
        }
      }
    }.getOrNull()
  }

  // Reset retries and re-attempt immediately when network connectivity recovers
  LaunchedEffect(networkRetryTick) {
    if (networkRetryTick > 0 && loadState == BannerLoadState.FAILED && !isRequestInFlight.get()) {
      retryAttempt = 0
      loadState = BannerLoadState.IDLE
    }
  }

  LaunchedEffect(adView, sdkReady, retryAttempt, networkRetryTick) {
    val view = adView ?: return@LaunchedEffect
    if (!sdkReady) return@LaunchedEffect
    if (loadState == BannerLoadState.LOADED) return@LaunchedEffect
    if (isRequestInFlight.get()) return@LaunchedEffect
    if (retryAttempt > 0) {
      delay(retryAttempt * 6_000L)
    }
    if (loadState == BannerLoadState.LOADED || !isRequestInFlight.compareAndSet(false, true)) {
      return@LaunchedEffect
    }
    loadState = BannerLoadState.LOADING
    runCatching {
      view.loadAd(AdRequest.Builder().build())
    }.onFailure { err ->
      Log.w("AdManager", "Exit dialog banner loadAd threw: ${err.message}")
      isRequestInFlight.set(false)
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
      isRequestInFlight.set(false)
      runCatching {
        (adView?.parent as? ViewGroup)?.removeView(adView)
        adView?.destroy()
      }
    }
  }

  return remember(adView) {
    PreloadedBannerState(
      adView = adView,
      adSize = adSize,
      bannerHeightDp = adSize.height.coerceAtLeast(50),
      isLoadedProvider = { loadState == BannerLoadState.LOADED },
      reloadAction = {
        val view = adView ?: return@PreloadedBannerState
        // Guard against firing a duplicate overlapping request while one is already in flight
        if (AdManager.isSdkReady.value &&
          loadState != BannerLoadState.LOADED &&
          isRequestInFlight.compareAndSet(false, true)
        ) {
          loadState = BannerLoadState.LOADING
          runCatching {
            view.loadAd(AdRequest.Builder().build())
          }.onFailure {
            isRequestInFlight.set(false)
            loadState = BannerLoadState.FAILED
          }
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
  val lifecycleOwner = LocalLifecycleOwner.current

  LaunchedEffect(view) {
    bannerState.ensureLoaded()
  }

  DisposableEffect(lifecycleOwner, view) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> runCatching { view.resume() }
        Lifecycle.Event.ON_PAUSE -> runCatching { view.pause() }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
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
          addView(view, exactAdLayoutParams(ctx, bannerState.adSize))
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
  val networkRetryTick by AdManager.networkRetryTick.collectAsStateWithLifecycle()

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
    val rawWidth = if (maxWidth.value.isFinite() && maxWidth.value > 0f) {
      maxWidth.value.toInt()
    } else {
      360
    }
    val adWidthDp = rawWidth.coerceIn(320, 728)
    var loadState by remember(adWidthDp) { mutableStateOf(BannerLoadState.IDLE) }
    var retryAttempt by remember(adWidthDp) { mutableIntStateOf(0) }
    val isRequestInFlight = remember(adWidthDp) { AtomicBoolean(false) }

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
          layoutParams = exactAdLayoutParams(hostContext, adSize)
          adListener = object : AdListener() {
            override fun onAdLoaded() {
              Log.d("AdManager", "Banner ad loaded (width=${adWidthDp}dp).")
              isRequestInFlight.set(false)
              AdManager.recordBannerError(null)
              loadState = BannerLoadState.LOADED
            }

            override fun onAdImpression() {
              Log.d("AdManager", "Banner ad impression recorded.")
            }

            override fun onAdFailedToLoad(error: LoadAdError) {
              val formatted = AdManager.formatAdError(error)
              Log.w("AdManager", "Banner ad failed to load: $formatted")
              isRequestInFlight.set(false)
              AdManager.recordBannerError(formatted)
              loadState = BannerLoadState.FAILED
            }
          }
        }
      }.getOrNull()
    }

    // Automatically recover and re-request when internet connection comes back
    LaunchedEffect(networkRetryTick) {
      if (networkRetryTick > 0 && loadState == BannerLoadState.FAILED && !isRequestInFlight.get()) {
        retryAttempt = 0
        loadState = BannerLoadState.IDLE
      }
    }

    LaunchedEffect(adView, sdkReady, retryAttempt, networkRetryTick) {
      val view = adView ?: return@LaunchedEffect
      if (!sdkReady) return@LaunchedEffect
      if (loadState == BannerLoadState.LOADED) return@LaunchedEffect
      if (isRequestInFlight.get()) return@LaunchedEffect
      if (retryAttempt > 0) {
        delay(retryAttempt * 6_000L)
      }
      if (loadState == BannerLoadState.LOADED || !isRequestInFlight.compareAndSet(false, true)) {
        return@LaunchedEffect
      }
      loadState = BannerLoadState.LOADING
      runCatching {
        view.loadAd(AdRequest.Builder().build())
      }.onFailure { err ->
        Log.w("AdManager", "Banner loadAd exception: ${err.message}")
        isRequestInFlight.set(false)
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
          isRequestInFlight.set(false)
          lifecycleOwner.lifecycle.removeObserver(observer)
          runCatching {
            (adView.parent as? ViewGroup)?.removeView(adView)
            adView.destroy()
          }
        }
      }

      // Keep AndroidView mounted with non-zero height while loading or retrying so AdMob's WebView
      // always measures properly, and auto-expands again when network recovery resets loadState.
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
                addView(adView, exactAdLayoutParams(ctx, adSize))
                runCatching { adView.resume() }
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
