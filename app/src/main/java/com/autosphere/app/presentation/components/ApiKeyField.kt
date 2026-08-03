package com.autosphere.app.presentation.components

import android.content.ClipboardManager
import android.content.Context
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.autosphere.app.R
import com.autosphere.app.domain.model.AiProviderType

/**
 * API key input with two affordances that remove the usual copy/paste fumble:
 *
 *  1. **Get API key** opens the provider's own console in a Chrome Custom Tab.
 *     A Custom Tab rather than a browser Intent so the user stays inside
 *     AutoSphere and returns with one back press — going out to Chrome and
 *     hunting for the app in Recents is where people abandon this flow.
 *  2. **Auto-paste** — on returning to the app (`ON_RESUME`) the clipboard is
 *     checked for something key-shaped, and a one-tap chip is offered. The
 *     clipboard is only read at that moment and the value is never stored or
 *     logged; on Android 12+ the OS shows its own paste toast, which keeps the
 *     read visible to the user.
 */
@Composable
fun ApiKeyField(
    provider: AiProviderType,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    hasSavedKey: Boolean = false,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var clipboardSuggestion by remember { mutableStateOf<String?>(null) }

    // Re-check the clipboard every time the screen comes back to the foreground,
    // which is exactly when the user returns from the provider's console.
    DisposableEffect(lifecycleOwner, provider, value) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                clipboardSuggestion = context.readClipboardKeyCandidate()
                    ?.takeIf { it != value }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            label = { Text("${provider.displayName} API key") },
            placeholder = { Text(provider.keyPlaceholder()) },
            singleLine = true,
            // Typed keys are masked; a saved key is never re-read into the field
            // at all, so there is nothing to reveal.
            visualTransformation = if (value.isEmpty()) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            supportingText = {
                Text(
                    when {
                        !provider.requiresApiKey ->
                            "${provider.displayName} usually needs no key — leave blank for a local server."
                        hasSavedKey -> "A key is saved and encrypted on this device."
                        else -> "Stored in Android's Keystore-backed encrypted storage."
                    },
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            provider.keyConsoleUrl?.let { url ->
                TextButton(
                    onClick = {
                        CustomTabsIntent.Builder()
                            .setShowTitle(true)
                            .build()
                            .launchUrl(context, url.toUri())
                    },
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    Text(
                        text = stringResource(R.string.ai_get_key),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }

        AnimatedVisibility(visible = clipboardSuggestion != null) {
            AssistChip(
                onClick = {
                    clipboardSuggestion?.let(onValueChange)
                    clipboardSuggestion = null
                },
                label = { Text(stringResource(R.string.ai_paste_detected)) },
                leadingIcon = { Icon(Icons.Filled.ContentPaste, contentDescription = null) },
                colors = AssistChipDefaults.assistChipColors(
                    labelColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}

/** Example key shape, so the user can tell at a glance if they copied the right thing. */
private fun AiProviderType.keyPlaceholder(): String = when (this) {
    AiProviderType.OPENAI -> "sk-…"
    AiProviderType.GEMINI -> "AIza…"
    AiProviderType.KIMI -> "sk-…"
    AiProviderType.CUSTOM -> "optional"
}

/**
 * Returns clipboard text that plausibly *is* an API key.
 *
 * The filter matters: without it the chip would offer to paste whatever the user
 * last copied — a URL, a paragraph, a phone number — which is noise at best and
 * an accidental disclosure at worst. Keys are long, single-token and have no
 * whitespace.
 */
private fun Context.readClipboardKeyCandidate(): String? {
    val manager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val text = runCatching {
        manager.primaryClip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.coerceToText(this)
            ?.toString()
    }.getOrNull()?.trim() ?: return null

    val looksLikeKey = text.length in MIN_KEY_LENGTH..MAX_KEY_LENGTH &&
        text.none { it.isWhitespace() } &&
        !text.startsWith("http")

    return text.takeIf { looksLikeKey }
}

private const val MIN_KEY_LENGTH = 20
private const val MAX_KEY_LENGTH = 400
