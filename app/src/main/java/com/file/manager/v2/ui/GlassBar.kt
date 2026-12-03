package com.file.manager.v2.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.file.manager.v2.ui.glass.LiquidBottomTab
import com.file.manager.v2.ui.glass.LiquidBottomTabs
import com.file.manager.v2.ui.glass.LocalLiquidTabTint
import com.kyant.backdrop.Backdrop
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

data class BarItem(val icon: ImageVector, val art: Int, val label: String, val selected: Boolean, val onClick: () -> Unit)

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
                    Image(painterResource(item.art), null, Modifier.size(28.dp))
                    Text(item.label, fontSize = 11.sp, color = LocalLiquidTabTint.current ?: MiuixTheme.colorScheme.onSurface)
                }
            }
        }
    }
}
