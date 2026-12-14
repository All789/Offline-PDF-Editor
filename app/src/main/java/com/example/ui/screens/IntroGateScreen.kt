package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.core.net.toUri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.ads.findActivity
import com.example.ui.components.ExitAppConfirmDialog
import kotlinx.coroutines.delay

object DeveloperInfo {
  const val APP_NAME = "Offline PDF Editor"
  const val DEVELOPER_NAME = "ISMAIL NURUL ISLAM"
  const val COUNTRY = "Bangladesh"
  const val EMAIL = "ranahossain82@gmail.com"
  const val WEBSITE_URL = "https://ismailtgdeveloper.blogspot.com"
  const val PRIVACY_POLICY_URL =
    "https://ismailtgdeveloper.blogspot.com/p/privacy-policy-offline-pdf-editor.html"
}

@Composable
fun IntroGateScreen(
  privacyAccepted: Boolean?,
  onAcceptPrivacy: () -> Unit,
  onEnterApp: () -> Unit,
) {
  val context = LocalContext.current
  val logoScale = remember { Animatable(0.84f) }
  val logoAlpha = remember { Animatable(0f) }
  var showConsentCard by remember { mutableStateOf(false) }
  var declinedNotice by remember { mutableStateOf(false) }
  var showExitConfirmDialog by remember { mutableStateOf(false) }
  var showFullPolicyDialog by remember { mutableStateOf(false) }

  BackHandler(enabled = privacyAccepted == false && !showExitConfirmDialog && !showFullPolicyDialog) {
    showExitConfirmDialog = true
  }

  if (showFullPolicyDialog) {
    PrivacyPolicyDialog(
      onDismiss = { showFullPolicyDialog = false },
      onOpenWeb = {
        runCatching {
          context.startActivity(
            Intent(Intent.ACTION_VIEW, DeveloperInfo.PRIVACY_POLICY_URL.toUri())
          )
        }.onFailure {
          Toast.makeText(
            context,
            "No browser app found to open ${DeveloperInfo.PRIVACY_POLICY_URL}",
            Toast.LENGTH_LONG,
          ).show()
        }
      },
    )
  }

  if (showExitConfirmDialog) {
    ExitAppConfirmDialog(
      onConfirmExit = {
        showExitConfirmDialog = false
        context.findActivity()?.finishAffinity()
      },
      onDismiss = { showExitConfirmDialog = false },
    )
  }

  LaunchedEffect(Unit) {
    logoScale.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing))
  }
  LaunchedEffect(Unit) {
    logoAlpha.animateTo(1f, animationSpec = tween(480))
  }

  LaunchedEffect(privacyAccepted) {
    when (privacyAccepted) {
      null -> Unit
      true -> {
        onEnterApp()
      }
      false -> {
        delay(180)
        showConsentCard = true
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          colors = listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
            MaterialTheme.colorScheme.background,
          )
        )
      )
      .systemBarsPadding()
      .padding(20.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 460.dp)
        .fillMaxWidth()
        .verticalScroll(rememberScrollState()),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      // Branded Logo Intro Hero
      Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 4.dp,
        modifier = Modifier
          .size(124.dp)
          .scale(logoScale.value)
          .alpha(logoAlpha.value),
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_user_app_logo),
          contentDescription = "Offline PDF Editor Logo",
          contentScale = ContentScale.Fit,
          modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        )
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.alpha(logoAlpha.value),
      ) {
        Text(
          text = "Offline PDF Editor",
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
          textAlign = TextAlign.Center,
        )
        Text(
          text = "Direct Format-Preserving PDF & Image Studio",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.tertiaryContainer,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.CloudOff,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = "On-Device PDF Studio • Version ${BuildConfig.VERSION_NAME}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }

      if (privacyAccepted == true) {
        LinearProgressIndicator(
          modifier = Modifier
            .width(160.dp)
            .padding(top = 8.dp),
        )
      }

      // Privacy Policy Consent Card (Accept / Not Accept) before entering the app
      AnimatedVisibility(
        visible = showConsentCard && privacyAccepted == false,
        enter = fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 5 },
      ) {
        Card(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("privacy_consent_card"),
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outline),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(40.dp)
                  .background(
                    MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small,
                  ),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Filled.PrivacyTip,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
              Column {
                Text(
                  text = "Privacy Policy",
                  style = MaterialTheme.typography.titleLarge,
                )
                Text(
                  text = "Please review before continuing",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.outline)

            if (!declinedNotice) {
              Text(
                text = "Offline PDF Editor processes all PDFs, edits, and images 100% locally on your phone. Documents are never uploaded to our servers.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )

              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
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
                    text = "Files stay directly in your device memory",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Row(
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
                    text = "When online, Google AdMob may collect Advertising ID, IP address, and ad/diagnostic data to show ads",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = "Developer: ${DeveloperInfo.DEVELOPER_NAME} (${DeveloperInfo.COUNTRY})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { showFullPolicyDialog = true }
                  .testTag("read_full_privacy_policy_button"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = "Read Full Privacy Policy",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline,
                  )
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open Privacy Policy",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }

              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                OutlinedButton(
                  onClick = { declinedNotice = true },
                  modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("privacy_not_accept_button"),
                ) {
                  Text("Not Accept")
                }
                Button(
                  onClick = {
                    onAcceptPrivacy()
                    onEnterApp()
                  },
                  modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("privacy_accept_button"),
                ) {
                  Text("Accept")
                }
              }
            } else {
              Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = "You need to accept the Privacy Policy to use Offline PDF Editor.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.padding(12.dp),
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                TextButton(
                  onClick = { showExitConfirmDialog = true },
                  modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("privacy_exit_button"),
                ) {
                  Text("Exit App", color = MaterialTheme.colorScheme.error)
                }
                Button(
                  onClick = { declinedNotice = false },
                  modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("privacy_review_button"),
                ) {
                  Text("Review Policy")
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun PrivacyPolicyDialog(
  onDismiss: () -> Unit,
  onOpenWeb: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(text = "Privacy Policy — ${DeveloperInfo.APP_NAME}")
    },
    text = {
      Column(
        modifier = Modifier
          .heightIn(max = 380.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "App Name: ${DeveloperInfo.APP_NAME}\nPackage: com.ismailtg_pdf.editor.offlineapp\nDeveloper: ${DeveloperInfo.DEVELOPER_NAME} (${DeveloperInfo.COUNTRY})\nContact Email: ${DeveloperInfo.EMAIL}\nEffective Date: December 14, 2026",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.outline)
        Text(
          text = "1. Local On-Device Document Processing\n" +
            "${DeveloperInfo.APP_NAME}, developed by ${DeveloperInfo.DEVELOPER_NAME}, processes all PDF editing, text changes, annotations, image-to-PDF conversion, PDF-to-image export, merging, splitting, and rotation 100% locally on your device. Your documents and images are never uploaded to or stored on any developer server.",
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          text = "2. Personal Information & Third-Party Advertising (Google AdMob)\n" +
            "This app itself does not require an account or collect personal profile data. However, when your device is connected to the internet, the app displays banner and interstitial ads through Google AdMob (Google Mobile Ads SDK). Google AdMob may automatically collect and process device identifiers (such as Android Advertising ID / AAID or OAID), IP address (for approximate location), app interaction/ad performance data, and crash/diagnostic logs for ad delivery, frequency capping, fraud prevention, and analytics.",
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          text = "3. Device Permissions & File Access\n" +
            "• Android Photo Picker & Storage Access Framework: Used only when you choose photos or PDF files to edit, convert, or export.\n" +
            "• Internet & Network State: Used solely to load and display Google AdMob ads when online.\n" +
            "The app does not access contacts, camera, microphone, SMS, or call logs.",
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          text = "4. Data Security, Retention & Children's Privacy\n" +
            "All saved PDFs and images remain in your device storage under your control and can be deleted at any time. The app is not directed to children under 13, and we do not knowingly collect personal information from children.",
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          text = "5. Contact Developer\n" +
            "For any privacy questions or requests, contact ${DeveloperInfo.DEVELOPER_NAME} at ${DeveloperInfo.EMAIL}.",
          style = MaterialTheme.typography.bodySmall,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("privacy_dialog_close_button"),
      ) {
        Text("Close")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onOpenWeb,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("privacy_dialog_open_web_button"),
      ) {
        Text("Open Web")
      }
    },
  )
}
