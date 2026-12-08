package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.OfflinePdfStudioApp
import com.example.ui.theme.OfflinePdfEditorTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      OfflinePdfEditorTheme {
        OfflinePdfStudioApp()
      }
    }
  }
}
