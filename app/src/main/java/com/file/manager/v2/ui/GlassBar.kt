package com.file.manager.v2.ui

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

data class BarItem(val icon: ImageVector, val label: String, val selected: Boolean, val onClick: () -> Unit)

@Composable
fun GlassNavigationBar(backdrop: Backdrop, items: List<BarItem>) {
    val colors = MiuixTheme.colorScheme
    val tint = colors.surfaceContainer.copy(alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.45f else 0.94f)
    val highlight = colors.primary.copy(alpha = 0.16f)
    val barBackdrop = rememberLayerBackdrop()
    val currentItems by rememberUpdatedState(items)
    val selected = items.indexOfFirst { it.selected }
    var drag by remember { mutableStateOf<Float?>(null) }
    val position = animateFloatAsState(
        targetValue = drag ?: selected.coerceAtLeast(0).toFloat(),
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 220f),
        label = "position"
    )
    val scale by animateFloatAsState(
        targetValue = if (drag != null) 1.14f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 300f),
        label = "scale"
    )

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 12.dp)
            .height(64.dp)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { CircleShape },
                effects = {
                    vibrancy()
                    blur(4.dp.toPx())
                    lens(20.dp.toPx(), 32.dp.toPx())
                },
                exportedBackdrop = barBackdrop,
                onDrawSurface = { drawRect(tint) }
            )
            .padding(4.dp)
    ) {
        val count = items.size
        val itemWidth = constraints.maxWidth.toFloat() / count
        val itemWidthDp = with(LocalDensity.current) { itemWidth.toDp() }
        if (selected >= 0) {
            Box(
                Modifier
                    .offset { IntOffset((position.value * itemWidth).roundToInt(), 0) }
                    .width(itemWidthDp)
                    .fillMaxHeight()
                    .drawBackdrop(
                        backdrop = barBackdrop,
                        shape = { CircleShape },
                        effects = { lens(10.dp.toPx(), 14.dp.toPx(), chromaticAberration = true) },
                        layerBlock = {
                            scaleX = scale
                            scaleY = scale
                        },
                        onDrawSurface = { drawRect(highlight) }
                    )
            )
        }
        Row(
            Modifier
                .fillMaxSize()
                .pointerInput(count, itemWidth, selected >= 0) {
                    if (selected < 0) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { drag = (it.x / itemWidth - 0.5f).coerceIn(0f, count - 1f) },
                        onDragEnd = {
                            drag?.let { currentItems.getOrNull(it.roundToInt())?.onClick?.invoke() }
                            drag = null
                        },
                        onDragCancel = { drag = null }
                    ) { change, amount ->
                        change.consume()
                        drag = ((drag ?: 0f) + amount / itemWidth).coerceIn(0f, count - 1f)
                    }
                }
        ) {
            items.forEach { item ->
                val color = if (item.selected) colors.primary else colors.onSurface
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(interactionSource = null, indication = null, onClick = item.onClick),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(item.icon, item.label, Modifier.size(24.dp), tint = color)
                    Text(item.label, fontSize = 11.sp, color = color)
                }
            }
        }
    }
}
