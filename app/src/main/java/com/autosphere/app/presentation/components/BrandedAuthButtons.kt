package com.autosphere.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Facebook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.autosphere.app.presentation.theme.BrandColors

private val ButtonShape = RoundedCornerShape(28.dp)
private const val DISABLED_ALPHA = 0.45f

/**
 * "Continue with Facebook" — Meta's brand blue, fixed in both themes.
 */
@Composable
fun FacebookLoginButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    text: String,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = BrandColors.FacebookBlue,
            contentColor = BrandColors.FacebookOnBlue,
            // Material's default disabled colours would wash the brand blue into
            // grey; keeping the hue and dropping alpha reads as "temporarily
            // unavailable" rather than "broken".
            disabledContainerColor = BrandColors.FacebookBlue.copy(alpha = DISABLED_ALPHA),
            disabledContentColor = BrandColors.FacebookOnBlue.copy(alpha = DISABLED_ALPHA),
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
    ) {
        ButtonContent(
            loading = loading,
            icon = { Icon(Icons.Filled.Facebook, contentDescription = null, modifier = Modifier.size(22.dp)) },
            text = text,
            contentColor = BrandColors.FacebookOnBlue,
        )
    }
}

/**
 * "Connect Instagram Business" — Instagram's brand gradient.
 *
 * Built as a gradient [Box] with a transparent Button on top rather than a
 * tinted Button, because Material buttons take a single container colour and
 * cannot render a brush.
 */
@Composable
fun InstagramLoginButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    text: String,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(ButtonShape)
            .background(BrandColors.instagramBrush())
            .alpha(if (enabled && !loading) 1f else DISABLED_ALPHA),
        contentAlignment = Alignment.Center,
    ) {
        Button(
            onClick = onClick,
            enabled = enabled && !loading,
            shape = ButtonShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = BrandColors.InstagramOnGradient,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = BrandColors.InstagramOnGradient,
            ),
            // No elevation — a shadow would cut a visible rectangle out of the
            // gradient behind it.
            elevation = null,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            ButtonContent(
                loading = loading,
                icon = { Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(22.dp)) },
                text = text,
                contentColor = BrandColors.InstagramOnGradient,
            )
        }
    }
}

@Composable
private fun ButtonContent(
    loading: Boolean,
    icon: @Composable () -> Unit,
    text: String,
    contentColor: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = contentColor,
                modifier = Modifier.size(20.dp),
            )
        } else {
            icon()
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}
