package com.file.manager.v2.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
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
import top.yukonga.miuix.kmp.basic.TopAppBar

@Composable
fun BackBar(
    title: String,
    scrollBehavior: ScrollBehavior,
    onBack: () -> Unit,
    subtitle: String = "",
    action: @Composable () -> Unit = {}
) {
    TopAppBar(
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
    var target by remember { mutableStateOf<TrashEntry?>(null) }
    var showActions by remember { mutableStateOf(false) }
    var confirmEmpty by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.hasAccess) { viewModel.refreshTrash() }

    Scaffold(
        topBar = {
            BackBar(
                title = "Recycle bin",
                subtitle = "${viewModel.trash.size} item(s)",
                scrollBehavior = scrollBehavior,
                onBack = onBack
            ) {
                if (viewModel.trash.isNotEmpty()) {
                    IconButton(onClick = { confirmEmpty = true }) { HeaderIcon(R.drawable.ic3d_delete, "Empty") }
                }
            }
        }
    ) { padding ->
        PageList(scrollBehavior, padding, 0.dp) {
            if (viewModel.trash.isEmpty()) item { EmptyState(false, "Recycle bin is empty") }
            items(viewModel.trash, key = { it.slot.absolutePath }) { entry ->
                SectionCard {
                    BasicComponent(
                        title = entry.origin.name,
                        summary = "${entry.origin.parent}  |  ${Files.formatDate(entry.deletedAt)}",
                        onClick = {
                            target = entry
                            showActions = true
                        }
                    )
                }
            }
        }
        ActionSheet(showActions, target?.origin?.name.orEmpty(), { showActions = false }) {
            SheetAction("Restore") {
                target?.let { viewModel.restore(it) }
                showActions = false
            }
            SheetAction("Delete permanently") {
                target?.let { viewModel.purge(listOf(it)) }
                showActions = false
            }
        }
        ConfirmDialog(
            show = confirmEmpty,
            title = "Empty recycle bin",
            summary = "All items will be permanently deleted.",
            confirm = "Empty",
            onConfirm = { viewModel.purge(viewModel.trash) },
            onDismiss = { confirmEmpty = false }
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
