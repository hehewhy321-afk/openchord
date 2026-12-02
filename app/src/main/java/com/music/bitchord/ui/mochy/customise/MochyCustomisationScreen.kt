// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.mochy.customise

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.music.bitchord.AppIcon
import com.music.bitchord.R
import com.music.bitchord.data.appearance.HomeStyle
import com.music.bitchord.data.appearance.PlaylistStyle
import com.music.bitchord.data.settings.AppFont
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.mochy.LabBackButton
import com.music.bitchord.ui.mochy.LabColors
import com.music.bitchord.ui.mochy.MochyStrings
import com.music.bitchord.ui.mochy.bleedHorizontally
import com.music.bitchord.ui.mochy.damageBoundary
import com.music.bitchord.ui.mochy.mochyFontFamily
import com.music.bitchord.ui.mochy.pressBounce
import com.music.bitchord.ui.theme.FontManager
import com.music.bitchord.ui.theme.rememberResolvedFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val PageMaxWidth = 680.dp
private val LandscapePageMaxWidth = 1080.dp

private enum class CustomiseSection(val title: String, val words: String) {
    ICONS(MochyStrings.ICONS_TITLE, "icon icons app launcher home screen monochrome liquid glass neon transparent"),
    FONT(MochyStrings.FONT_TITLE, "font typeface ttf otf import system heading subheading outfit mono ibm bellota"),
    ROUNDING(MochyStrings.COVER_ROUNDING, "cover rounding corner radius square rounded art"),
    PLAYLIST(MochyStrings.PLAYLIST_STYLES, "playlist styles flow classic minimal header"),
    PLAYER(MochyStrings.PLAYER_STYLES, "player styles turntable ipod poster timeline lyrics bedside deck"),
    HOME(MochyStrings.HOME_STYLES, "home styles hero listen now hop in"),
    BLUR(MochyStrings.BLUR, "blur glass frosted progressive quality strength px"),
    ELEMENT_BLUR(MochyStrings.ELEMENT_BLUR, "element blur lyrics zoom focus menus"),
    ANIMATION(MochyStrings.ANIMATION, "animation speed motion transitions off faster slower"),
    LYRICS(MochyStrings.LYRICS_ANIMATION, "lyrics animation motion wave glow blur tint"),
    TOP_BAR(MochyStrings.TOP_BAR, "top bar status bar player clock battery hide"),
    BOTTOM_BAR(MochyStrings.BOTTOM_BAR, "bottom bar navigation bar gesture handle back home hide"),
    GESTURE(MochyStrings.GESTURE, "gesture swipe left right slide songs player close down");

    val available: Boolean get() = this != ICONS || Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    fun matches(query: String): Boolean {
        val parts = query.trim().lowercase().split(' ').filter { it.isNotBlank() }
        if (parts.isEmpty()) return true
        val haystack = "$title $words".lowercase()
        return parts.all { it in haystack }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MochyCustomisationScreen(
    onBack: () -> Unit,
    onOpenPlayerAppearanceStudio: () -> Unit,
    onOpenFontChoice: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(),
) {
    var query by rememberSaveable { mutableStateOf("") }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = contentPadding.calculateBottomPadding()
    val direction = LocalLayoutDirection.current
    val sideInsets = WindowInsets.navigationBarsIgnoringVisibility.union(WindowInsets.displayCutout).asPaddingValues()
    val startInset = sideInsets.calculateStartPadding(direction)
    val endInset = sideInsets.calculateEndPadding(direction)
    val shown = CustomiseSection.entries.filter { it.available && it.matches(query) }
    val scroll = rememberScrollState()
    val fontFamily = mochyFontFamily()
    val pageTitleStyle = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.04).em,
    )

