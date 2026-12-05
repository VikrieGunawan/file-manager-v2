package com.file.manager.v2.ui

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.file.manager.v2.BuildConfig
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.R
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
fun SectionHeader(art: Int, title: String) {
    Row(Modifier.padding(start = 28.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(art, 24.dp)
        SmallTitle(title, insideMargin = PaddingValues(start = 8.dp, top = 8.dp, end = 28.dp, bottom = 8.dp))
    }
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
                        onClick = { push(Route.About) }
                    )
                }
            }
            item {
                SectionHeader(R.drawable.ic3d_theme, "Appearance")
                SectionCard {
                    OverlayDropdownPreference(
                        items = listOf("System", "Light", "Dark"),
                        selectedIndex = preferences.theme,
                        title = "Theme",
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
                        checked = preferences.icons3d,
                        onCheckedChange = { viewModel.update { copy(icons3d = it) } },
                        title = "3D icons",
                        summary = "Turn off to use filled Miuix icons"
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
                SectionHeader(R.drawable.ic3d_folder_open, "Browsing")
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
                SectionHeader(R.drawable.ic3d_lock, "Safety")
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
                        onClick = { push(Route.RecycleBin) }
                    )
                }
            }
            item {
                SectionHeader(R.drawable.ic3d_code, "Advanced access")
                SectionCard {
                    val access = viewModel.access
                    ArrowPreference(
                        title = "Shizuku",
                        summary = when {
                            access.shizukuGranted -> "Connected - Android/data and Android/obb enabled"
                            access.shizukuRunning -> "Running - tap to grant access"
                            else -> "Not running - start Shizuku, then tap here"
                        },
                        onClick = {
                            when {
                                access.shizukuGranted -> viewModel.message = "Shizuku access is already granted"
                                access.shizukuRunning -> viewModel.requestShizukuPermission()
                                else -> openShizukuApp(context, viewModel)
                            }
                        }
                    )
                    ArrowPreference(
                        title = "Root access",
                        summary = when {
                            access.rootChecking -> "Checking..."
                            access.rootGranted -> "Granted - full file system access"
                            else -> "Not granted - tap to request"
                        },
                        onClick = { viewModel.checkRoot() }
                    )
                    SwitchPreference(
                        checked = preferences.rootFolder && access.rootGranted,
                        enabled = access.rootGranted,
                        onCheckedChange = { viewModel.update { copy(rootFolder = it) } },
                        title = "Root folder",
                        summary = "Show the root file system (/) on Home"
                    )
                }
            }
            item {
                SectionHeader(R.drawable.ic3d_tools, "Tools")
                SectionCard {
                    ArrowPreference(
                        title = "Junk cleaner",
                        summary = "Remove temporary files, empty folders and APKs",
                        onClick = { push(Route.Cleaner) }
                    )
                }
            }
            item {
                SectionHeader(R.drawable.ic3d_gear, "Maintenance")
                SectionCard {
                    ArrowPreference(
                        title = "Storage permission",
                        summary = if (viewModel.hasAccess) "Granted" else "Not granted",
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
                        title = "Clear default apps",
                        summary = "Forget Open with choices",
                        onClick = { viewModel.clearDefaultApps() }
                    )
                    ArrowPreference(
                        title = "Reset settings",
                        onClick = { confirmReset = true }
                    )
                    ArrowPreference(
                        title = "About",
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

private fun openShizukuApp(context: Context, viewModel: FileViewModel) {
    val intent = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
    if (intent != null) {
        context.startActivity(intent)
    } else {
        viewModel.message = "Install and start Shizuku first"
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
                    BasicComponent(title = "Archive engine", summary = "libarchive (BSD) through libarchive-android by Hai Zhang, Apache-2.0")
                    BasicComponent(title = "Icons", summary = "Soft 3D from iconsouk.com by Novissium (novissium.com), CC BY 4.0")
                    BasicComponent(title = "More icons", summary = "Fluent Emoji and Fluent System Icons by Microsoft, MIT")
                    BasicComponent(title = "Privileged access", summary = "Shizuku API by rikka, Apache-2.0")
                }
            }
        }
    }
}
