package com.simorgh.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.simorgh.R

val appFontFamily =
  FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_extralight, FontWeight.ExtraLight),
    Font(R.font.vazirmatn_light, FontWeight.Light),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_semibold, FontWeight.SemiBold),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
    Font(R.font.vazirmatn_extrabold, FontWeight.ExtraBold),
    Font(R.font.vazirmatn_black, FontWeight.Black),
  )

val baseline = Typography()

val AppTypography =
  Typography(
    displayLarge = baseline.displayLarge.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
    displayMedium = baseline.displayMedium.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
    displaySmall = baseline.displaySmall.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
    headlineLarge = baseline.headlineLarge.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
    headlineMedium = baseline.headlineMedium.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
    headlineSmall = baseline.headlineSmall.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
    titleLarge = baseline.titleLarge.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
    titleMedium = baseline.titleMedium.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
    titleSmall = baseline.titleSmall.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
    bodyLarge = baseline.bodyLarge.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
    bodyMedium = baseline.bodyMedium.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
    bodySmall = baseline.bodySmall.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
    labelLarge = baseline.labelLarge.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
    labelMedium = baseline.labelMedium.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
    labelSmall = baseline.labelSmall.copy(fontFamily = appFontFamily, letterSpacing = 0.sp),
  )

val titleMediumNarrow =
  baseline.titleMedium.copy(fontFamily = appFontFamily, letterSpacing = 0.0.sp)

val titleSmaller =
  baseline.titleSmall.copy(
    fontFamily = appFontFamily,
    fontSize = 12.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = 0.sp,
  )

val labelSmallNarrow = baseline.labelSmall.copy(fontFamily = appFontFamily, letterSpacing = 0.0.sp)

val labelSmallNarrowMedium =
  baseline.labelSmall.copy(
    fontFamily = appFontFamily,
    fontWeight = FontWeight.Medium,
    letterSpacing = 0.0.sp,
  )

val bodySmallNarrow = baseline.bodySmall.copy(fontFamily = appFontFamily, letterSpacing = 0.0.sp)

val bodySmallMediumNarrow =
  baseline.bodySmall.copy(fontFamily = appFontFamily, letterSpacing = 0.0.sp, fontSize = 14.sp)

val bodySmallMediumNarrowBold =
  baseline.bodySmall.copy(
    fontFamily = appFontFamily,
    letterSpacing = 0.0.sp,
    fontSize = 14.sp,
    fontWeight = FontWeight.Bold,
  )

val homePageTitleStyle =
  baseline.displayMedium.copy(
    fontFamily = appFontFamily,
    fontSize = 40.sp,
    lineHeight = 52.sp,
    letterSpacing = 0.sp,
    fontWeight = FontWeight.ExtraBold,
  )

val bodyLargeNarrow = baseline.bodyLarge.copy(fontFamily = appFontFamily, letterSpacing = 0.sp)
val bodyMediumMedium = baseline.bodyMedium.copy(fontFamily = appFontFamily, fontWeight = FontWeight.Medium, letterSpacing = 0.sp)

val headlineLargeMedium = baseline.headlineLarge.copy(fontFamily = appFontFamily, fontWeight = FontWeight.Medium, letterSpacing = 0.sp)

val emptyStateTitle = baseline.headlineSmall.copy(fontFamily = appFontFamily, fontSize = 37.sp, lineHeight = 50.sp, letterSpacing = 0.sp)
val emptyStateContent = baseline.headlineSmall.copy(fontFamily = appFontFamily, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.sp)


