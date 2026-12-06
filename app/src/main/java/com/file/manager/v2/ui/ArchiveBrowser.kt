package com.file.manager.v2.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BreadcrumbBar
import top.yukonga.miuix.kmp.basic.BreadcrumbItem
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

private class Listing(
    val source: File?,
    val info: ArchiveInfo?,
    val error: String?,
    val tree: Map<String, List<ArchiveItem>> = emptyMap()
)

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

    var phase by remember(target, attempt) { mutableStateOf("Preparing archive") }
    var entries by remember(target, attempt) { mutableIntStateOf(0) }
    var latest by remember(target, attempt) { mutableStateOf("") }
    var done by remember(target, attempt) { mutableLongStateOf(0L) }
    var total by remember(target, attempt) { mutableLongStateOf(0L) }

    val listing by produceState<Listing?>(null, target, attempt, viewModel.hasAccess) {
        value = null
        entries = 0
        latest = ""
        done = 0L
        total = 0L
        phase = "Preparing archive"
        if (!viewModel.hasAccess) return@produceState
        val source = viewModel.prepare(target)
        value = if (source == null) {
            Listing(null, null, "Cannot open this archive")
        } else {
            phase = "Reading archive"
            total = Archives.totalSize(source)
            val poller = launch(Dispatchers.IO) {
                while (isActive) {
                    val now = Archives.consumed(source)
                    if (now > done) done = now
                    delay(100)
                }
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    if (!source.isFile) throw IOException("Archive was not found")
                    val read = Archives.read(source, password, { count, path ->
                        entries = count
                        latest = path
                    }) { ensureActive() }
                    entries = read.items.size
                    done = total
                    phase = "Organizing files"
                    read to Archives.tree(read.items)
                }
            }
            poller.cancel()
            val pair = result.getOrNull()
            Listing(
                source,
                pair?.first,
                result.exceptionOrNull()?.let { it.message ?: "Cannot read this archive" },
                pair?.second.orEmpty()
            )
        }
    }

    val info = listing?.info
    val tree = listing?.tree.orEmpty()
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

    val motion = rememberFolderMotion("archive:${target.absolutePath}:$folder", viewModel.scrollMemory, scrollBehavior, true) {
        listing != null
    }
    val frozen = remember { Frozen(shown) }
    if (!motion.transitioning) frozen.value = shown
    val listed = if (motion.transitioning) frozen.value else shown

    Scaffold(
        topBar = {
            AppTopBar(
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
        PageList(scrollBehavior, padding, 0.dp, motion = motion) {
            val current = listing
            if (!viewModel.hasAccess) {
                item { EmptyState(false, "Storage permission required") }
            } else if (current == null) {
                item { ArchiveLoading(phase, entries, latest, done, total, onBack) }
            } else if (current.error != null) {
                item {
                    SectionCard {
                        BasicComponent(title = "Cannot open this archive", summary = current.error)
                    }
                }
            } else if (listed.isEmpty()) {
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
                items(listed.chunked(3)) { row ->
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
                items(listed, key = { it.path }) { entry ->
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

@Composable
private fun ArchiveLoading(phase: String, entries: Int, latest: String, done: Long, total: Long, onCancel: () -> Unit) {
    val target = when {
        phase == "Organizing files" -> 1f
        phase == "Preparing archive" || total <= 0L -> null
        else -> (done.toFloat() / total).coerceIn(0f, 1f)
    }
    val fraction by animateFloatAsState(target ?: 0f, tween(150), label = "archive")
    val summary = listOfNotNull(
        if (total > 0L && phase != "Preparing archive") "${Files.formatSize(minOf(done, total))} of ${Files.formatSize(total)}" else null,
        if (entries > 0) "$entries item(s)" else null
    ).joinToString("  |  ")
    SectionCard {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(phase, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                if (target != null) Text("${(fraction * 100).toInt()}%", fontWeight = FontWeight.Bold)
            }
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp), progress = if (target == null) null else fraction)
            if (summary.isNotEmpty()) {
                Text(
                    summary,
                    Modifier.padding(top = 10.dp),
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
            if (latest.isNotEmpty()) {
                Text(
                    latest,
                    Modifier.padding(top = 4.dp),
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(text = "Cancel", onClick = onCancel, modifier = Modifier.padding(top = 16.dp).fillMaxWidth())
        }
    }
}
