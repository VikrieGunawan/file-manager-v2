package com.file.manager.v2.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.key
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.SmallTitle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.R
import com.file.manager.v2.data.Category
import com.file.manager.v2.data.Files
import com.file.manager.v2.data.Markdown
import com.file.manager.v2.data.MdBlock
import com.file.manager.v2.data.TrashEntry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.TextField

@Composable
fun BackBar(
    title: String,
    scrollBehavior: ScrollBehavior,
    onBack: () -> Unit,
    subtitle: String = "",
    action: @Composable () -> Unit = {}
) {
    AppTopBar(
        title = title,
        subtitle = subtitle,
        scrollBehavior = scrollBehavior,
        navigationIcon = { IconButton(onClick = onBack) { HeaderIcon(R.drawable.ic3d_back, "Back") } },
        actions = { action() }
    )
}

@Composable
fun CollectionScreen(viewModel: FileViewModel, name: String, onBack: () -> Unit, edit: (File) -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    val category = Category.entries.firstOrNull { it.name == name }
    val files = if (category == null) {
        viewModel.index?.large.orEmpty()
    } else {
        viewModel.index?.categories?.get(category).orEmpty()
    }
    var target by remember { mutableStateOf<File?>(null) }
    var showActions by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            BackBar(
                title = category?.label ?: "Large files",
                subtitle = "${files.size} file(s), ${Files.formatSize(files.sumOf { it.size })}",
                scrollBehavior = scrollBehavior,
                onBack = onBack
            )
        }
    ) { padding ->
        PageList(scrollBehavior, padding, 0.dp, { viewModel.indexing }, { viewModel.refreshIndex() }) {
            if (files.isEmpty()) item { EmptyState(viewModel.indexing, "No files") }
            items(files, key = { it.file.absolutePath }) { item ->
                FileRow(
                    item = item,
                    thumbnails = viewModel.preferences.thumbnails,
                    selected = null,
                    onClick = {
                        viewModel.openFile(item.file)
                    },
                    onLongClick = {
                        target = item.file
                        showActions = true
                    }
                )
            }
        }
        FileActions(viewModel, listOfNotNull(target), showActions, { showActions = false }, edit)
    }
}

