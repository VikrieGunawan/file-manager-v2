package com.file.manager.v2.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.R
import com.file.manager.v2.access.Access
import com.file.manager.v2.data.ArchiveInfo
import com.file.manager.v2.data.ArchiveItem
import com.file.manager.v2.data.Archives
import com.file.manager.v2.data.FileItem
import com.file.manager.v2.data.Files
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BreadcrumbBar
import top.yukonga.miuix.kmp.basic.BreadcrumbItem
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar

private class Listing(val source: File?, val info: ArchiveInfo?, val error: String?)

private fun visualItem(entry: ArchiveItem, children: Int) =
    FileItem(File(entry.name), entry.name, entry.directory, entry.size, entry.modified, children)

private fun detail(entry: ArchiveItem, children: Int): String = listOfNotNull(
    if (entry.directory) "$children item(s)" else Files.formatSize(entry.size),
    if (entry.modified > 0) Files.formatDate(entry.modified) else null,
    if (entry.encrypted) "Locked" else null
).joinToString("  |  ")

@Composable
fun ArchiveBrowserScreen(viewModel: FileViewModel, target: File, onBack: () -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    val preferences = viewModel.preferences
    var folder by rememberSaveable(target.absolutePath) { mutableStateOf("") }
    var typed by remember(target) { mutableStateOf("") }
    var password by remember(target) { mutableStateOf("") }
    var attempt by remember(target) { mutableIntStateOf(0) }

    val listing by produceState<Listing?>(null, target, attempt, viewModel.hasAccess) {
        value = null
        if (!viewModel.hasAccess) return@produceState
        val source = viewModel.prepare(target)
        value = if (source == null) {
            Listing(null, null, "Cannot open this archive")
        } else {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    if (!source.isFile) throw IOException("Archive was not found")
                    Archives.read(source, password) { ensureActive() }
                }
            }
            Listing(source, result.getOrNull(), result.exceptionOrNull()?.let { it.message ?: "Cannot read this archive" })
        }
    }

    val info = listing?.info
    val tree = remember(info) { info?.let { Archives.tree(it.items) }.orEmpty() }
    val shown = tree[folder].orEmpty().distinctBy { it.path }
        .filter { preferences.hidden || !it.name.startsWith(".") }
    val trail = generateSequence(folder) { if (it.isEmpty()) null else it.substringBeforeLast('/', "") }
        .toList()
        .asReversed()
    val up = { folder = folder.substringBeforeLast('/', "") }

    BackHandler(enabled = folder.isNotEmpty()) { up() }

    fun open(entry: ArchiveItem) {
        val source = listing?.source ?: return
        if (entry.directory) folder = entry.path else viewModel.openEntry(source, entry, password)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = if (folder.isEmpty()) target.name else folder.substringAfterLast('/'),
                subtitle = "${shown.count { it.directory }} folder(s), ${shown.count { !it.directory }} file(s)",
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = { if (folder.isEmpty()) onBack() else up() }) {
                        HeaderIcon(R.drawable.ic3d_back, "Back")
                    }
                },
                actions = {
                    if (!Access.isElevated(target)) {
                        IconButton(onClick = { viewModel.openArchive(target) }) {
                            HeaderIcon(R.drawable.ic3d_extract, "Extract")
                        }
                    }
                    IconButton(onClick = { viewModel.update { copy(grid = !grid) } }) {
                        HeaderIcon(if (preferences.grid) R.drawable.ic3d_list else R.drawable.ic3d_grid, "Change view")
                    }
                },
                bottomContent = {
                    Column {
                        BreadcrumbBar(
                            items = trail.map {
                                BreadcrumbItem(it, if (it.isEmpty()) target.name else it.substringAfterLast('/'))
                            },
                            onItemClick = { position -> trail.getOrNull(position)?.let { folder = it } }
                        )
                    }
                }
            )
        }
    ) { padding ->
        PageList(scrollBehavior, padding, 0.dp) {
            val current = listing
            if (!viewModel.hasAccess) {
                item { EmptyState(false, "Storage permission required") }
            } else if (current == null) {
                item { EmptyState(true, "") }
            } else if (current.error != null) {
                item {
                    SectionCard {
                        BasicComponent(title = "Cannot open this archive", summary = current.error)
                    }
                }
            } else if (shown.isEmpty()) {
                item { EmptyState(false, "No files") }
            }
            val locked = info?.encrypted == true || current?.error?.contains("password", ignoreCase = true) == true
            if (locked && Archives.acceptsPassword(target)) {
                item {
                    TextField(
                        value = typed,
                        onValueChange = {
                            typed = it
                            if (info != null) password = it
                        },
                        label = "Password",
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp)
                    )
                    if (info == null) {
                        TextButton(
                            text = "Unlock",
                            onClick = {
                                password = typed
                                attempt++
                            },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp)
                        )
                    }
                }
            }
            if (preferences.grid) {
                items(shown.chunked(3)) { row ->
                    TileRow(row.map { entry ->
                        val children = tree[entry.path]?.size ?: 0
                        Tile(
                            title = entry.name,
                            summary = if (entry.directory) "$children item(s)" else Files.formatSize(entry.size),
                            visual = { FileVisual(visualItem(entry, children), false, 72.dp) },
                            onClick = { open(entry) }
                        )
                    })
                }
            } else {
                items(shown, key = { it.path }) { entry ->
                    val children = tree[entry.path]?.size ?: 0
                    SectionCard {
                        BasicComponent(
                            title = entry.name,
                            summary = detail(entry, children),
                            startAction = {
                                Box(Modifier.padding(end = 4.dp)) { FileVisual(visualItem(entry, children), false) }
                            },
                            onClick = { open(entry) }
                        )
                    }
                }
            }
        }
    }
}
