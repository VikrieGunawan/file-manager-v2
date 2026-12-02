package com.file.manager.v2.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.file.manager.v2.BuildConfig
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.data.SortMode
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

@Composable
fun SettingsScreen(viewModel: FileViewModel, bottom: Dp, onAbout: () -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    Scaffold(
        topBar = { TopAppBar(title = "Settings", scrollBehavior = scrollBehavior) },
        popupHost = {}
    ) { padding ->
        PageList(scrollBehavior, padding, bottom) {
            item {
                SmallTitle("Appearance")
                SectionCard {
                    OverlayDropdownPreference(
                        items = listOf("System", "Light", "Dark"),
                        selectedIndex = viewModel.themeMode,
                        title = "Theme",
                        onSelectedIndexChange = { viewModel.updateTheme(it) }
                    )
                    SwitchPreference(
                        checked = viewModel.monet,
                        onCheckedChange = { viewModel.updateMonet(it) },
                        title = "Dynamic colors",
                        summary = "Use Monet color scheme"
                    )
                }
            }
            item {
                SmallTitle("Files")
                SectionCard {
                    SwitchPreference(
                        checked = viewModel.showHidden,
                        onCheckedChange = { viewModel.updateHidden(it) },
                        title = "Show hidden files"
                    )
                    OverlayDropdownPreference(
                        items = SortMode.entries.map { it.label },
                        selectedIndex = viewModel.sort.ordinal,
                        title = "Sort by",
                        onSelectedIndexChange = { viewModel.updateSort(SortMode.entries[it]) }
                    )
                }
            }
            item {
                SectionCard {
                    ArrowPreference(title = "About", summary = BuildConfig.VERSION_NAME, onClick = onAbout)
                }
            }
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    Scaffold(
        topBar = {
            TopAppBar(
                title = "About",
                scrollBehavior = scrollBehavior,
                navigationIcon = { IconButton(onClick = onBack) { Icon(MiuixIcons.Back, "Back") } }
            )
        }
    ) { padding ->
        PageList(scrollBehavior, padding, 0.dp) {
            item {
                SectionCard {
                    BasicComponent(title = "File Manager V2", summary = "Version ${BuildConfig.VERSION_NAME}")
                    BasicComponent(title = "Package", summary = BuildConfig.APPLICATION_ID)
                    BasicComponent(title = "Developer", summary = "VikrieGunawan")
                    BasicComponent(title = "Interface", summary = "Built with Miuix")
                }
            }
        }
    }
}
