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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.R
import com.file.manager.v2.data.Category
import com.file.manager.v2.data.Files
import com.file.manager.v2.data.Volume
import com.file.manager.v2.data.VolumeKind
import java.io.File
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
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
    Triple("Downloads", Environment.DIRECTORY_DOWNLOADS, R.drawable.ic3d_download),
    Triple("Camera", Environment.DIRECTORY_DCIM, R.drawable.ic3d_camera),
    Triple("Pictures", Environment.DIRECTORY_PICTURES, R.drawable.ic3d_picture),
    Triple("Movies", Environment.DIRECTORY_MOVIES, R.drawable.ic3d_movie),
    Triple("Music", Environment.DIRECTORY_MUSIC, R.drawable.ic3d_music),
    Triple("Documents", Environment.DIRECTORY_DOCUMENTS, R.drawable.ic3d_document)
)

@Composable
fun HomeScreen(viewModel: FileViewModel, bottom: Dp, push: (Route) -> Unit) {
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
                    IconButton(onClick = { viewModel.openSearch() }) { HeaderIcon(R.drawable.ic3d_search, "Search") }
                    IconButton(onClick = { viewModel.refreshIndex() }) { HeaderIcon(R.drawable.ic3d_refresh, "Refresh") }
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
                        Tile(
                            title = category.label,
                            summary = if (index == null) "..." else "${files.size} | ${Files.formatSize(files.sumOf { it.size })}",
                            visual = { IconBadge(categoryArt(category), 52.dp) },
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
                        startAction = { IconBadge(R.drawable.ic3d_large, 40.dp) },
                        onClick = { push(Route.Collection(LARGE_FILES)) }
                    )
                    ArrowPreference(
                        title = "Recycle bin",
                        summary = "Restore deleted files",
                        startAction = { IconBadge(R.drawable.ic3d_delete, 40.dp) },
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
                            visual = { IconBadge(icon, 52.dp) },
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
                                startAction = { IconBadge(R.drawable.ic3d_star, 40.dp) },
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
                            viewModel.openFile(item.file)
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
    // StatFs("/") hanya menampilkan partisi root yang kecil, jadi kartu Root
    // tidak menampilkan angka penyimpanan sama sekali.
    val root = volume.kind == VolumeKind.Root
    val stats = if (root) null else runCatching { StatFs(volume.root.absolutePath) }.getOrNull()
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
                IconBadge(
                    when (volume.kind) {
                        VolumeKind.Internal -> R.drawable.ic3d_internal
                        VolumeKind.SdCard -> R.drawable.ic3d_sdcard
                        VolumeKind.Usb -> R.drawable.ic3d_usb
                        VolumeKind.Root -> R.drawable.ic3d_storage
                    },
                    48.dp
                )
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(volume.label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    if (root) {
                        Text("Full access", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Text("System files and folders with root", fontSize = 13.sp)
                    } else {
                        Text(Files.formatSize(used), fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Text("of ${Files.formatSize(total)} used", fontSize = 13.sp)
                    }
                }
                if (!root) {
                    CircularProgressIndicator(progress = fraction, size = 72.dp, strokeWidth = 8.dp)
                }
            }
            if (!root) {
                LinearProgressIndicator(Modifier.padding(top = 16.dp, bottom = 8.dp), progress = fraction)
                Text(
                    "${Files.formatSize(free)} free  |  ${(fraction * 100).toInt()}% used",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
        }
    }
}
