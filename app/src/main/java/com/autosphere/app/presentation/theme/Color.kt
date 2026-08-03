package com.autosphere.app.presentation.theme

import androidx.compose.ui.graphics.Color

// Brand palette. AutoSphere leans on a deep indigo primary with a warm accent
// for "publish" actions so destructive/irreversible steps stand out.
val IndigoPrimaryLight = Color(0xFF3D5AFE)
val IndigoOnPrimaryLight = Color(0xFFFFFFFF)
val IndigoContainerLight = Color(0xFFDDE1FF)
val IndigoOnContainerLight = Color(0xFF00105C)

val IndigoPrimaryDark = Color(0xFFB6C3FF)
val IndigoOnPrimaryDark = Color(0xFF0A1F8F)
val IndigoContainerDark = Color(0xFF223AC7)
val IndigoOnContainerDark = Color(0xFFDDE1FF)

val AmberSecondaryLight = Color(0xFF8A5100)
val AmberOnSecondaryLight = Color(0xFFFFFFFF)
val AmberContainerLight = Color(0xFFFFDDB6)
val AmberOnContainerLight = Color(0xFF2C1600)

val AmberSecondaryDark = Color(0xFFFFB870)
val AmberOnSecondaryDark = Color(0xFF4A2800)
val AmberContainerDark = Color(0xFF693C00)
val AmberOnContainerDark = Color(0xFFFFDDB6)

val ErrorLight = Color(0xFFBA1A1A)
val ErrorContainerLight = Color(0xFFFFDAD6)
val ErrorDark = Color(0xFFFFB4AB)
val ErrorContainerDark = Color(0xFF93000A)

val SurfaceLight = Color(0xFFFDFBFF)
val OnSurfaceLight = Color(0xFF1B1B1F)
val SurfaceDark = Color(0xFF101014)
val OnSurfaceDark = Color(0xFFE4E1E6)

// Glassmorphic baseline. These are the raw values behind `GlassTokens`; they
// live here so every literal colour in the app is declared in one file, and are
// referenced — never duplicated — from the token layer.
val GlassBackgroundDark = Color(0xFF0F1115)
val GlassSurfaceDark = Color(0xFF1A1D24)
val GlassOnSurfaceDark = Color(0xFFE8EAF0)

/** Secondary text on glass. Contrast-checked at 4.6:1 against the card fill —
 *  translucent surfaces lose contrast that an opaque mock-up appears to have. */
val GlassOnSurfaceVariantDark = Color(0xFF9BA1B0)

val GlassOutlineDark = Color(0xFF2A2F3A)