    BoxWithConstraints(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .verticalScroll(scroll),
    ) {
        val landscape = maxWidth > maxHeight && maxWidth >= 600.dp
        Column(
            modifier = Modifier
                .widthIn(max = if (landscape) LandscapePageMaxWidth else PageMaxWidth)
                .fillMaxWidth()
                .padding(
                    start = startInset + CustomisePageMargin,
                    end = endInset + CustomisePageMargin,
                    top = statusTop + if (landscape) 12.dp else 18.dp,
                    bottom = bottomInset + 32.dp,
                ),
        ) {
            if (landscape) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    LabBackButton(onBack = onBack)
                    Text(
                        text = MochyStrings.CUSTOMISE_TITLE,
                        style = pageTitleStyle.copy(fontSize = 26.sp, lineHeight = 30.sp),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.widthIn(max = 320.dp).fillMaxWidth()) {
                        MochySearchBar(query = query, onQueryChange = { query = it })
                    }
                }
                Spacer(Modifier.height(16.dp))
            } else {
                LabBackButton(onBack = onBack)
                Spacer(Modifier.height(14.dp))
                Text(text = MochyStrings.CUSTOMISE_TITLE, style = pageTitleStyle, color = Color.White)
                Spacer(Modifier.height(16.dp))
                MochySearchBar(query = query, onQueryChange = { query = it })
                Spacer(Modifier.height(18.dp))
            }

            if (shown.isEmpty()) {
                Text(
                    text = String.format(MochyStrings.CUSTOMISE_NOTHING_MATCHES, query),
                    fontFamily = fontFamily,
                    fontSize = 15.sp,
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                )
            } else if (landscape && shown.size > 1) {
                val left = shown.filterIndexed { index, _ -> index % 2 == 0 }
                val right = shown.filterIndexed { index, _ -> index % 2 == 1 }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.weight(1f)) {
                        left.forEachIndexed { index, section ->
                            if (index > 0) SectionRule()
                            CustomiseSectionContent(section, bleedPager = false, onOpenPlayerAppearanceStudio = onOpenPlayerAppearanceStudio, onOpenFontChoice = onOpenFontChoice)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        right.forEachIndexed { index, section ->
                            if (index > 0) SectionRule()
                            CustomiseSectionContent(section, bleedPager = false, onOpenPlayerAppearanceStudio = onOpenPlayerAppearanceStudio, onOpenFontChoice = onOpenFontChoice)
                        }
                    }
                }
            } else {
                shown.forEachIndexed { index, section ->
                    if (index > 0) SectionRule()
                    CustomiseSectionContent(section, bleedPager = true, onOpenPlayerAppearanceStudio = onOpenPlayerAppearanceStudio, onOpenFontChoice = onOpenFontChoice)
                }
            }
        }
    }
}

@Composable
private fun CustomiseSectionContent(
    section: CustomiseSection,
    bleedPager: Boolean,
    onOpenPlayerAppearanceStudio: () -> Unit,
    onOpenFontChoice: () -> Unit,
) {
    val pagerBleed = if (bleedPager) Modifier.bleedHorizontally(CustomisePageMargin) else Modifier
    val coverRadiusDp by AppSettings.coverCornerRadiusDp.collectAsState()
    val playlistStyle by AppSettings.playlistStyle.collectAsState()
    val homeStyle by AppSettings.homeStyle.collectAsState()
    val playerLayout by AppSettings.playerDeckLayout.collectAsState()

    when (section) {
        CustomiseSection.ICONS -> IconsSection()
        CustomiseSection.FONT -> FontSection(onOpenFontChoice = onOpenFontChoice)
        CustomiseSection.ROUNDING -> CoverRoundingSection(
            radiusPx = coverRadiusDp,
            onRadiusChange = AppSettings::setCoverCornerRadiusDp,
        )
        CustomiseSection.PLAYLIST -> StylePagerSection(
            category = MochyStrings.PLAYLIST_STYLES,
            styles = PlaylistStyle.entries,
            selected = playlistStyle,
            nameOf = { it.displayName },
            onSelect = AppSettings::setPlaylistStyle,
            modifier = pagerBleed,
        ) { PlaylistStylePreview(style = it, coverRadius = coverRadiusDp.dp) }
        CustomiseSection.PLAYER -> PlayerStyleCard(
            selected = playerLayout,
            onOpenEditor = onOpenPlayerAppearanceStudio,
        )
        CustomiseSection.HOME -> StylePagerSection(
            category = MochyStrings.HOME_STYLES,
            styles = HomeStyle.entries,
            selected = homeStyle,
            nameOf = { it.displayName },
            onSelect = AppSettings::setHomeStyle,
            modifier = pagerBleed,
        ) { HomeStylePreview(style = it, coverRadius = coverRadiusDp.dp) }
        CustomiseSection.BLUR -> BlurSection()
        CustomiseSection.ELEMENT_BLUR -> ElementBlurSection()
        CustomiseSection.ANIMATION -> AnimationSection()
        CustomiseSection.LYRICS -> LyricsStyleSection(modifier = pagerBleed)
        CustomiseSection.TOP_BAR -> TopBarSection()
        CustomiseSection.BOTTOM_BAR -> BottomBarSection()
        CustomiseSection.GESTURE -> GestureSection()
    }
}