@Composable
fun RecycleBinScreen(viewModel: FileViewModel, onBack: () -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    val entries = viewModel.trash
    var target by remember { mutableStateOf<TrashEntry?>(null) }
    var showActions by remember { mutableStateOf(false) }
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<TrashEntry?>(null) }
    val total by produceState(0L, entries) {
        value = withContext(Dispatchers.IO) { entries.sumOf { runCatching { Files.totalSize(it.file) }.getOrDefault(0L) } }
    }

    LaunchedEffect(viewModel.hasAccess) { viewModel.refreshTrash() }

    Scaffold(
        topBar = {
            BackBar(
                title = "Recycle bin",
                subtitle = if (entries.isEmpty()) "Nothing here" else "${entries.size} item(s)  |  ${Files.formatSize(total)}",
                scrollBehavior = scrollBehavior,
                onBack = onBack
            ) {
                if (entries.isNotEmpty()) {
                    IconButton(onClick = { confirmEmpty = true }) { HeaderIcon(R.drawable.ic3d_delete, "Empty") }
                }
            }
        }
    ) { padding ->
        PageList(scrollBehavior, padding, 0.dp) {
            if (entries.isEmpty()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 72.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        IconBadge(R.drawable.ic3d_delete, 96.dp)
                        Text("Recycle bin is empty", Modifier.padding(top = 20.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Deleted files stay here until you empty the bin",
                            Modifier.padding(top = 6.dp),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
            } else {
                item {
                    SectionCard {
                        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(R.drawable.ic3d_delete, 52.dp)
                            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                                Text("${entries.size} item(s)", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "${Files.formatSize(total)}  |  since ${Files.formatDate(entries.minOf { it.deletedAt })}",
                                    Modifier.padding(top = 2.dp),
                                    fontSize = 13.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                                )
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ActionCard(R.drawable.ic3d_refresh, "Restore all", Modifier.weight(1f)) { confirmRestore = true }
                        ActionCard(R.drawable.ic3d_delete, "Empty bin", Modifier.weight(1f)) { confirmEmpty = true }
                    }
                    SmallTitle("Deleted items")
                }
                items(entries, key = { it.slot.absolutePath }) { entry ->
                    val details = remember(entry.file) { runCatching { Files.item(entry.file) }.getOrNull() }
                    SectionCard {
                        BasicComponent(
                            title = entry.origin.name,
                            summary = listOfNotNull(
                                entry.origin.parent,
                                listOfNotNull(
                                    details?.let { if (it.isDirectory) "${it.childCount} item(s)" else Files.formatSize(it.size) },
                                    Files.formatDate(entry.deletedAt)
                                ).joinToString("  |  ")
                            ).joinToString("\n"),
                            startAction = {
                                Box(Modifier.padding(end = 4.dp)) {
                                    if (details != null) {
                                        FileVisual(details, viewModel.preferences.thumbnails, 44.dp)
                                    } else {
                                        IconBadge(R.drawable.ic3d_file, 44.dp)
                                    }
                                }
                            },
                            endActions = {
                                IconButton(onClick = { viewModel.restore(entry) }) { HeaderIcon(R.drawable.ic3d_refresh, "Restore") }
                                IconButton(onClick = { confirmDelete = entry }) { HeaderIcon(R.drawable.ic3d_delete, "Delete") }
                            },
                            onClick = {
                                target = entry
                                showActions = true
                            }
                        )
                    }
                }
            }
        }
        ActionSheet(showActions, target?.origin?.name.orEmpty(), { showActions = false }) {
            SheetAction("Restore", target?.origin?.parent) {
                target?.let { viewModel.restore(it) }
                showActions = false
            }
            SheetAction("Delete permanently") {
                confirmDelete = target
                showActions = false
            }
        }
        ConfirmDialog(
            show = confirmEmpty,
            title = "Empty recycle bin",
            summary = "All items will be permanently deleted.",
            confirm = "Empty",
            onConfirm = { viewModel.purge(entries) },
            onDismiss = { confirmEmpty = false }
        )
        ConfirmDialog(
            show = confirmRestore,
            title = "Restore all",
            summary = "${entries.size} item(s) will return to their original folders.",
            confirm = "Restore",
            onConfirm = { viewModel.restoreAll(entries) },
            onDismiss = { confirmRestore = false }
        )
        ConfirmDialog(
            show = confirmDelete != null,
            title = "Delete permanently",
            summary = "${confirmDelete?.origin?.name.orEmpty()} will be deleted forever.",
            confirm = "Delete",
            onConfirm = { confirmDelete?.let { viewModel.purge(listOf(it)) } },
            onDismiss = { confirmDelete = null }
        )
    }
}

private const val PAGE = 50_000

private fun paginate(text: String): List<String> {
    if (text.length <= PAGE * 3 / 2) return listOf(text)
    val out = ArrayList<String>()
    var start = 0
    while (start < text.length) {
        var end = minOf(start + PAGE, text.length)
        if (end < text.length) {
            val newline = text.lastIndexOf('\n', end - 1)
            if (newline > start + PAGE / 2) {
                end = newline + 1
            } else if (Character.isHighSurrogate(text[end - 1])) {
                end--
            }
        }
        out += text.substring(start, end)
        start = end
    }
    return out
}

@Composable
private fun LoadingCard(phase: String, fraction: Float?, detail: String) {
    val smooth by animateFloatAsState(fraction ?: 0f, tween(150), label = "loading")
    SectionCard {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(phase, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                if (fraction != null) Text("${(smooth * 100).toInt()}%", fontWeight = FontWeight.Bold)
            }
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp), progress = if (fraction == null) null else smooth)
            if (detail.isNotEmpty()) {
                Text(
                    detail,
                    Modifier.padding(top = 10.dp),
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                )
            }
        }
    }
}

