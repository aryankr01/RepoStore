package com.repostore.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.repostore.app.R

class Appearance(context: android.content.Context) {
    private val settings = context.getSharedPreferences("appearance",0)
    var hasTornTicket by mutableStateOf(settings.getBoolean("tornTicket", false))
        private set
    fun rememberTear() {
        hasTornTicket = true
        settings.edit().putBoolean("tornTicket", true).apply()
    }
    var calm by mutableStateOf(settings.getBoolean("calm",false))
        private set
    var systemReduced by mutableStateOf(!android.animation.ValueAnimator.areAnimatorsEnabled())
    val reduced get() = calm || systemReduced
    fun motion(value: Boolean) {
        calm = value
        settings.edit().putBoolean("calm",value).apply()
    }
}

val LocalAppearance = staticCompositionLocalOf<Appearance> { error("RepoStoreTheme required") }
@Composable
fun RepoStoreTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { Appearance(context) }
    DisposableEffect(context) {
        val observer=object:android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange:Boolean) {
                prefs.systemReduced = android.provider.Settings.Global.getFloat(context.contentResolver,
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,1f)==0f
            }
        }
        context.contentResolver.registerContentObserver(android.provider.Settings.Global.getUriFor(
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE),false,observer)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    val typography = remember {
        @OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
        fun family(resource: Int, vararg weights: Int) =
            FontFamily(weights.map {
                Font(resource, FontWeight(it),
                    variationSettings = FontVariation.Settings(FontVariation.weight(it)))
            })
        storeTypography(family(R.font.space_grotesk, 700), family(R.font.manrope, 400, 500, 600, 700))
    }
    CompositionLocalProvider(LocalAppearance provides prefs) {
        MaterialTheme(colorScheme = Night, typography = typography,
            shapes = Shapes(extraSmall = ChipShape, small = ChipShape, medium = ButtonShape,
                large = CardShape, extraLarge = CardShape)) { content() }
    }
}