@Composable
private fun MochySearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    val fontFamily = mochyFontFamily()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(LabColors.Card)
            .padding(horizontal = 14.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.mochy_search),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.45f),
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = MochyStrings.CUSTOMISE_SEARCH_HINT,
                    fontFamily = fontFamily,
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.4f),
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = 14.sp,
                    color = Color.White,
                ),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                painter = painterResource(R.drawable.mochy_close),
                contentDescription = "Clear",
                tint = Color.White.copy(alpha = 0.55f),
                modifier = Modifier
                    .size(20.dp)
                    .clickable { onQueryChange("") },
            )
        }
    }
}

private data class SpecimenLook(
    val family: FontFamily,
    val weight: FontWeight = FontWeight.Bold,
    val style: FontStyle = FontStyle.Normal,
)

@Composable
private fun FontSection(onOpenFontChoice: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appFont by AppSettings.appFont.collectAsState()
    val customFontName by AppSettings.customFontName.collectAsState()
    val customFontPath by AppSettings.customFontPath.collectAsState()
    val activeFamily = rememberResolvedFontFamily(appFont, customFontPath.orEmpty())
    val interaction = remember { MutableInteractionSource() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                when (val result = FontManager.importFont(context, uri)) {
                    is FontManager.ImportResult.Success ->
                        Toast.makeText(context, "Loaded ${result.name}", Toast.LENGTH_SHORT).show()
                    is FontManager.ImportResult.Error ->
                        Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val summary = when (appFont) {
        AppFont.CUSTOM -> customFontName?.let { String.format(MochyStrings.FONT_CUSTOM_SUMMARY, it) } ?: "Custom font"
        AppFont.DEFAULT -> "SF Pro Rounded"
        AppFont.LEGACY -> "Legacy geometric"
        AppFont.OUTFIT -> "Outfit"
        AppFont.SPACE_MONO -> "Space Mono"
        AppFont.IBM_PLEX -> "IBM Plex Sans"
        AppFont.BELLOTA -> "Bellota"
        AppFont.SYSTEM -> "System"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressBounce(interaction, pressedScale = 0.98f)
            .clip(CardShape)
            .background(LabColors.Card)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onOpenFontChoice)
            .padding(horizontal = CardTextInset, vertical = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedFontSpecimen(activeFamily = activeFamily)
            Spacer(Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = MochyStrings.FONT_OPEN_CUSTOMIZER,
                    style = cardLabelStyle().copy(fontSize = 16.sp, lineHeight = 20.sp),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = summary,
                    style = captionStyle().copy(fontSize = 12.sp),
                    color = Color.White.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.mochy_chevron_right),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(LabColors.Row)
                .clickable { picker.launch(arrayOf("*/*")) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                text = "Import .TTF / .OTF font file",
                style = captionStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.88f),
            )
        }
    }
}

