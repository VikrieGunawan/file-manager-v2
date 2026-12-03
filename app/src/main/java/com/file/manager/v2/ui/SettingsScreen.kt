package com.file.manager.v2.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete as DeleteGlyph
import androidx.compose.material.icons.filled.Folder as FolderGlyph
import androidx.compose.material.icons.filled.Info as InfoGlyph
import androidx.compose.material.icons.filled.Lock as LockGlyph
import androidx.compose.material.icons.filled.Palette as PaletteGlyph
import androidx.compose.material.icons.filled.RestartAlt as RestartAltGlyph
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.file.manager.v2.BuildConfig
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.data.SortMode
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

@Composable
private fun Leading(icon: ImageVector, color: Long) {
    Box(Modifier.padding(end = 4.dp)) { IconBadge(icon, Color(color), 40.dp) }
}

@Composable
fun SettingsScreen(viewModel: FileViewModel, bottom: Dp, push: (Route) -> Unit) {
    val context = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior()
    val preferences = viewModel.preferences
    var confirmReset by remember { mutableStateOf(false) }
    Scaffold(
        topBar = { TopAppBar(title = "Settings", scrollBehavior = scrollBehavior) },
        popupHost = {}
    ) { padding ->
        PageList(scrollBehavior, padding, bottom) {
            item {
                SectionCard {
                    ArrowPreference(
                        title = "File Manager V2",
                        summary = "Version ${BuildConfig.VERSION_NAME}",
                        startAction = { Leading(Icons.Filled.FolderGlyph, 0xFF3482FF) },
                        onClick = { push(Route.About) }
                    )
                }
            }
            item {
                SmallTitle("Appearance")
                SectionCard {
                    OverlayDropdownPreference(
                        items = listOf("System", "Light", "Dark"),
                        selectedIndex = preferences.theme,
                        title = "Theme",
                        startAction = { Leading(Icons.Filled.PaletteGlyph, 0xFFA066FF) },
                        onSelectedIndexChange = { viewModel.update { copy(theme = it) } }
                    )
                    SwitchPreference(
                        checked = preferences.monet,
                        onCheckedChange = { viewModel.update { copy(monet = it) } },
                        title = "Dynamic colors",
                        summary = "Use Monet color scheme"
                    )
                    OverlayDropdownPreference(
                        items = accents.map { it.first },
                        selectedIndex = preferences.accent,
                        title = "Accent color",
                        summary = "Requires dynamic colors",
                        enabled = preferences.monet,
                        onSelectedIndexChange = { viewModel.update { copy(accent = it) } }
                    )
                    SwitchPreference(
                        checked = preferences.liquidGlass,
                        onCheckedChange = { viewModel.update { copy(liquidGlass = it) } },
                        title = "Liquid glass navigation",
                        summary = "Full effect on Android 13 and newer"
                    )
                    OverlayDropdownPreference(
                        items = listOf("Home", "Files"),
                        selectedIndex = preferences.startPage,
                        title = "Start page",
                        onSelectedIndexChange = { viewModel.update { copy(startPage = it) } }
                    )
                }
            }
            item {
                SmallTitle("Browsing")
                SectionCard {
                    OverlayDropdownPreference(
                        items = listOf("List", "Grid"),
                        selectedIndex = if (preferences.grid) 1 else 0,
                        title = "View",
                        onSelectedIndexChange = { viewModel.update { copy(grid = it == 1) } }
                    )
                    OverlayDropdownPreference(
                        items = SortMode.entries.map { it.label },
                        selectedIndex = preferences.sort.ordinal,
                        title = "Sort by",
                        onSelectedIndexChange = { viewModel.update { copy(sort = SortMode.entries[it]) } }
                    )
                    SwitchPreference(
                        checked = preferences.descending,
                        onCheckedChange = { viewModel.update { copy(descending = it) } },
                        title = "Reverse order"
                    )
                    SwitchPreference(
                        checked = preferences.foldersFirst,
                        onCheckedChange = { viewModel.update { copy(foldersFirst = it) } },
                        title = "Folders first"
                    )
                    SwitchPreference(
                        checked = preferences.thumbnails,
                        onCheckedChange = { viewModel.update { copy(thumbnails = it) } },
                        title = "Thumbnails",
                        summary = "Preview images, videos and APK icons"
                    )
                    SwitchPreference(
                        checked = preferences.hidden,
                        onCheckedChange = { viewModel.update { copy(hidden = it) } },
                        title = "Show hidden files"
                    )
                }
            }
            item {
                SmallTitle("Safety")
                SectionCard {
                    SwitchPreference(
                        checked = preferences.recycle,
                        onCheckedChange = { viewModel.update { copy(recycle = it) } },
                        title = "Use recycle bin",
                        summary = "Keep deleted files until the bin is emptied"
                    )
                    SwitchPreference(
                        checked = preferences.confirmDelete,
                        onCheckedChange = { viewModel.update { copy(confirmDelete = it) } },
                        title = "Confirm before deleting"
                    )
                    ArrowPreference(
                        title = "Recycle bin",
                        startAction = { Leading(Icons.Filled.DeleteGlyph, 0xFFE5484D) },
                        onClick = { push(Route.RecycleBin) }
                    )
                }
            }
            item {
                SmallTitle("Maintenance")
                SectionCard {
                    ArrowPreference(
                        title = "Storage permission",
                        summary = if (viewModel.hasAccess) "Granted" else "Not granted",
                        startAction = { Leading(Icons.Filled.LockGlyph, 0xFF22B573) },
                        onClick = { openPermissionSettings(context) }
                    )
                    ArrowPreference(
                        title = "Clear thumbnail cache",
                        onClick = {
                            Thumbnails.clear()
                            viewModel.message = "Cache cleared"
                        }
                    )
                    ArrowPreference(
                        title = "Clear favorites",
                        summary = "${viewModel.favorites.size} folder(s)",
                        onClick = { viewModel.clearFavorites() }
                    )
                    ArrowPreference(
                        title = "Reset settings",
                        startAction = { Leading(Icons.Filled.RestartAltGlyph, 0xFFFF9F1C) },
                        onClick = { confirmReset = true }
                    )
                    ArrowPreference(
                        title = "About",
                        startAction = { Leading(Icons.Filled.InfoGlyph, 0xFF2E9BFF) },
                        onClick = { push(Route.About) }
                    )
                }
            }
        }
        ConfirmDialog(
            show = confirmReset,
            title = "Reset settings",
            summary = "All settings will return to their defaults.",
            confirm = "Reset",
            onConfirm = { viewModel.resetPreferences() },
            onDismiss = { confirmReset = false }
        )
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    Scaffold(topBar = { BackBar("About", scrollBehavior, onBack) }) { padding ->
        PageList(scrollBehavior, padding, 0.dp) {
            item {
                SectionCard {
                    BasicComponent(title = "File Manager V2", summary = "Version ${BuildConfig.VERSION_NAME}")
                    BasicComponent(title = "Build", summary = BuildConfig.BUILD_TYPE)
                    BasicComponent(title = "Package", summary = BuildConfig.APPLICATION_ID)
                    BasicComponent(title = "Developer", summary = "VikrieGunawan")
                    BasicComponent(title = "Interface", summary = "Built with Miuix")
                }
            }
        }
    }
}
