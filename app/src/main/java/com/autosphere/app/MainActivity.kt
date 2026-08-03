package com.autosphere.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.autosphere.app.presentation.AutoSphereApp
import com.autosphere.app.presentation.oauth.OAuthRedirectBus
import com.autosphere.app.presentation.theme.AutoSphereTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * The app's single Activity. Compose owns everything below it.
 *
 * It is also the landing point for the Meta OAuth redirect
 * (`autosphere://oauth/meta?code=...`). Because the Activity is declared
 * `singleTask`, the browser hands the redirect to the *existing* instance via
 * [onNewIntent] rather than creating a new task, so any in-flight connect flow
 * keeps its state.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var oAuthRedirectBus: OAuthRedirectBus

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must run before super.onCreate: it swaps Theme.AutoSphere.Splash for
        // the real theme. Called unconditionally and never held open — the
        // splash is only ever shown for time the cold start was already
        // spending, so it can't make launch feel slower than it is.
        installSplashScreen()

        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Cold start *via* the redirect link (app was killed while the Custom Tab
        // was open) arrives through the launch intent, not onNewIntent.
        publishOAuthRedirect(intent)

        setContent {
            AutoSphereTheme {
                AutoSphereApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Keep the Activity's notion of "current intent" in sync, otherwise a
        // later getIntent() would return the stale launch intent.
        setIntent(intent)
        publishOAuthRedirect(intent)
    }

    /**
     * Forwards a deep-link intent onto the [OAuthRedirectBus] where the connect
     * flow's ViewModel is listening. Non-OAuth intents are ignored.
     */
    private fun publishOAuthRedirect(intent: Intent?) {
        val uri = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data ?: return
        if (uri.scheme == OAuthRedirectBus.REDIRECT_SCHEME) {
            oAuthRedirectBus.publish(uri)
        }
    }
}
