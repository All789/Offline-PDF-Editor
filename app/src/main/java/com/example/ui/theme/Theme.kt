package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
  primary = LuminousCoral,
  onPrimary = Color(0xFF061E36),
  primaryContainer = LuminousCoralContainer,
  onPrimaryContainer = OnLuminousCoralContainer,
  secondary = SkyCobalt,
  onSecondary = Color(0xFF12143B),
  secondaryContainer = SkyCobaltContainer,
  onSecondaryContainer = OnSkyCobaltContainer,
  tertiary = MintSage,
  onTertiary = Color(0xFF052412),
  tertiaryContainer = MintSageContainer,
  onTertiaryContainer = OnMintSageContainer,
  background = GraphiteCanvas,
  onBackground = GraphiteText,
  surface = GraphiteCard,
  onSurface = GraphiteText,
  surfaceVariant = GraphiteElevated,
  onSurfaceVariant = GraphiteTextMuted,
  outline = GraphiteHairline,
  outlineVariant = Color(0xFF232732),
)

private val LightColorScheme = lightColorScheme(
  primary = StudioVermilion,
  onPrimary = Color.White,
  primaryContainer = StudioVermilionContainer,
  onPrimaryContainer = StudioOnVermilionContainer,
  secondary = StudioCobalt,
  onSecondary = Color.White,
  secondaryContainer = StudioCobaltContainer,
  onSecondaryContainer = StudioOnCobaltContainer,
  tertiary = StudioSage,
  onTertiary = Color.White,
  tertiaryContainer = StudioSageContainer,
  onTertiaryContainer = StudioOnSageContainer,
  background = StudioPaper,
  onBackground = StudioInk,
  surface = StudioWhite,
  onSurface = StudioInk,
  surfaceVariant = StudioStone,
  onSurfaceVariant = StudioInkMuted,
  outline = StudioHairline,
  outlineVariant = StudioStoneDeep,
)

val StudioShapes = Shapes(
  extraSmall = RoundedCornerShape(4.dp),
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(12.dp),
  large = RoundedCornerShape(16.dp),
  extraLarge = RoundedCornerShape(22.dp),
)

@Composable
fun OfflinePdfEditorTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = AppTypography,
    shapes = StudioShapes,
    content = content,
  )
}
