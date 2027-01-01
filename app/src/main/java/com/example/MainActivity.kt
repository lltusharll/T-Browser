package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import com.example.core.SecurityGuard
import com.example.ui.BrowserViewModel
import com.example.ui.screens.BrowserMainScreen
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: BrowserViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        viewModel = ViewModelProvider(this)[BrowserViewModel::class.java]

        // Only consume incoming URL once on fresh launch (never duplicate on rotation)
        if (savedInstanceState == null) {
            consumeIncomingUrl(intent)
        }

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            val accentPalette by viewModel.accentPalette.collectAsState()
            MyApplicationTheme(themeMode = themeMode, accentPalette = accentPalette) {
                BrowserMainScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIncomingUrl(intent)
    }

    private fun consumeIncomingUrl(intent: Intent?) {
        val incomingUrl = intent?.getStringExtra("open_url")
            ?: intent?.data?.toString()
            ?: return
        if (SecurityGuard.isSafeHttpUrl(incomingUrl)) {
            viewModel.openNewTab(incomingUrl)
        }
        intent?.removeExtra("open_url")
        intent?.data = null
    }
}
