package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.ui.components.OfflineStudioBadge
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  onNavigateBack: () -> Unit,
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  var senderName by remember { mutableStateOf("") }
  var subjectText by remember { mutableStateOf("") }
  var messageText by remember { mutableStateOf("") }
  var formNotice by remember { mutableStateOf<String?>(null) }
  var showPrivacyDialog by remember { mutableStateOf(false) }

  fun copyText(label: String, value: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, value))
    scope.launch { snackbarHostState.showSnackbar("$label copied: $value") }
  }

  fun openUrl(url: String) {
    runCatching {
      context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    }.onFailure {
      copyText("URL", url)
    }
  }

  if (showPrivacyDialog) {
    PrivacyPolicyDialog(
      onDismiss = { showPrivacyDialog = false },
      onOpenWeb = { openUrl(DeveloperInfo.PRIVACY_POLICY_URL) },
    )
  }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      Column {
        TopAppBar(
          title = { Text("Settings & About") },
          colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
          navigationIcon = {
            IconButton(
              onClick = onNavigateBack,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("settings_back_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
          },
        )
        HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.outline)
      }
    },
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
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // 1. App Logo & Software Version Card
        item {
          Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              Surface(
                shape = MaterialTheme.shapes.medium,
                color = Color.White,
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
              ) {
                Image(
                  painter = painterResource(id = R.drawable.img_user_app_logo),
                  contentDescription = "Offline PDF Editor Logo",
                  contentScale = ContentScale.Fit,
                  modifier = Modifier
                    .size(76.dp)
                    .padding(4.dp),
                )
              }
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = "Offline PDF Editor",
                  style = MaterialTheme.typography.titleLarge,
                )
                Text(
                  text = "Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
                OfflineStudioBadge()
              }
            }
          }
        }

        // 2. Legal & Privacy Policy
        item {
          Text(
            text = "Legal & Privacy",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
        }

        item {
          Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          ) {
            Column {
              SettingsInfoRow(
                icon = Icons.Filled.PrivacyTip,
                iconTint = MaterialTheme.colorScheme.primary,
                iconContainer = MaterialTheme.colorScheme.primaryContainer,
                title = "Privacy Policy",
                subtitle = DeveloperInfo.PRIVACY_POLICY_URL,
                trailingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                onClick = { showPrivacyDialog = true },
                onCopy = { copyText("Privacy Policy URL", DeveloperInfo.PRIVACY_POLICY_URL) },
              )
              HorizontalDivider(
                thickness = 0.7.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = 66.dp),
              )
              SettingsInfoRow(
                icon = Icons.Filled.Info,
                iconTint = MaterialTheme.colorScheme.tertiary,
                iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
                title = "Software Version",
                subtitle = "v${BuildConfig.VERSION_NAME} • Package ${BuildConfig.APPLICATION_ID}",
              )
            }
          }
        }

        // 3. Developer Details
        item {
          Text(
            text = "Developer Info",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
        }

        item {
          Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          ) {
            Column {
              SettingsInfoRow(
                icon = Icons.Filled.Person,
                iconTint = MaterialTheme.colorScheme.primary,
                iconContainer = MaterialTheme.colorScheme.primaryContainer,
                title = "Developer Name",
                subtitle = DeveloperInfo.DEVELOPER_NAME,
              )
              HorizontalDivider(
                thickness = 0.7.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = 66.dp),
              )
              SettingsInfoRow(
                icon = Icons.Filled.Public,
                iconTint = MaterialTheme.colorScheme.tertiary,
                iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
                title = "Country",
                subtitle = DeveloperInfo.COUNTRY,
              )
              HorizontalDivider(
                thickness = 0.7.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = 66.dp),
              )
              SettingsInfoRow(
                icon = Icons.Filled.Email,
                iconTint = MaterialTheme.colorScheme.secondary,
                iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                title = "Email",
                subtitle = DeveloperInfo.EMAIL,
                trailingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                onClick = {
                  val mailIntent = Intent(Intent.ACTION_SENDTO).apply {
                    data = "mailto:${DeveloperInfo.EMAIL}".toUri()
                    putExtra(Intent.EXTRA_SUBJECT, "Offline PDF Editor Support")
                  }
                  runCatching { context.startActivity(mailIntent) }
                    .onFailure { copyText("Email", DeveloperInfo.EMAIL) }
                },
                onCopy = { copyText("Email", DeveloperInfo.EMAIL) },
              )
              HorizontalDivider(
                thickness = 0.7.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = 66.dp),
              )
              SettingsInfoRow(
                icon = Icons.Filled.Language,
                iconTint = MaterialTheme.colorScheme.primary,
                iconContainer = MaterialTheme.colorScheme.primaryContainer,
                title = "Website",
                subtitle = DeveloperInfo.WEBSITE_URL,
                trailingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                onClick = { openUrl(DeveloperInfo.WEBSITE_URL) },
                onCopy = { copyText("Website", DeveloperInfo.WEBSITE_URL) },
              )
            }
          }
        }

        // 4. Interactive Contact Form
        item {
          Text(
            text = "Contact Form",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
        }

        item {
          Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = "Send feedback, bug reports, or questions directly to ${DeveloperInfo.DEVELOPER_NAME}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )

              OutlinedTextField(
                value = senderName,
                onValueChange = { senderName = it },
                label = { Text("Your Name") },
                singleLine = true,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("contact_name_input"),
              )

              OutlinedTextField(
                value = subjectText,
                onValueChange = { subjectText = it },
                label = { Text("Subject") },
                singleLine = true,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("contact_subject_input"),
              )

              OutlinedTextField(
                value = messageText,
                onValueChange = { messageText = it },
                label = { Text("Message") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("contact_message_input"),
              )

              formNotice?.let { notice ->
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color = MaterialTheme.colorScheme.tertiaryContainer,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      Icons.Filled.CheckCircle,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.tertiary,
                      modifier = Modifier.size(18.dp),
                    )
                    Text(
                      text = notice,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                  }
                }
              }

              Button(
                onClick = {
                  val subject = subjectText.ifBlank { "Offline PDF Editor Feedback" }
                  val fullBody = buildString {
                    if (senderName.isNotBlank()) appendLine("From: $senderName")
                    appendLine("App: Offline PDF Editor v${BuildConfig.VERSION_NAME}")
                    appendLine()
                    append(messageText.trim())
                  }
                  val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                    data = "mailto:".toUri()
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(DeveloperInfo.EMAIL))
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, fullBody)
                  }
                  runCatching {
                    context.startActivity(Intent.createChooser(emailIntent, "Send Message via Email"))
                    formNotice = "Opening email app to send to ${DeveloperInfo.EMAIL}"
                  }.onFailure {
                    copyText("Message", fullBody)
                    formNotice = "No email app found. Message copied—email to ${DeveloperInfo.EMAIL}."
                  }
                },
                enabled = messageText.isNotBlank(),
                modifier = Modifier
                  .fillMaxWidth()
                  .minimumInteractiveComponentSize()
                  .testTag("contact_send_button"),
              ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Send Message")
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsInfoRow(
  icon: ImageVector,
  iconTint: Color,
  iconContainer: Color,
  title: String,
  subtitle: String,
  trailingIcon: ImageVector? = null,
  onClick: (() -> Unit)? = null,
  onCopy: (() -> Unit)? = null,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier = Modifier
        .size(40.dp)
        .clip(MaterialTheme.shapes.small)
        .background(iconContainer),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = title,
        tint = iconTint,
        modifier = Modifier.size(20.dp),
      )
    }

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (onCopy != null) {
      IconButton(
        onClick = onCopy,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = Icons.Filled.ContentCopy,
          contentDescription = "Copy $title",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }
    }

    if (trailingIcon != null && onClick != null) {
      Icon(
        imageVector = trailingIcon,
        contentDescription = "Open $title",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}
