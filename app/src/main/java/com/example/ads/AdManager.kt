package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

object AdManager {
  const val BANNER_AD_UNIT_ID = "ca-app-pub-6058390172308737/1788550651"
  const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-6058390172308737/6257957907"

  private const val MIN_INTERSTITIAL_INTERVAL_MS = 45_000L

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val mainHandler = Handler(Looper.getMainLooper())
  private val isInitialized = AtomicBoolean(false)

  @Volatile
  private var isSdkReady = false

  @Volatile
  private var isLoadingInterstitial = false

  @Volatile
  private var interstitialAd: InterstitialAd? = null

  @Volatile
  private var lastShownElapsedMs = 0L

  fun initialize(context: Context) {
    if (!isInitialized.compareAndSet(false, true)) return
    val appContext = context.applicationContext
    scope.launch {
      runCatching {
        MobileAds.initialize(appContext) {
          isSdkReady = true
          mainHandler.post { preloadInterstitial(appContext) }
        }
      }.onFailure {
        isInitialized.set(false)
      }
    }
  }

  fun preloadInterstitial(context: Context) {
    if (!isSdkReady || isLoadingInterstitial || interstitialAd != null) return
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
                interstitialAd = ad
                isLoadingInterstitial = false
              }

              override fun onAdFailedToLoad(error: LoadAdError) {
                interstitialAd = null
                isLoadingInterstitial = false
              }
            },
          )
        }.onFailure {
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
      if (ad == null && isSdkReady) {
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
        preloadInterstitial(activity)
        onCompleted()
      }

      override fun onAdFailedToShowFullScreenContent(adError: AdError) {
        interstitialAd = null
        preloadInterstitial(activity)
        onCompleted()
      }
    }

    runCatching {
      ad.show(activity)
    }.onFailure {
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

@Composable
fun AdMobBannerBar(
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var isBannerLoaded by remember { mutableStateOf(false) }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxWidth()
      .wrapContentHeight()
      .testTag("admob_banner_container"),
    contentAlignment = Alignment.Center,
  ) {
    val adWidthDp = maxWidth.value.toInt().coerceIn(320, 728)
    val adView = remember(adWidthDp) {
      runCatching {
        AdView(context).apply {
          adUnitId = AdManager.BANNER_AD_UNIT_ID
          layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
          )
          val adaptiveSize = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(
            context,
            adWidthDp,
          )
          setAdSize(adaptiveSize)
          adListener = object : AdListener() {
            override fun onAdLoaded() {
              isBannerLoaded = true
            }

            override fun onAdFailedToLoad(error: LoadAdError) {
              isBannerLoaded = false
            }
          }
          loadAd(AdRequest.Builder().build())
        }
      }.getOrNull()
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
          runCatching { adView.destroy() }
        }
      }

      AnimatedVisibility(
        visible = isBannerLoaded,
        enter = expandVertically(),
        exit = shrinkVertically(),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface),
        ) {
          HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outline)
          AndroidView(
            factory = { adView },
            modifier = Modifier
              .fillMaxWidth()
              .wrapContentHeight(),
          )
        }
      }
    }
  }
}
