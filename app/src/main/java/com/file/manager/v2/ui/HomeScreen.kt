package com.file.manager.v2.ui

import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile as InsertDriveFileGlyph
import androidx.compose.material.icons.filled.Delete as DeleteGlyph
import androidx.compose.material.icons.filled.Download as DownloadGlyph
import androidx.compose.material.icons.filled.Image as ImageGlyph
import androidx.compose.material.icons.filled.Layers as LayersGlyph
import androidx.compose.material.icons.filled.Movie as MovieGlyph
import androidx.compose.material.icons.filled.MusicNote as MusicNoteGlyph
import androidx.compose.material.icons.filled.PhotoCamera as PhotoCameraGlyph
import androidx.compose.material.icons.filled.Refresh as RefreshGlyph
import androidx.compose.material.icons.filled.Search as SearchGlyph
import androidx.compose.material.icons.filled.Star as StarGlyph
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
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

const val LARGE_FILES = "Large"

private val shortcuts = listOf(
    Triple("Downloads", Environment.DIRECTORY_DOWNLOADS, Icons.Filled.DownloadGlyph),
    Triple("Camera", Environment.DIRECTORY_DCIM, Icons.Filled.PhotoCameraGlyph),
    Triple("Pictures", Environment.DIRECTORY_PICTURES, Icons.Filled.ImageGlyph),
    Triple("Movies", Environment.DIRECTORY_MOVIES, Icons.Filled.MovieGlyph),
    Triple("Music", Environment.DIRECTORY_MUSIC, Icons.Filled.MusicNoteGlyph),
    Triple("Documents", Environment.DIRECTORY_DOCUMENTS, Icons.AutoMirrored.Filled.InsertDriveFileGlyph)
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
                    IconButton(onClick = { viewModel.openSearch() }) { Icon(Icons.Filled.SearchGlyph, "Search") }
                    IconButton(onClick = { viewModel.refreshIndex() }) { Icon(Icons.Filled.RefreshGlyph, "Refresh") }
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
                        startAction = { IconBadge(Icons.Filled.LayersGlyph, Color(0xFFFF9F1C), 40.dp) },
                        onClick = { push(Route.Collection(LARGE_FILES)) }
                    )
                    ArrowPreference(
                        title = "Recycle bin",
                        summary = "Restore deleted files",
                        startAction = { IconBadge(Icons.Filled.DeleteGlyph, Color(0xFFE5484D), 40.dp) },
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
                                startAction = { IconBadge(Icons.Filled.StarGlyph, Color(0xFFFFB020), 40.dp) },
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
