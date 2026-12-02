// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.bellota_text_bold
import com.music.bitchord.sharedui.resources.bellota_text_bold_italic
import com.music.bitchord.sharedui.resources.bellota_text_italic
import com.music.bitchord.sharedui.resources.bellota_text_regular
import com.music.bitchord.sharedui.resources.dseg7_classic_bold
import com.music.bitchord.sharedui.resources.dseg7_classic_bold_italic
import com.music.bitchord.sharedui.resources.dseg7_classic_italic
import com.music.bitchord.sharedui.resources.dseg7_classic_regular
import com.music.bitchord.sharedui.resources.ibm_plex_sans_italic_variable
import com.music.bitchord.sharedui.resources.ibm_plex_sans_variable
import com.music.bitchord.sharedui.resources.outfit_variable
import com.music.bitchord.sharedui.resources.space_mono_bold
import com.music.bitchord.sharedui.resources.space_mono_regular
import org.jetbrains.compose.resources.Font

/** Bundled SIL OFL 1.1 font families matching OpenDeck's `DeckTypography`. */
@Immutable
internal class OpenDeckFonts(
    val wordmark: FontFamily,
    val mono: FontFamily,
    val sans: FontFamily,
    val handwriting: FontFamily,
    val sevenSeg: FontFamily,
) {
    fun wordmarkStyle(
        color: Color,
        fontSize: TextUnit = 38.sp,
        letterSpacing: TextUnit = (-1.4).sp,
    ): TextStyle = TextStyle(
        fontFamily = wordmark,
        fontWeight = FontWeight.ExtraBold,
        fontSize = fontSize,
        lineHeight = fontSize,
        letterSpacing = letterSpacing,
        color = color,
    )

    fun monoChip(
        size: TextUnit = 10.5.sp,
        color: Color = Color.White,
        letterSpacing: TextUnit = 1.1.sp,
        weight: FontWeight = FontWeight.Bold,
    ): TextStyle = TextStyle(
        fontFamily = mono,
        fontWeight = weight,
        fontSize = size,
        letterSpacing = letterSpacing,
        color = color,
    )

    fun uiBody(
        size: TextUnit = 14.sp,
        color: Color = Color(0xFF1E1B18),
        weight: FontWeight = FontWeight.Medium,
        italic: Boolean = false,
    ): TextStyle = TextStyle(
        fontFamily = sans,
        fontWeight = weight,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontSize = size,
        color = color,
    )

    fun handwriting(
        size: TextUnit = 18.sp,
        color: Color = Color(0xFF1E1B18),
        weight: FontWeight = FontWeight.Bold,
    ): TextStyle = TextStyle(
        fontFamily = handwriting,
        fontStyle = FontStyle.Italic,
        fontWeight = weight,
        fontSize = size,
        lineHeight = (size.value * 1.18f).sp,
        color = color,
    )

    fun sevenSeg(
        size: TextUnit = 21.sp,
        color: Color = Color(0xFF38F0D0),
    ): TextStyle = TextStyle(
        fontFamily = sevenSeg,
        fontStyle = FontStyle.Italic,
        fontWeight = FontWeight.Bold,
        fontSize = size,
        lineHeight = size,
        letterSpacing = 0.6.sp,
        color = color,
    )
}

@Composable
internal fun rememberOpenDeckFonts(): OpenDeckFonts {
    val outfitExtraBold = Font(
        Res.font.outfit_variable,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800)),
    )
    val outfitBold = Font(
        Res.font.outfit_variable,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    )
    val spaceMonoRegular = Font(Res.font.space_mono_regular, weight = FontWeight.Normal)
    val spaceMonoBold = Font(Res.font.space_mono_bold, weight = FontWeight.Bold)
    val ibmRegular = Font(
        Res.font.ibm_plex_sans_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    )
    val ibmMedium = Font(
        Res.font.ibm_plex_sans_variable,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    )
    val ibmSemiBold = Font(
        Res.font.ibm_plex_sans_variable,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    )
    val ibmBold = Font(
        Res.font.ibm_plex_sans_variable,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    )
    val ibmItalic = Font(Res.font.ibm_plex_sans_italic_variable, weight = FontWeight.Normal, style = FontStyle.Italic)
    val bellotaRegular = Font(Res.font.bellota_text_regular, weight = FontWeight.Normal)
    val bellotaItalic = Font(Res.font.bellota_text_italic, weight = FontWeight.Normal, style = FontStyle.Italic)
    val bellotaBold = Font(Res.font.bellota_text_bold, weight = FontWeight.Bold)
    val bellotaBoldItalic = Font(Res.font.bellota_text_bold_italic, weight = FontWeight.Bold, style = FontStyle.Italic)
    val dsegRegular = Font(Res.font.dseg7_classic_regular, weight = FontWeight.Normal)
    val dsegItalic = Font(Res.font.dseg7_classic_italic, weight = FontWeight.Normal, style = FontStyle.Italic)
    val dsegBold = Font(Res.font.dseg7_classic_bold, weight = FontWeight.Bold)
    val dsegBoldItalic = Font(Res.font.dseg7_classic_bold_italic, weight = FontWeight.Bold, style = FontStyle.Italic)

    return remember(
        outfitExtraBold,
        spaceMonoRegular,
        spaceMonoBold,
        ibmRegular,
        bellotaBoldItalic,
        dsegBoldItalic,
    ) {
        OpenDeckFonts(
            wordmark = FontFamily(outfitExtraBold, outfitBold),
            mono = FontFamily(spaceMonoRegular, spaceMonoBold),
            sans = FontFamily(ibmRegular, ibmMedium, ibmSemiBold, ibmBold, ibmItalic),
            handwriting = FontFamily(bellotaRegular, bellotaItalic, bellotaBold, bellotaBoldItalic),
            sevenSeg = FontFamily(dsegRegular, dsegItalic, dsegBold, dsegBoldItalic),
        )
    }
}
