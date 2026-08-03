package com.autosphere.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.autosphere.app.presentation.theme.Accent
import com.autosphere.app.presentation.theme.Accents
import com.autosphere.app.presentation.theme.GlassTokens
import com.autosphere.app.presentation.theme.glassCard
import com.autosphere.app.presentation.theme.glassClickable

/**
 * Colour-coded metric tile for a bento grid.
 *
 * The number leads and the label follows, because the number is what the user
 * scans for. [accent] carries the meaning — see `Accents` — and the label is
 * always present so the tile does not rely on colour alone.
 *
 * @param onClick makes the tile a shortcut to the matching filtered list. Tiles
 *        that lead somewhere feel like controls; tiles that don't should not
 *        pretend to, so this is null by default.
 */
@Composable
fun AccentStatTile(
    value: Int,
    label: String,
    accent: Accent,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(20.dp)

    Column(
        modifier = modifier
            .heightIn(min = 88.dp)
            .then(
                if (onClick != null) {
                    Modifier.glassClickable(
                        onClick = onClick,
                        onClickLabel = "Show $label",
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(brush = accent.tileBrush(), shape = shape)
            .border(
                width = GlassTokens.BorderWidth,
                brush = accent.borderBrush(),
                shape = shape,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
            // Announced as one phrase; the number and label read as gibberish
            // when TalkBack visits them separately.
            .clearAndSetSemantics { contentDescription = "$label: $value" },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value.toString(),
            color = accent.primary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent.on.copy(alpha = 0.85f),
        )
    }
}

/**
 * Filled call-to-action with a gradient body and a spring press.
 *
 * Used for the one primary action on a screen. Everything secondary stays an
 * outlined or text button — if two buttons on a screen both look like this, the
 * user has to read both to find the important one.
 */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Accent = Accents.Action,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: @Composable (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    val interactive = enabled && !loading

    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .glassClickable(
                onClick = onClick,
                enabled = interactive,
                onClickLabel = text,
            )
            .clip(shape)
            .background(
                brush = if (interactive) accent.buttonBrush() else accent.flatBrush(),
                shape = shape,
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = Color.White,
            )
        } else {
            leadingIcon?.invoke()
        }

        Text(
            text = text,
            color = if (interactive) Color.White else accent.on.copy(alpha = 0.5f),
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * Small colour-coded status label.
 *
 * Pairs the accent with text rather than showing a bare coloured dot, so the
 * state survives both greyscale and colour-blindness.
 */
@Composable
fun StatusPill(
    text: String,
    accent: Accent,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(accent.container.copy(alpha = 0.75f))
            .border(
                width = 1.dp,
                color = accent.primary.copy(alpha = 0.35f),
                shape = CircleShape,
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accent.primary),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent.on,
            fontWeight = FontWeight.Medium,
        )
    }
}

/**
 * Glass bento tile with an optional accent glow behind its heading.
 *
 * The colourful counterpart to [SectionCard]. Kept as a separate component
 * rather than adding parameters to `SectionCard`, so the plain card stays
 * available for dense, information-first areas where accents would be noise.
 */
@Composable
fun BentoCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Accent? = null,
    trailing: @Composable (RowScope.() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassCard()
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (accent != null) {
                        Box(
                            modifier = Modifier
                                .size(width = 3.dp, height = 16.dp)
                                .clip(CircleShape)
                                .background(accent.primary),
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            trailing?.invoke(this)
        }
        content()
    }
}
