package com.superandroid.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.superandroid.core.domain.model.SuperMode
import com.superandroid.core.domain.model.ThemeMode
import com.superandroid.core.liquidglass.GlassTier
import com.superandroid.core.liquidglass.LiquidGlassCapabilities
import com.superandroid.core.liquidglass.LiquidGlassProvider

@Immutable
data class SuperColorPalette(
    val isDark: Boolean,
    val voidBase: Color,
    val nebulaDeep: Color,
    val glassTint: Color,
    val glassRaised: Color,
    val glassSpecular: Color,
    val inkPrimary: Color,
    val inkMuted: Color,
    val inkSubtle: Color,
    val successEmerald: Color,
    val warningAmber: Color,
    val dangerCoral: Color,
    val infoSky: Color,
    val smartCleanA: Color,
    val smartCleanB: Color,
    val appsA: Color,
    val appsB: Color,
    val storageA: Color,
    val storageB: Color,
    val healthA: Color,
    val healthB: Color,
) {
    val chartPalette: List<Color>
        get() = listOf(storageA, storageB, appsA, successEmerald, smartCleanB, warningAmber)

    fun accentPair(mode: SuperMode): Pair<Color, Color> =
        when (mode) {
            SuperMode.SMART_CLEAN -> smartCleanA to smartCleanB
            SuperMode.APPS -> appsA to appsB
            SuperMode.STORAGE_LENS -> storageA to storageB
            SuperMode.HEALTH -> healthA to healthB
        }
}

val ObsidianCosmicPalette =
    SuperColorPalette(
        isDark = true,
        voidBase = Color(0xFF08070F),
        nebulaDeep = Color(0xFF0E0C1A),
        glassTint = Color(0xFF110F1F),
        glassRaised = Color(0xFF241F3D),
        glassSpecular = Color(0xFFFFFFFF),
        inkPrimary = Color(0xFFF6F7FF),
        inkMuted = Color(0xFFA6AAC8),
        inkSubtle = Color(0xFF727696),
        successEmerald = Color(0xFF26D498),
        warningAmber = Color(0xFFFBB040),
        dangerCoral = Color(0xFFF87185),
        infoSky = Color(0xFF38BDF8),
        smartCleanA = Color(0xFFB058FC),
        smartCleanB = Color(0xFFEC4EAE),
        appsA = Color(0xFF5C7CFA),
        appsB = Color(0xFF9262FF),
        storageA = Color(0xFF26D4EC),
        storageB = Color(0xFFC074FC),
        healthA = Color(0xFF38BDF8),
        healthB = Color(0xFF26D498),
    )

val PorcelainCrystalPalette =
    SuperColorPalette(
        isDark = false,
        voidBase = Color(0xFFF4F5FB),
        nebulaDeep = Color(0xFFEAEBF6),
        glassTint = Color(0xFFFFFFFF),
        glassRaised = Color(0xFFEBEDF9),
        glassSpecular = Color(0xFFFFFFFF),
        inkPrimary = Color(0xFF121324),
        inkMuted = Color(0xFF5A5F7D),
        inkSubtle = Color(0xFF7A809E),
        successEmerald = Color(0xFF0E9F6E),
        warningAmber = Color(0xFFD97706),
        dangerCoral = Color(0xFFE11D48),
        infoSky = Color(0xFF0284C7),
        smartCleanA = Color(0xFF9333EA),
        smartCleanB = Color(0xFFDB2777),
        appsA = Color(0xFF4F46E5),
        appsB = Color(0xFF7C3AED),
        storageA = Color(0xFF0891B2),
        storageB = Color(0xFF9333EA),
        healthA = Color(0xFF0284C7),
        healthB = Color(0xFF059669),
    )

val LocalSuperColors = staticCompositionLocalOf { ObsidianCosmicPalette }

/**
 * Typography scale with explicit tabular numeral helper (`tnum`) for all byte/counter/temp readouts.
 */
object SuperTextStyles {
    const val TabularFeature = "tnum"

    val Hero =
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            letterSpacing = (-0.5).sp,
        )
    val Title =
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.25).sp,
        )
    val Heading =
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp,
        )
    val Body =
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
    val BodyMedium = Body.copy(fontWeight = FontWeight.Medium)
    val Eyebrow =
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 1.1.sp,
        )
    val Micro =
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
        )
    val MetricValue =
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            fontFeatureSettings = TabularFeature,
        )
    val Odometer =
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 32.sp,
            lineHeight = 38.sp,
            fontFeatureSettings = TabularFeature,
        )
}

private val SuperMaterialTypography =
    Typography(
        displaySmall = SuperTextStyles.Hero,
        headlineSmall = SuperTextStyles.Title,
        titleMedium = SuperTextStyles.Heading,
        bodyMedium = SuperTextStyles.Body,
        labelSmall = SuperTextStyles.Eyebrow,
    )

@Composable
fun SuperTheme(
    themeMode: ThemeMode = ThemeMode.DARK_OBSIDIAN,
    activeMode: SuperMode = SuperMode.SMART_CLEAN,
    glassTier: GlassTier = GlassTier.AUTO,
    highContrastManual: Boolean = false,
    materialYouHarmony: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isDark =
        when (themeMode) {
            ThemeMode.DARK_OBSIDIAN -> true
            ThemeMode.LIGHT_PORCELAIN -> false
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
        }
    val basePalette = if (isDark) ObsidianCosmicPalette else PorcelainCrystalPalette
    val palette =
        if (materialYouHarmony && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val dynamicScheme =
                if (isDark) {
                    androidx.compose.material3.dynamicDarkColorScheme(context)
                } else {
                    androidx.compose.material3.dynamicLightColorScheme(context)
                }
            basePalette.copy(
                smartCleanA = androidx.compose.ui.graphics.lerp(basePalette.smartCleanA, dynamicScheme.primary, 0.35f),
                appsA = androidx.compose.ui.graphics.lerp(basePalette.appsA, dynamicScheme.primary, 0.30f),
                storageA = androidx.compose.ui.graphics.lerp(basePalette.storageA, dynamicScheme.tertiary, 0.30f),
                healthA = androidx.compose.ui.graphics.lerp(basePalette.healthA, dynamicScheme.primary, 0.25f),
            )
        } else {
            basePalette
        }

    val env =
        LiquidGlassCapabilities.resolve(
            context = context,
            preferredTier = glassTier,
            manualHighContrast = highContrastManual,
        )

    val (accentA, _) = palette.accentPair(activeMode)
    val materialScheme =
        if (isDark) {
            darkColorScheme(
                primary = accentA,
                background = palette.voidBase,
                surface = palette.glassTint,
                onPrimary = Color.White,
                onBackground = palette.inkPrimary,
                onSurface = palette.inkPrimary,
                error = palette.dangerCoral,
            )
        } else {
            lightColorScheme(
                primary = accentA,
                background = palette.voidBase,
                surface = palette.glassTint,
                onPrimary = Color.White,
                onBackground = palette.inkPrimary,
                onSurface = palette.inkPrimary,
                error = palette.dangerCoral,
            )
        }

    CompositionLocalProvider(LocalSuperColors provides palette) {
        LiquidGlassProvider(
            environment = env,
            accentColor = accentA,
        ) {
            MaterialTheme(
                colorScheme = materialScheme,
                typography = SuperMaterialTypography,
                content = content,
            )
        }
    }
}
