package com.file.manager.v2.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFirst
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.anim.folmeSpring
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTopBar(
    title: String,
    scrollBehavior: ScrollBehavior,
    modifier: Modifier = Modifier,
    largeTitle: String = title,
    subtitle: String = "",
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {}
) {
    val state = scrollBehavior.state
    val titlePadding = TopAppBarDefaults.TitlePadding
    val scrolledOffset = remember(scrollBehavior) { { state.heightOffset } }
    val largeTitleAlpha = remember(scrollBehavior) { { 1f - (state.collapsedFraction * 3f).coerceIn(0f, 1f) } }
    val updateHeightOffsetLimit = remember(scrollBehavior) {
        { height: Int ->
            val limit = -height.toFloat()
            if (state.heightOffsetLimit != limit) state.heightOffsetLimit = limit
        }
    }
    val smallVisible by remember(scrollBehavior) { derivedStateOf { state.collapsedFraction * 3f >= 1f } }
    val smallAlpha = remember { Animatable(if (smallVisible) 1f else 0f) }
    val smallShift = remember { Animatable(if (smallVisible) 0f else 20f) }

    LaunchedEffect(smallVisible) {
        if (smallVisible) {
            val spec = folmeSpring<Float>(damping = 1.0f, response = 0.3f)
            launch { smallAlpha.animateTo(1f, spec) }
            launch { smallShift.animateTo(0f, spec) }
        } else {
            val spec = folmeSpring<Float>(damping = 1.0f, response = 0.15f)
            launch { smallAlpha.animateTo(0f, spec) }
            launch { smallShift.animateTo(20f, spec) }
        }
    }

    val titleColor by animateColorAsState(MiuixTheme.colorScheme.onSurface, tween(50))
    val summaryColor by animateColorAsState(MiuixTheme.colorScheme.onSurfaceVariantSummary, tween(50))

    Layout(
        {
            Box(Modifier.layoutId("navigationIcon").padding(start = TopAppBarDefaults.NavigationIconPadding)) {
                navigationIcon()
            }
            Box(
                Modifier
                    .layoutId("title")
                    .graphicsLayer {
                        alpha = smallAlpha.value
                        translationY = smallShift.value
                    }
            ) {
                Text(
                    text = title,
                    color = titleColor,
                    fontSize = MiuixTheme.textStyles.title3.fontSize,
                    fontWeight = FontWeight.Medium,
                    softWrap = false,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                )
            }
            Box(Modifier.layoutId("actionIcons").padding(end = TopAppBarDefaults.ActionIconPadding)) {
                Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, content = actions)
            }
            Box(
                Modifier
                    .layoutId("largeTitle")
                    .padding(top = TopAppBarDefaults.CollapsedHeight)
                    .padding(horizontal = titlePadding)
                    .graphicsLayer { alpha = largeTitleAlpha() }
            ) {
                Column(
                    Modifier
                        .offset { IntOffset(0, scrolledOffset().fastRoundToInt()) }
                        .onSizeChanged { updateHeightOffsetLimit(it.height) }
                ) {
                    Text(
                        text = largeTitle,
                        color = titleColor,
                        fontSize = MiuixTheme.textStyles.title1.fontSize,
                        fontWeight = FontWeight.Normal,
                        softWrap = false,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                    )
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
                            color = summaryColor,
                            style = MiuixTheme.textStyles.body2,
                            softWrap = false,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (subtitle.isNotEmpty()) {
                Box(
                    Modifier
                        .layoutId("smallSubtitle")
                        .graphicsLayer {
                            alpha = smallAlpha.value
                            translationY = smallShift.value
                        }
                ) {
                    Text(
                        text = subtitle,
                        color = summaryColor,
                        style = MiuixTheme.textStyles.body2,
                        softWrap = false,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(Modifier.layoutId("bottomContent")) { bottomContent() }
        },
        modifier = modifier
            .background(MiuixTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
            .clipToBounds()
            .pointerInput(Unit) { detectTapGestures { } }
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val navigation = measurables.fastFirst { it.layoutId == "navigationIcon" }.measure(loose)
        val actionIcons = measurables.fastFirst { it.layoutId == "actionIcons" }.measure(loose)
        val edge = 4.dp.roundToPx()
        val gap = if (navigation.width == 0) titlePadding.roundToPx() else edge
        val titleWidth = (constraints.maxWidth - navigation.width - gap - actionIcons.width - edge).coerceAtLeast(0)
        val titleBox = loose.copy(maxWidth = titleWidth)
        val titleItem = measurables.fastFirst { it.layoutId == "title" }.measure(titleBox)
        val large = measurables.fastFirst { it.layoutId == "largeTitle" }
            .measure(loose.copy(maxHeight = Constraints.Infinity))
        val smallSubtitle = measurables.firstOrNull { it.layoutId == "smallSubtitle" }?.measure(titleBox)
        val bottom = measurables.fastFirst { it.layoutId == "bottomContent" }.measure(loose)

        val collapsedHeight = TopAppBarDefaults.CollapsedHeight.roundToPx()
        val expansion = (large.height - collapsedHeight).coerceAtLeast(0)
        val barHeight = if (expansion > 0) {
            val offset = scrolledOffset()
            val fraction = if (offset.isNaN()) 0f else (abs(offset) / expansion.toFloat()).coerceIn(0f, 1f)
            lerp(collapsedHeight, collapsedHeight + expansion, 1f - fraction)
        } else {
            collapsedHeight
        }
        val center = collapsedHeight / 2
        val subtitleBottom = center + titleItem.height / 2 + (smallSubtitle?.height ?: 0)
        val bottomPadding = if (smallSubtitle != null) {
            TopAppBarDefaults.SubtitleBottomPadding.roundToPx()
        } else {
            TopAppBarDefaults.LargeTitleBottomPadding.roundToPx()
        }
        val contentTop = maxOf(barHeight + bottomPadding, subtitleBottom + bottomPadding)

        layout(constraints.maxWidth, contentTop + bottom.height) {
            navigation.placeRelative(0, center - navigation.height / 2)
            titleItem.placeRelative(navigation.width + gap, center - titleItem.height / 2)
            smallSubtitle?.placeRelative(navigation.width + gap, center + titleItem.height / 2)
            actionIcons.placeRelative(constraints.maxWidth - actionIcons.width, center - actionIcons.height / 2)
            large.placeRelative(0, 0)
            bottom.placeRelative(0, contentTop)
        }
    }
}
