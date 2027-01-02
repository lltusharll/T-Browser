package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.example.core.SecretSessionCleaner
import com.example.core.SecurityGuard
import com.example.ui.BrowserViewModel
import com.example.ui.screens.BrowserMainScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var viewModel: BrowserViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        lifecycleScope.launch(Dispatchers.IO) {
            SecretSessionCleaner.sweepIfSecretProcessDead(applicationContext)
        }

        viewModel = ViewModelProvider(this)[BrowserViewModel::class.java]

        // Cold launch always opens a fresh new tab unless launched with an external URL or share intent
        if (savedInstanceState == null) {
            if (!consumeIncomingUrl(intent)) {
                viewModel.resetToFreshTab()
            }
        }

        setContent {
            val themeConfig by viewModel.themeConfig.collectAsState()
            MyApplicationTheme(themeConfig = themeConfig) {
                BrowserMainScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!consumeIncomingUrl(intent) &&
            intent.action == Intent.ACTION_MAIN &&
            intent.hasCategory(Intent.CATEGORY_LAUNCHER) &&
            (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0
        ) {
            viewModel.openNewTab()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::viewModel.isInitialized) {
            viewModel.onTrimMemory(level)
        }
    }

    private fun consumeIncomingUrl(intent: Intent?): Boolean {
        intent ?: return false
        val sharedText = if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)
        } else null
        val incomingUrl = intent.getStringExtra("open_url")
            ?: intent.data?.toString()
            ?: com.example.core.ShareUtils.extractFirstHttpUrl(sharedText)
            ?: return false
        if (SecurityGuard.isSafeHttpUrl(incomingUrl)) {
            viewModel.handleIncomingExternalUrl(incomingUrl, this)
            intent.removeExtra("open_url")
            intent.removeExtra(Intent.EXTRA_TEXT)
            intent.data = null
            return true
        }
        return false
    }
}
