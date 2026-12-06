package com.file.manager.v2.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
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

@Composable
fun EditorScreen(viewModel: FileViewModel, file: File, preview: Boolean, onBack: () -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    val scope = rememberCoroutineScope()
    val rendered = Markdown.supports(file)
    var confirmDiscard by remember { mutableStateOf(false) }
    var previewing by rememberSaveable(file) { mutableStateOf(preview && rendered) }
    val content = if (viewModel.draftFile == file) viewModel.draft else null
    val dirty = viewModel.draftFile == file && viewModel.draftChanged
    val style = markdownStyle()
    val blocks by produceState<List<MdBlock>?>(null, content, previewing) {
        value = if (previewing && content != null) withContext(Dispatchers.Default) { Markdown.parse(content) } else null
    }

    fun close() {
        viewModel.closeDraft()
        onBack()
    }

    fun leave() {
        if (dirty) confirmDiscard = true else close()
    }

    fun save(text: String) {
        scope.launch {
            val charset = viewModel.draftCharset
            withContext(Dispatchers.IO) { runCatching { Files.writeText(file, text, charset, viewModel.draftBom) } }
                .onSuccess { used ->
                    if (used != charset) {
                        viewModel.draftCharset = used
                        viewModel.draftBom = false
                    }
                    viewModel.draftChanged = viewModel.draft != text
                    viewModel.message = if (used == charset) "Saved" else "Saved as $used"
                    viewModel.refresh()
                }
                .onFailure { viewModel.message = it.message }
        }
    }

    LaunchedEffect(file) {
        if (viewModel.draftFile == file) return@LaunchedEffect
        viewModel.closeDraft()
        withContext(Dispatchers.IO) { runCatching { Files.readDoc(file) } }
            .onSuccess {
                viewModel.draft = it.text
                viewModel.draftCharset = it.charset
                viewModel.draftBom = it.bom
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
                subtitle = if (dirty) "${viewModel.draftCharset}  |  Unsaved changes" else if (content == null) "" else viewModel.draftCharset,
                scrollBehavior = scrollBehavior,
                onBack = { leave() }
            ) {
                if (rendered) {
                    IconButton(onClick = { previewing = !previewing }, enabled = content != null) {
                        HeaderIcon(if (previewing) R.drawable.ic3d_edit else R.drawable.ic3d_markdown, if (previewing) "Edit" else "Preview")
                    }
                }
                IconButton(onClick = { content?.let { save(it) } }, enabled = dirty) {
                    HeaderIcon(R.drawable.ic3d_storage, "Save", dirty)
                }
            }
        }
    ) { padding ->
        PageList(scrollBehavior, padding, 0.dp) {
            val shown = blocks
            if (content == null || (previewing && shown == null)) {
                item { EmptyState(true, "") }
            } else if (previewing && shown != null) {
                if (shown.isEmpty()) item { EmptyState(false, "Nothing to preview") }
                markdown(shown, file, style)
            } else {
                item {
                    TextField(
                        value = content,
                        onValueChange = {
                            if (it != viewModel.draft) viewModel.draftChanged = true
                            viewModel.draft = it
                        },
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    )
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
