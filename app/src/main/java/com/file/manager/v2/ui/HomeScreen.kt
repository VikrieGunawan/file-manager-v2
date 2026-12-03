package com.file.manager.v2.ui

import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.data.Category
import com.file.manager.v2.data.Files
import com.file.manager.v2.data.Volume
import java.io.File
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.FavoritesFill
import top.yukonga.miuix.kmp.icon.extended.File as FileIcon
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.icon.extended.Music
import top.yukonga.miuix.kmp.icon.extended.Photos
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

const val LARGE_FILES = "Large"

private val shortcuts = listOf(
    Triple("Downloads", Environment.DIRECTORY_DOWNLOADS, MiuixIcons.Download),
    Triple("Camera", Environment.DIRECTORY_DCIM, MiuixIcons.Photos),
    Triple("Pictures", Environment.DIRECTORY_PICTURES, MiuixIcons.Image),
    Triple("Movies", Environment.DIRECTORY_MOVIES, MiuixIcons.Play),
    Triple("Music", Environment.DIRECTORY_MUSIC, MiuixIcons.Music),
    Triple("Documents", Environment.DIRECTORY_DOCUMENTS, MiuixIcons.FileIcon)
)

@Composable
fun HomeScreen(viewModel: FileViewModel, bottom: Dp, push: (Route) -> Unit) {
    val context = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior()
    val index = viewModel.index
    val primary = viewModel.volumes.first().root
    Scaffold(
        topBar = {
            TopAppBar(
                title = "Home",
                largeTitle = "File Manager",
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = { viewModel.openSearch() }) { Icon(MiuixIcons.Search, "Search") }
                    IconButton(onClick = { viewModel.refreshIndex() }) { Icon(MiuixIcons.Refresh, "Refresh") }
                }
            )
        },
        popupHost = {}
    ) { padding ->
        PageList(scrollBehavior, padding, bottom, { viewModel.indexing }, { viewModel.refreshIndex() }) {
            if (!viewModel.hasAccess) {
                item {
                    SectionCard {
                        ArrowPreference(
                            title = "Storage permission required",
                            summary = "Tap to allow file access",
                            onClick = { viewModel.requestedPage = 1 }
                        )
                    }
                }
            }
            items(viewModel.volumes) { StorageCard(it) { viewModel.openFolder(it.root) } }
            item {
                SmallTitle(if (viewModel.indexing) "Categories (scanning)" else "Categories")
                Category.entries.chunked(3).forEach { row ->
                    TileRow(row.map { category ->
                        val files = index?.categories?.get(category).orEmpty()
                        val (icon, color) = categoryStyle(category)
                        Tile(
                            title = category.label,
                            summary = if (index == null) "..." else "${files.size} | ${Files.formatSize(files.sumOf { it.size })}",
                            visual = { IconBadge(icon, color) },
                            onClick = { push(Route.Collection(category.name)) }
                        )
                    })
                }
            }
            item {
                SmallTitle("Tools")
                SectionCard {
                    ArrowPreference(
                        title = "Large files",
                        summary = "${index?.large?.size ?: 0} file(s) over 50 MB",
                        startAction = { IconBadge(MiuixIcons.Layers, Color(0xFFFF9F1C), 40.dp) },
                        onClick = { push(Route.Collection(LARGE_FILES)) }
                    )
                    ArrowPreference(
                        title = "Recycle bin",
                        summary = "Restore deleted files",
                        startAction = { IconBadge(MiuixIcons.Delete, Color(0xFFE5484D), 40.dp) },
                        onClick = { push(Route.RecycleBin) }
                    )
                }
            }
            item {
                SmallTitle("Quick access")
                shortcuts.chunked(3).forEach { row ->
                    TileRow(row.map { (label, folder, icon) ->
                        Tile(
                            title = label,
                            summary = "Folder",
                            visual = { IconBadge(icon, MiuixTheme.colorScheme.primary) },
                            onClick = { viewModel.openFolder(File(primary, folder)) }
                        )
                    })
                }
            }
            if (viewModel.favorites.isNotEmpty()) {
                item {
                    SmallTitle("Favorites")
                    SectionCard {
                        viewModel.favorites.sorted().forEach { path ->
                            val folder = File(path)
                            ArrowPreference(
                                title = folder.name.ifEmpty { path },
                                summary = path,
                                startAction = { IconBadge(MiuixIcons.FavoritesFill, Color(0xFFFFB020), 40.dp) },
                                onClick = { viewModel.openFolder(folder) }
                            )
                        }
                    }
                }
            }
            val recent = index?.recent.orEmpty()
            if (recent.isNotEmpty()) {
                item { SmallTitle("Recent files") }
                items(recent, key = { it.file.absolutePath }) { item ->
                    FileRow(
                        item = item,
                        thumbnails = viewModel.preferences.thumbnails,
                        selected = null,
                        onClick = {
                            runCatching { Files.open(context, item.file) }
                                .onFailure { viewModel.message = "Cannot open this file" }
                        },
                        onLongClick = { item.file.parentFile?.let { viewModel.openFolder(it) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageCard(volume: Volume, onClick: () -> Unit) {
    val stats = runCatching { StatFs(volume.root.absolutePath) }.getOrNull()
    val total = stats?.totalBytes ?: 0L
    val free = stats?.availableBytes ?: 0L
    val used = total - free
    val fraction = if (total > 0) used.toFloat() / total else 0f
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp),
        showIndication = true,
        onClick = onClick
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(volume.label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    Text(Files.formatSize(used), fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("of ${Files.formatSize(total)} used", fontSize = 13.sp)
                }
                CircularProgressIndicator(progress = fraction, size = 72.dp, strokeWidth = 8.dp)
            }
            LinearProgressIndicator(Modifier.padding(top = 16.dp, bottom = 8.dp), progress = fraction)
            Text(
                "${Files.formatSize(free)} free  |  ${(fraction * 100).toInt()}% used",
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
            )
        }
    }
}
