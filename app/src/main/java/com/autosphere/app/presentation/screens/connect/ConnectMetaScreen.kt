package com.autosphere.app.presentation.screens.connect

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.autosphere.app.R
import com.autosphere.app.presentation.components.AvatarImage
import com.autosphere.app.presentation.components.DetailRow
import com.autosphere.app.presentation.components.FacebookLoginButton
import com.autosphere.app.presentation.components.InstagramLoginButton
import com.autosphere.app.presentation.components.SectionCard
import com.facebook.CallbackManager
import com.facebook.FacebookCallback
import com.facebook.FacebookException
import com.facebook.login.LoginManager
import com.facebook.login.LoginResult

/**
 * Meta connect flow.
 *
 * The primary path is two branded buttons. Tapping one hands off to the Facebook
 * Login SDK, which opens Meta's login in the Facebook app or a Chrome Custom Tab,
 * returns a long-lived token, and lets us fetch the handle and avatar
 * automatically. **The user never sees or handles a token.**
 *
 * The manual token field still exists for developers testing before App Review,
 * but it is collapsed behind an "Advanced" disclosure at the very bottom where an
 * ordinary user will never trip over it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectMetaScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ConnectMetaViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // CRITICAL: the SDK must be initialized before `LoginManager` is touched at
    // all. `LoginManager.getInstance()` throws when no App ID is configured, and
    // during composition that takes the whole process down — so a build without
    // Meta credentials would crash on opening this screen instead of offering
    // the Advanced fallback. Everything SDK-related is gated on this flag.
    val sdkReady = remember { viewModel.ensureSdkReady() }
    val launchLogin = if (sdkReady) rememberMetaLoginLauncher(viewModel) else null

    // Returning from Meta without an SDK callback (back-pressed out of the Custom
    // Tab, or Meta's own error page) would otherwise leave the buttons spinning
    // forever. The ViewModel only acts on this while a launch is outstanding.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onScreenResumed()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.isDone) { if (state.isDone) onDone() }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissError()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.connect_title)) },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                state.statusMessage?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
            }

            // ---- Account picker (appears after a successful login) ---------
            if (state.visibleOptions.isNotEmpty()) {
                SectionCard(
                    title = stringResource(R.string.connect_choose_account),
                    subtitle = stringResource(R.string.connect_choose_account_help),
                ) {
                    state.visibleOptions.forEach { option ->
                        val canPublish = option.instagramBusinessAccountId != null
                        OutlinedButton(
                            onClick = { viewModel.selectAccount(option) },
                            enabled = canPublish,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                option.avatarUrl?.let { url ->
                                    AvatarImage(
                                        url = url,
                                        size = 28.dp,
                                        fallback = {
                                            Icon(
                                                imageVector = Icons.Filled.Public,
                                                contentDescription = null,
                                                modifier = Modifier.size(28.dp),
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        },
                                    )
                                }
                                Column {
                                    Text(
                                        if (canPublish) {
                                            "@${option.instagramUsername ?: "instagram"}"
                                        } else {
                                            option.pageName
                                        },
                                    )
                                    Text(
                                        if (canPublish) {
                                            option.pageName
                                        } else {
                                            "No Instagram account linked"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ---- Already connected ----------------------------------------
            // Driven by the accounts table, so an account disconnected from
            // Settings disappears from here too, and vice versa.
            if (state.connectedAccounts.isNotEmpty() && state.visibleOptions.isEmpty()) {
                SectionCard(title = "Connected accounts") {
                    state.connectedAccounts.forEach { account ->
                        DetailRow(account.platform.displayName, account.displayHandle)
                        OutlinedButton(
                            onClick = { viewModel.disconnect(account.id) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Disconnect ${account.displayHandle}")
                        }
                    }
                }
            }

            // ---- Primary: branded login -----------------------------------
            Text(
                text = stringResource(R.string.connect_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            InstagramLoginButton(
                text = stringResource(R.string.connect_instagram),
                enabled = sdkReady && !state.isBusy,
                loading = state.isBusy && state.intent == ConnectIntent.INSTAGRAM,
                onClick = {
                    viewModel.prepareLogin(ConnectIntent.INSTAGRAM)?.let { launchLogin?.invoke(it) }
                },
            )

            FacebookLoginButton(
                text = stringResource(R.string.connect_facebook),
                enabled = sdkReady && !state.isBusy,
                loading = state.isBusy && state.intent == ConnectIntent.FACEBOOK,
                onClick = {
                    viewModel.prepareLogin(ConnectIntent.FACEBOOK)?.let { launchLogin?.invoke(it) }
                },
            )

            if (!sdkReady) {
                Text(
                    // Names the specific missing credential rather than a generic
                    // "not configured".
                    text = viewModel.configurationHint
                        ?: stringResource(R.string.connect_not_configured),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // ---- Advanced: manual token (collapsed) ------------------------
            AdvancedTokenSection(
                expanded = state.advancedExpanded,
                token = state.manualToken,
                busy = state.isBusy,
                onToggle = viewModel::toggleAdvanced,
                onTokenChange = viewModel::onManualTokenChanged,
                onSubmit = viewModel::submitManualToken,
            )
        }
    }
}

/**
 * Wires the Facebook Login SDK to Compose and returns a launcher lambda.
 *
 * Only call this once [ConnectMetaViewModel.ensureSdkReady] has returned true —
 * every `LoginManager` access inside will throw otherwise. The result is
 * delivered through the registered [FacebookCallback]; the ActivityResult
 * contract exists so the flow survives configuration changes and process death
 * while the Custom Tab is in front.
 */
@Composable
private fun rememberMetaLoginLauncher(
    viewModel: ConnectMetaViewModel,
): (List<String>) -> Unit {
    val callbackManager = remember { CallbackManager.Factory.create() }

    val launcher = rememberLauncherForActivityResult(
        contract = LoginManager.getInstance().createLogInActivityResultContract(callbackManager),
    ) { /* Result arrives via the registered FacebookCallback below. */ }

    DisposableEffect(callbackManager) {
        LoginManager.getInstance().registerCallback(
            callbackManager,
            object : FacebookCallback<LoginResult> {
                override fun onSuccess(result: LoginResult) {
                    viewModel.onLoginSucceeded(
                        token = result.accessToken.token,
                        expiresAtEpochMs = result.accessToken.expires.time,
                    )
                }

                override fun onCancel() = viewModel.onLoginCancelled()

                override fun onError(error: FacebookException) =
                    viewModel.onLoginFailed(error.message)
            },
        )
        onDispose { LoginManager.getInstance().unregisterCallback(callbackManager) }
    }

    return { permissions -> launcher.launch(permissions) }
}

@Composable
private fun AdvancedTokenSection(
    expanded: Boolean,
    token: String,
    busy: Boolean,
    onToggle: () -> Unit,
    onTokenChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onToggle, modifier = Modifier.fillMaxWidth()) {
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
            )
            Text(
                text = stringResource(R.string.connect_advanced),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.connect_advanced_help),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = onTokenChange,
                    label = { Text("Access token") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = onSubmit,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Use this token")
                }
            }
        }
    }
}
