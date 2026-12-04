package com.file.manager.v2.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.R
import com.file.manager.v2.data.Files
import com.file.manager.v2.data.JunkType
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.SwitchPreference

private fun junkArt(type: JunkType) = when (type) {
    JunkType.Temporary -> R.drawable.ic3d_file
    JunkType.EmptyFolders -> R.drawable.ic3d_folder_open
    JunkType.Packages -> R.drawable.ic3d_app
}

@Composable
private fun Art(art: Int, size: Int = 40) {
    Box(Modifier.padding(end = 4.dp)) { IconBadge(art, size.dp) }
}

@Composable
fun CleanerScreen(viewModel: FileViewModel, onBack: () -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    var enabled by remember { mutableStateOf(setOf(JunkType.Temporary, JunkType.EmptyFolders)) }
    var confirm by remember { mutableStateOf(false) }
    val junk = viewModel.junk
    val chosen = remember(junk, enabled) { enabled.flatMap { junk?.get(it).orEmpty() } }
    val size = Files.formatSize(chosen.sumOf { it.size })
    val working = viewModel.scanning || viewModel.busy

    LaunchedEffect(viewModel.hasAccess, viewModel.busy) {
        if (!viewModel.busy) viewModel.scanJunk()
    }

    Scaffold(
        topBar = {
            BackBar("Junk cleaner", scrollBehavior, onBack) {
                IconButton(onClick = { viewModel.scanJunk() }, enabled = !working) {
                    HeaderIcon(R.drawable.ic3d_refresh, "Scan", !working)
                }
            }
        }
    ) { padding ->
        PageList(scrollBehavior, padding, 0.dp) {
            item {
                SectionCard {
                    BasicComponent(
                        title = when {
                            !viewModel.hasAccess -> "Storage permission required"
                            working -> "Working..."
                            else -> size
                        },
                        summary = "${chosen.size} item(s) selected",
                        startAction = { Art(R.drawable.ic3d_broom, 56) }
                    )
                }
            }
            item {
                SectionHeader(R.drawable.ic3d_search, "Categories")
                SectionCard {
                    JunkType.entries.forEach { type ->
                        val found = junk?.get(type).orEmpty()
                        SwitchPreference(
                            checked = type in enabled,
                            onCheckedChange = { enabled = if (it) enabled + type else enabled - type },
                            title = type.label,
                            summary = "${found.size} item(s), ${Files.formatSize(found.sumOf { it.size })}. ${type.summary}",
                            startAction = { Art(junkArt(type)) }
                        )
                    }
                }
            }
            item {
                TextButton(
                    text = "Clean now",
                    onClick = { confirm = true },
                    enabled = chosen.isNotEmpty() && !working,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp)
                )
            }
            if (chosen.isEmpty()) {
                item { EmptyState(viewModel.scanning, "Nothing to clean") }
            } else {
                item { SectionHeader(R.drawable.ic3d_list, "Found items") }
                items(chosen, key = { it.file.absolutePath }) { item ->
                    SectionCard {
                        BasicComponent(
                            title = item.name,
                            summary = item.file.parent.orEmpty(),
                            startAction = {
                                Box(Modifier.padding(end = 4.dp)) {
                                    FileVisual(item, viewModel.preferences.thumbnails, 40.dp)
                                }
                            }
                        )
                    }
                }
            }
        }
        ConfirmDialog(
            show = confirm,
            title = "Clean junk",
            summary = "${chosen.size} item(s), $size. " + if (viewModel.preferences.recycle) {
                "They will be moved to the recycle bin. Empty it to free space."
            } else {
                "They will be permanently deleted."
            },
            confirm = "Clean",
            onConfirm = { viewModel.clean(enabled) },
            onDismiss = { confirm = false }
        )
    }
}