@Composable
private fun AnimatedFontSpecimen(activeFamily: FontFamily) {
    val specimens = remember(activeFamily) {
        listOf(
            SpecimenLook(activeFamily, FontWeight.Bold, FontStyle.Normal),
            SpecimenLook(FontFamily.Serif, FontWeight.Bold, FontStyle.Italic),
            SpecimenLook(FontFamily.Monospace, FontWeight.Normal, FontStyle.Normal),
            SpecimenLook(FontFamily.SansSerif, FontWeight.Light, FontStyle.Normal),
        )
    }
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(1800)
            step = (step + 1) % specimens.size
        }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(LabColors.Row)
            .damageBoundary(),
    ) {
        AnimatedContent(
            targetState = specimens[step],
            transitionSpec = {
                (slideInVertically(tween(260)) { it / 2 } + fadeIn(tween(260))) togetherWith
                    (slideOutVertically(tween(220)) { -it / 2 } + fadeOut(tween(220)))
            },
            label = "fontSpecimen",
        ) { spec ->
            Text(
                text = "Aa",
                fontFamily = spec.family,
                fontWeight = spec.weight,
                fontStyle = spec.style,
                fontSize = 24.sp,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun IconsSection() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var picked by remember { mutableStateOf(AppIcon.current(context)) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (expanded) 180f else 0f, tween(260), label = "iconsChevron")
    val interaction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(LabColors.Card)
            .padding(top = CardTextInset, bottom = 20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = interaction, indication = null) { expanded = !expanded }
                .padding(horizontal = CardTextInset),
        ) {
            Text(
                text = MochyStrings.ICONS_TITLE,
                style = cardLabelStyle(),
                color = Color.White.copy(alpha = 0.9f),
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(icon = picked, picked = true, onClick = { expanded = !expanded })
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(picked.labelRes),
                        style = cardLabelStyle(),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (expanded) "Tap any icon to apply" else "OpenChord Launcher Pack",
                        style = captionStyle(),
                        color = Color.White.copy(alpha = 0.5f),
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f)),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.mochy_expand_more),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = turn },
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
        ) {
            Column(Modifier.padding(top = 18.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = CardTextInset),
                ) {
                    AppIcon.entries.forEach { entry ->
                        IconTile(
                            icon = entry,
                            picked = entry == picked,
                            onClick = {
                                if (entry != picked) {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    picked = entry
                                    AppIcon.apply(context.applicationContext, entry)
                                }
                            },
                        )
                    }
                }
                Text(
                    text = MochyStrings.ICONS_CAPTION,
                    style = captionStyle(),
                    color = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.padding(start = CardTextInset, end = CardTextInset, top = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun IconTile(
    icon: AppIcon,
    picked: Boolean,
    onClick: () -> Unit,
) {
    val tileShape = RoundedCornerShape(18.dp)
    val preview = icon.previewRes
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(66.dp)
            .clip(tileShape)
            .background(Color(0xFF28282B))
            .border(
                width = if (picked) 2.dp else 1.dp,
                color = if (picked) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.12f),
                shape = tileShape,
            )
            .clickable(onClick = onClick),
    ) {
        if (preview == null) {
            AndroidView(
                factory = { ctx ->
                    android.widget.ImageView(ctx).apply {
                        scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                        setImageResource(icon.iconRes)
                    }
                },
                update = { view ->
                    view.setImageResource(icon.iconRes)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .clip(tileShape),
            )
        } else {
            Image(
                painter = painterResource(preview),
                contentDescription = stringResource(icon.labelRes),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.5f),
            )
        }
    }
}

@Composable
private fun SectionRule() {
    HorizontalDivider(
        thickness = 1.dp,
        color = Color.White.copy(alpha = 0.1f),
        modifier = Modifier.padding(top = 18.dp, bottom = 20.dp),
    )
}
