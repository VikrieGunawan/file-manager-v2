package com.file.manager.v2.ui

import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.data.Files
import java.io.File
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.File as FileIcon
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Music
import top.yukonga.miuix.kmp.icon.extended.Photos
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.preference.ArrowPreference

private val shortcuts = listOf(
    Triple("Downloads", Environment.DIRECTORY_DOWNLOADS, MiuixIcons.Download),
    Triple("Camera", Environment.DIRECTORY_DCIM, MiuixIcons.Photos),
    Triple("Pictures", Environment.DIRECTORY_PICTURES, MiuixIcons.Image),
    Triple("Movies", Environment.DIRECTORY_MOVIES, MiuixIcons.Play),
    Triple("Music", Environment.DIRECTORY_MUSIC, MiuixIcons.Music),
    Triple("Documents", Environment.DIRECTORY_DOCUMENTS, MiuixIcons.FileIcon)
)

@Composable
fun HomeScreen(viewModel: FileViewModel, bottom: Dp, onBrowse: () -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    Scaffold(
        topBar = { TopAppBar(title = "File Manager V2", scrollBehavior = scrollBehavior) },
        popupHost = {}
    ) { padding ->
        PageList(scrollBehavior, padding, bottom) {
            item {
                SmallTitle("Storage")
                viewModel.volumes.forEach { volume ->
                    val stats = runCatching { StatFs(volume.root.absolutePath) }.getOrNull()
                    val total = stats?.totalBytes ?: 0L
                    val used = total - (stats?.availableBytes ?: 0L)
                    SectionCard {
                        BasicComponent(
                            title = volume.label,
                            summary = "${Files.formatSize(used)} used of ${Files.formatSize(total)}",
                            startAction = { Icon(MiuixIcons.Folder, null, Modifier.padding(end = 4.dp)) },
                            bottomAction = {
                                LinearProgressIndicator(progress = if (total > 0) used.toFloat() / total else 0f)
                            },
                            onClick = {
                                viewModel.openVolume(volume.root)
                                onBrowse()
                            }
                        )
                    }
                }
            }
            item {
                SmallTitle("Quick access")
                SectionCard {
                    shortcuts.forEach { (label, folder, icon) ->
                        ArrowPreference(
                            title = label,
                            startAction = { Icon(icon, null, Modifier.padding(end = 4.dp)) },
                            onClick = {
                                val primary = viewModel.volumes.first().root
                                val target = File(primary, folder)
                                if (viewModel.hasAccess && !target.isDirectory) {
                                    viewModel.message = "$label folder was not found"
                                } else {
                                    viewModel.openVolume(primary, target)
                                    onBrowse()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
