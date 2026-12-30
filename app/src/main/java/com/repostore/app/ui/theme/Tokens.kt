package com.repostore.app.ui.theme

import com.repostore.app.ui.navigation.Tab
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.interaction.*
import androidx.compose.animation.core.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*

internal val MatteRaised = Color(0xFF353535)
internal val MatteBlack = Color(0xFF19191B)
val Ink = Color(0xFF181818)
val DockTint = Color(0xFF242424).copy(alpha=.73f)
val DockFallback = DockTint
internal val DockSelection = Color.White
val DockForeground = Color(0xFFEEF2F6)
val DockBlurRadius = 20.dp
// Shared accents come directly from the three Editor’s Pick tickets.
internal val MatteGreen = Color(0xFFC8F169)
internal val MatteBlue = Color(0xFF3DDCCB)
internal val MattePink = Color(0xFFFF7AB8)
internal val TagColors = listOf(MatteGreen, MatteBlue, MattePink)

internal fun palette(tab: Tab): ColorScheme {
    val surface = Color(0xFF2B2B2B)
    val text = DockForeground
    val secondary = Color(0xFFB6C0CF)
    val line = Color(0xFF606060)
    val hue = when(tab) {
        Tab.Apps -> MatteGreen
        Tab.Games, Tab.Reads -> MattePink
        Tab.Web -> MatteBlue
    }
    return darkColorScheme(
        primary=hue, onPrimary=Ink,
        primaryContainer=text, onPrimaryContainer=Ink,
        secondary=secondary, onSecondary=Ink, secondaryContainer=hue, onSecondaryContainer=Ink,
        tertiary=secondary, onTertiary=Ink, tertiaryContainer=MatteRaised, onTertiaryContainer=text,
        background=Ink, onBackground=text, surface=surface, onSurface=text,
        surfaceContainerLowest=Ink, surfaceContainerLow=surface, surfaceContainer=surface,
        surfaceContainerHigh=MatteRaised, surfaceContainerHighest=MatteRaised,
        surfaceDim=Ink, surfaceBright=MatteRaised, inverseSurface=text, inverseOnSurface=Ink,
        inversePrimary=Ink, surfaceVariant=MatteRaised, onSurfaceVariant=secondary, surfaceTint=Color.Transparent,
        outline=line, outlineVariant=line, error=Color(0xFFFF958B))
}
val Night = palette(Tab.Apps)

val Caption = 12.sp
val Tracking = .06.em
fun storeTypography(headings: FontFamily = FontFamily.SansSerif, body: FontFamily = FontFamily.SansSerif): Typography {
    fun style(size: Int, height: Int, weight: FontWeight = FontWeight.Normal, family: FontFamily = body) =
        TextStyle(fontFamily=family, fontWeight=weight, fontSize=size.sp, lineHeight=height.sp)
    val display = style(30, 36, FontWeight.Bold, headings)
    val title = style(20, 26, FontWeight.Bold, headings)
    val subtitle = style(16, 22, FontWeight.Bold, headings)
    val caption = style(12, 16)
    return Typography(
        displayLarge=display, displayMedium=display, displaySmall=display,
        headlineLarge=display, headlineMedium=title, headlineSmall=subtitle,
        titleLarge=title, titleMedium=subtitle, titleSmall=subtitle,
        bodyLarge=style(16, 24), bodyMedium=style(14, 20), bodySmall=caption,
        labelLarge=style(14, 20, FontWeight.Bold), labelMedium=style(12, 16, FontWeight.Bold), labelSmall=caption)
}

val ChipShape = RoundedCornerShape(10.dp)
val ButtonShape = RoundedCornerShape(8.dp)
val CardShape = RoundedCornerShape(14.dp)
val MarkShape = RoundedCornerShape(22)
val StrokeWidth = 1.dp
val Edge = 20.dp
val Tiny = 4.dp
val Small = 8.dp
val Gap = 12.dp
val Regular = 16.dp
val Large = 24.dp
val Wide = 32.dp
val Touch = 48.dp
val ActionHeight = 56.dp
val ShelfWidth = 188.dp
val DetailHeight = 200.dp
val DockHeight = 80.dp
val ProfileSize = 80.dp
val DetailMark = 112.dp
val ShelfMark = 60.dp
val AvatarSize = 44.dp
val AccountIcon = 36.dp
val Indicator = 3.dp
val Spinner = 18.dp
val Hairline = 1.dp
val DockIcon = 21.dp

@Composable
fun PressableButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = Regular, vertical = Gap),
    content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val calm = LocalAppearance.current.reduced
    val view = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(pressed) {
        if(pressed && !calm) view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
    }
    val scale = animateFloatAsState(if(pressed && !calm) .955f else 1f,
        spring(dampingRatio=.72f,stiffness=650f),label="Button press")
    Button(onClick, modifier.graphicsLayer { scaleX=scale.value; scaleY=scale.value }.heightIn(min=Touch), enabled = enabled, interactionSource=source,
        shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant),
        elevation = null, contentPadding = contentPadding, content = content)
}
val DockInset = 12.dp
