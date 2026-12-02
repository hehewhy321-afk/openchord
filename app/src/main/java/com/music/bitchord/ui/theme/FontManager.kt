// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.music.bitchord.data.settings.AppFont
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.bellota_text_bold
import com.music.bitchord.sharedui.resources.bellota_text_italic
import com.music.bitchord.sharedui.resources.bellota_text_regular
import com.music.bitchord.sharedui.resources.ibm_plex_sans_italic_variable
import com.music.bitchord.sharedui.resources.ibm_plex_sans_variable
import com.music.bitchord.sharedui.resources.outfit_variable
import com.music.bitchord.sharedui.resources.space_mono_bold
import com.music.bitchord.sharedui.resources.space_mono_regular
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.Font
import java.io.File

/**
 * Manages built-in typefaces and user-imported `.ttf`/`.otf` custom fonts.
 */
object FontManager {
    private const val FONT_DIR = "custom_fonts"
    private const val MAX_FONT_BYTES = 20L * 1024L * 1024L

    sealed interface ImportResult {
        data class Success(val path: String, val name: String) : ImportResult
        data class Error(val message: String) : ImportResult
    }

    suspend fun importFont(context: Context, uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val rawName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            } ?: uri.lastPathSegment ?: "custom_font.ttf"
            val ext = rawName.substringAfterLast('.', "").lowercase()
            if (ext != "ttf" && ext != "otf") {
                return@withContext ImportResult.Error("Please select a .ttf or .otf font file.")
            }
            val dir = File(context.filesDir, FONT_DIR).apply { mkdirs() }
            val dest = File(dir, "imported_font.$ext")
            resolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_FONT_BYTES) {
                            dest.delete()
                            return@withContext ImportResult.Error("Font file exceeds 20 MB limit.")
                        }
                        output.write(buf, 0, read)
                    }
                }
            } ?: return@withContext ImportResult.Error("Could not read selected font file.")

            val verified = runCatching { Typeface.createFromFile(dest) }.getOrNull()
            if (verified == null || verified == Typeface.DEFAULT) {
                dest.delete()
                return@withContext ImportResult.Error("Invalid or unsupported font file.")
            }

            // Clean up any older alternate extension file
            dir.listFiles()?.forEach { file ->
                if (file.absolutePath != dest.absolutePath) file.delete()
            }

            val cleanName = rawName.substringBeforeLast('.').replace('_', ' ').trim().ifBlank { "Custom Font" }
            AppSettings.setCustomFont(dest.absolutePath, cleanName)
            AppSettings.setAppFont(AppFont.CUSTOM)
            ImportResult.Success(dest.absolutePath, cleanName)
        } catch (t: Throwable) {
            ImportResult.Error(t.message ?: "Failed to import font.")
        }
    }

    fun loadCustomFontFamily(path: String): FontFamily? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.isFile) return null
        val typeface = runCatching { Typeface.createFromFile(file) }.getOrNull() ?: return null
        return FontFamily(typeface)
    }
}

@Composable
fun rememberResolvedFontFamily(appFont: AppFont, customFontPath: String): FontFamily {
    val outfitW400 = Font(Res.font.outfit_variable, FontWeight.W400, variationSettings = FontVariation.Settings(FontVariation.weight(400)))
    val outfitW500 = Font(Res.font.outfit_variable, FontWeight.W500, variationSettings = FontVariation.Settings(FontVariation.weight(500)))
    val outfitW600 = Font(Res.font.outfit_variable, FontWeight.W600, variationSettings = FontVariation.Settings(FontVariation.weight(600)))
    val outfitW700 = Font(Res.font.outfit_variable, FontWeight.W700, variationSettings = FontVariation.Settings(FontVariation.weight(700)))
    val outfitW800 = Font(Res.font.outfit_variable, FontWeight.W800, variationSettings = FontVariation.Settings(FontVariation.weight(800)))

    val monoReg = Font(Res.font.space_mono_regular, FontWeight.W400)
    val monoMed = Font(Res.font.space_mono_regular, FontWeight.W500)
    val monoSemi = Font(Res.font.space_mono_bold, FontWeight.W600)
    val monoBold = Font(Res.font.space_mono_bold, FontWeight.W700)
    val monoHeavy = Font(Res.font.space_mono_bold, FontWeight.W800)

    val ibmW400 = Font(Res.font.ibm_plex_sans_variable, FontWeight.W400, variationSettings = FontVariation.Settings(FontVariation.weight(400)))
    val ibmW500 = Font(Res.font.ibm_plex_sans_variable, FontWeight.W500, variationSettings = FontVariation.Settings(FontVariation.weight(500)))
    val ibmW600 = Font(Res.font.ibm_plex_sans_variable, FontWeight.W600, variationSettings = FontVariation.Settings(FontVariation.weight(600)))
    val ibmW700 = Font(Res.font.ibm_plex_sans_variable, FontWeight.W700, variationSettings = FontVariation.Settings(FontVariation.weight(700)))
    val ibmW800 = Font(Res.font.ibm_plex_sans_variable, FontWeight.W800, variationSettings = FontVariation.Settings(FontVariation.weight(800)))
    val ibmItalic = Font(Res.font.ibm_plex_sans_italic_variable, FontWeight.W400, FontStyle.Italic)

    val bellotaReg = Font(Res.font.bellota_text_regular, FontWeight.W400)
    val bellotaMed = Font(Res.font.bellota_text_regular, FontWeight.W500)
    val bellotaSemi = Font(Res.font.bellota_text_bold, FontWeight.W600)
    val bellotaBold = Font(Res.font.bellota_text_bold, FontWeight.W700)
    val bellotaHeavy = Font(Res.font.bellota_text_bold, FontWeight.W800)
    val bellotaItalic = Font(Res.font.bellota_text_italic, FontWeight.W400, FontStyle.Italic)

    val customFamily = remember(customFontPath) { FontManager.loadCustomFontFamily(customFontPath) }

    return remember(
        appFont,
        customFamily,
        outfitW400,
        monoReg,
        ibmW400,
        bellotaReg,
    ) {
        when (appFont) {
            AppFont.DEFAULT -> SFProDisplay
            AppFont.LEGACY -> SFProDisplayLegacy
            AppFont.OUTFIT -> FontFamily(outfitW400, outfitW500, outfitW600, outfitW700, outfitW800)
            AppFont.SPACE_MONO -> FontFamily(monoReg, monoMed, monoSemi, monoBold, monoHeavy)
            AppFont.IBM_PLEX -> FontFamily(ibmW400, ibmW500, ibmW600, ibmW700, ibmW800, ibmItalic)
            AppFont.BELLOTA -> FontFamily(bellotaReg, bellotaMed, bellotaSemi, bellotaBold, bellotaHeavy, bellotaItalic)
            AppFont.SYSTEM -> FontFamily.Default
            AppFont.CUSTOM -> customFamily ?: SFProDisplay
        }
    }
}