@Composable
fun EditorScreen(viewModel: FileViewModel, file: File, preview: Boolean, onBack: () -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    val scope = rememberCoroutineScope()
    val rendered = Markdown.supports(file)
    var confirmDiscard by remember { mutableStateOf(false) }
    var previewing by rememberSaveable(file) { mutableStateOf(preview && rendered) }
    var phase by remember(file) { mutableStateOf("Reading file") }
    var fraction by remember(file) { mutableFloatStateOf(0f) }
    var loaded by remember(file) { mutableLongStateOf(0L) }
    var total by remember(file) { mutableLongStateOf(0L) }
    val parts = if (viewModel.draftFile == file) viewModel.draftParts else null
    val page = viewModel.draftPage
    val dirty = viewModel.draftFile == file && viewModel.draftChanged
    val style = markdownStyle()
    val blocks by produceState<List<MdBlock>?>(null, parts, previewing) {
        value = if (previewing && parts != null) {
            withContext(Dispatchers.Default) { Markdown.parse(parts.joinToString("")) }
        } else {
            null
        }
    }

    fun close() {
        viewModel.closeDraft()
        onBack()
    }

    fun leave() {
        if (dirty) confirmDiscard = true else close()
    }

    fun save() {
        val snapshot = parts ?: return
        scope.launch {
            val charset = viewModel.draftCharset
            val bom = viewModel.draftBom
            withContext(Dispatchers.IO) { runCatching { Files.writeText(file, snapshot.joinToString(""), charset, bom) } }
                .onSuccess { used ->
                    if (used != charset) {
                        viewModel.draftCharset = used
                        viewModel.draftBom = false
                    }
                    viewModel.draftChanged = viewModel.draftParts != snapshot
                    viewModel.message = if (used == charset) "Saved" else "Saved as $used"
                    viewModel.refresh()
                }
                .onFailure { viewModel.message = it.message }
        }
    }

    LaunchedEffect(file) {
        if (viewModel.draftFile == file) return@LaunchedEffect
        viewModel.closeDraft()
        withContext(Dispatchers.IO) {
            runCatching {
                val doc = Files.readDoc(file) { done, all ->
                    ensureActive()
                    loaded = done
                    total = all
                    fraction = (done.toFloat() / all).coerceIn(0f, 1f)
                    if (done >= all) phase = "Decoding text"
                }
                ensureActive()
                phase = "Preparing editor"
                doc to paginate(doc.text)
            }
        }
            .onSuccess { (doc, pages) ->
                viewModel.draftParts = pages
                viewModel.draftPage = 0
                viewModel.draftCharset = doc.charset
                viewModel.draftBom = doc.bom
                viewModel.draftFile = file
            }
            .onFailure {
                viewModel.message = it.message
                onBack()
            }
    }

    BackHandler { leave() }

    Scaffold(
        topBar = {
            BackBar(
                title = file.name,
                subtitle = when {
                    parts == null -> ""
                    dirty -> "${viewModel.draftCharset}  |  Unsaved changes"
                    else -> viewModel.draftCharset
                },
                scrollBehavior = scrollBehavior,
                onBack = { leave() }
            ) {
                if (rendered) {
                    IconButton(onClick = { previewing = !previewing }, enabled = parts != null) {
                        HeaderIcon(if (previewing) R.drawable.ic3d_edit else R.drawable.ic3d_markdown, if (previewing) "Edit" else "Preview")
                    }
                }
                IconButton(onClick = { save() }, enabled = dirty) {
                    HeaderIcon(R.drawable.ic3d_storage, "Save", dirty)
                }
            }
        }
    ) { padding ->
        val shown = blocks
        if (parts != null && !previewing) {
            val index = page.coerceIn(0, parts.lastIndex)
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(top = padding.calculateTopPadding())
                    .imePadding()
                    .navigationBarsPadding()
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .verticalScroll(rememberScrollState())
            ) {
                if (parts.size > 1) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            text = "Previous",
                            onClick = { viewModel.draftPage = index - 1 },
                            enabled = index > 0,
                            modifier = Modifier.weight(1f)
                        )
                        Text("Part ${index + 1} of ${parts.size}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        TextButton(
                            text = "Next",
                            onClick = { viewModel.draftPage = index + 1 },
                            enabled = index < parts.lastIndex,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                key(index) {
                    TextField(
                        value = parts[index],
                        onValueChange = { value ->
                            val list = viewModel.draftParts.orEmpty()
                            if (index < list.size && value != list[index]) {
                                viewModel.draftParts = list.toMutableList().also { it[index] = value }
                                viewModel.draftChanged = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    )
                }
            }
        } else {
            PageList(scrollBehavior, padding, 0.dp) {
                if (parts == null) {
                    item {
                        LoadingCard(
                            phase,
                            if (phase == "Reading file") fraction else null,
                            if (total > 0L && phase == "Reading file") "${Files.formatSize(loaded)} of ${Files.formatSize(total)}" else ""
                        )
                    }
                } else if (shown == null) {
                    item { LoadingCard("Rendering preview", null, "") }
                } else {
                    if (shown.isEmpty()) item { EmptyState(false, "Nothing to preview") }
                    markdown(shown, file, style)
                }
            }
        }
        ConfirmDialog(
            show = confirmDiscard,
            title = "Discard changes",
            summary = "Your changes have not been saved.",
            confirm = "Discard",
            onConfirm = { close() },
            onDismiss = { confirmDiscard = false }
        )
    }
}
