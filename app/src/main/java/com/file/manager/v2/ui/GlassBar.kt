package com.file.manager.v2.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.file.manager.v2.ui.glass.LiquidBottomTab
import com.file.manager.v2.ui.glass.LiquidBottomTabs
import com.kyant.backdrop.Backdrop
import top.yukonga.miuix.kmp.basic.NavigationBarDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

data class BarItem(val art: Int, val label: String, val selected: Boolean, val onClick: () -> Unit)

@Composable
fun GlassNavigationBar(backdrop: Backdrop, items: List<BarItem>, selecting: Boolean, selectedIndex: () -> Int) {
    key(selecting) {
        LiquidBottomTabs(
            selectedTabIndex = if (selecting) ({ 0 }) else selectedIndex,
            onTabSelected = { items.getOrNull(it)?.onClick?.invoke() },
            backdrop = backdrop,
            tabsCount = items.size,
            showIndicator = !selecting,
            modifier = Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 12.dp)
        ) {
            items.forEach { item ->
                LiquidBottomTab(onClick = item.onClick) {
                    val tint = if (item.selected && !selecting) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface
                    AppIcon(item.art, Modifier.size(28.dp), tint = tint)
                    Text(item.label, fontSize = 11.sp, color = tint)
                }
            }
        }
    }
}

@Composable
fun RowScope.ArtNavigationItem(item: BarItem, highlighted: Boolean, accent: Boolean = false) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val opacity by animateFloatAsState(
        when {
            pressed -> NavigationBarDefaults.UnselectedPressedAlpha
            highlighted -> 1f
            else -> 0.5f
        }
    )
    val scale by animateFloatAsState(if (item.selected) 1.12f else 1f, spring(Spring.DampingRatioMediumBouncy))
    val color = if (accent) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceContainer
    Column(
        Modifier
            .height(NavigationBarDefaults.ItemHeight)
            .weight(1f)
            .selectable(
                selected = item.selected,
                onClick = item.onClick,
                role = Role.Tab,
                interactionSource = interaction,
                indication = null
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppIcon(
            item.art,
            tint = color,
            modifier = Modifier
                .padding(top = 6.dp)
                .size(30.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = opacity
                }
        )
        Text(
            item.label,
            color = color.copy(alpha = if (highlighted) 1f else NavigationBarDefaults.UnselectedAlpha),
            fontSize = NavigationBarDefaults.LabelFontSize,
            fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}
