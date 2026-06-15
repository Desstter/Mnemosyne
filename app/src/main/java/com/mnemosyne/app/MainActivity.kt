package com.mnemosyne.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import com.mnemosyne.app.ui.MnemosyneApp
import dagger.hilt.android.AndroidEntryPoint

/**
 * Single-activity app. Extends FragmentActivity so BiometricPrompt can attach.
 */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    /** Destination route requested via a notification deep-link, if any. */
    private var deepLinkRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        deepLinkRoute = intent?.getStringExtra(EXTRA_OPEN_ROUTE)
        setContent {
            MnemosyneApp(deepLinkRoute = deepLinkRoute)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deepLinkRoute = intent.getStringExtra(EXTRA_OPEN_ROUTE)
    }

    private companion object {
        // Mirrors ProactiveNotifier.EXTRA_OPEN_ROUTE (sync module).
        const val EXTRA_OPEN_ROUTE = "mnemosyne_open_route"
    }
}
